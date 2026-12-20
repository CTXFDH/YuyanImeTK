package com.yuyan.imemodule.ui.fragment

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.yuyan.imemodule.R
import com.yuyan.imemodule.manager.PrivacyManager
import com.yuyan.imemodule.manager.UserDataBackupManager
import com.yuyan.imemodule.manager.UserDataBackupManager.BackupModule
import com.yuyan.imemodule.manager.UserDataBackupManager.ImportMode
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.prefs.behavior.PrivacyMode
import com.yuyan.imemodule.ui.fragment.base.CsPreferenceFragment
import com.yuyan.imemodule.utils.CardPrivacyModePreference
import com.yuyan.imemodule.utils.CardPreferenceStyler
import com.yuyan.imemodule.utils.DialogStyleUtils
import com.yuyan.imemodule.utils.TimeUtils
import com.yuyan.imemodule.utils.addCategory
import com.yuyan.imemodule.utils.addPreference
import com.yuyan.imemodule.utils.importErrorDialog
import com.yuyan.imemodule.utils.queryFileName
import com.yuyan.imemodule.view.widget.withLoadingDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

/**
 * 数据与隐私：用户数据备份（按模块导出/导入，导入支持合并与覆盖）+ 隐私档位（正常 / 隐私 / 无痕）。
 */
class DataPrivacyFragment : CsPreferenceFragment() {

    private companion object {
        const val KEY_PRIVACY_MODE = "privacy_mode"
        const val IMPORT_CACHE_NAME = "yuyan_ime_import.zip"
    }

    private var exportTimestamp = System.currentTimeMillis()
    private var exportModules: Set<BackupModule> = BackupModule.defaultExport
    private lateinit var exportLauncher: ActivityResultLauncher<String>
    private lateinit var importLauncher: ActivityResultLauncher<String>

    private val otherPrefs get() = AppPrefs.getInstance().other

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        importLauncher =
            registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                if (uri == null) return@registerForActivityResult
                val ctx = requireContext()
                val cr = ctx.contentResolver
                lifecycleScope.withLoadingDialog(ctx) {
                    withContext(NonCancellable + Dispatchers.IO) {
                        val name = cr.queryFileName(uri)
                        if (name == null || !name.endsWith(".zip")) {
                            ctx.importErrorDialog(R.string.exception_user_data_filename, name.orEmpty())
                            return@withContext
                        }
                        val target = File(ctx.cacheDir, IMPORT_CACHE_NAME)
                        val copied = runCatching {
                            cr.openInputStream(uri)?.use { input ->
                                target.outputStream().use { input.copyTo(it) }
                            } != null
                        }.getOrDefault(false)
                        if (!copied) {
                            ctx.importErrorDialog(R.string.exception_user_data_filename, name)
                            return@withContext
                        }
                        val info = UserDataBackupManager.inspect(target.inputStream()).getOrElse { e ->                            target.delete()
                            ctx.importErrorDialog(e)
                            return@withContext
                        }
                        withContext(Dispatchers.Main) {
                            showImportModuleDialog(ctx, target, info)
                        }
                    }
                }
            }
        exportLauncher =
            registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
                if (uri == null) return@registerForActivityResult
                val ctx = requireContext()
                lifecycleScope.withLoadingDialog(ctx) {
                    withContext(NonCancellable + Dispatchers.IO) {
                        try {
                            val outputStream = ctx.contentResolver.openOutputStream(uri)!!
                            UserDataBackupManager.export(outputStream, exportModules).getOrThrow()
                        } catch (e: Exception) {
                            ctx.importErrorDialog(e)
                        }
                    }
                }
            }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext()).apply {
            addCategory(R.string.data_privacy_backup_category) {
                isIconSpaceReserved = false

                addPreference(
                    R.string.export_user_data,
                    getString(R.string.export_user_data_summary),
                    R.drawable.ic_menu_arrow_up,
                ) {
                    showExportModuleDialog(requireContext()) { modules ->
                        exportModules = modules
                        exportTimestamp = System.currentTimeMillis()
                        exportLauncher.launch("yuyanIme_${TimeUtils.iso8601UTCDateTime(exportTimestamp)}.zip")
                    }
                }
                addPreference(
                    R.string.import_user_data,
                    getString(R.string.import_user_data_summary),
                    R.drawable.ic_menu_arrow_down,
                ) {
                    confirmImport()
                }
            }

            addCategory(R.string.data_privacy_privacy_category) {
                isIconSpaceReserved = false

                addPreference(CardPrivacyModePreference(requireContext()).apply {
                    key = KEY_PRIVACY_MODE
                    setTitle(R.string.setting_privacy_mode)
                    setSummary(privacyModeSummary())
                    isIconSpaceReserved = true
                    setIcon(ContextCompat.getDrawable(requireContext(), R.drawable.ic_menu_touch))
                    mode = otherPrefs.privacyMode.getValue()
                    onModeChange = { newMode -> applyMode(newMode) }
                })
            }

            CardPreferenceStyler.stylePreferenceScreen(this)
        }
    }

    private fun confirmImport() {
        val dialog = AlertDialog.Builder(requireContext())
            .setIconAttribute(android.R.attr.alertDialogIcon)
            .setTitle(R.string.import_user_data)
            .setMessage(R.string.confirm_import_user_data)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                importLauncher.launch("application/zip")
            }
            .create()
        DialogStyleUtils.styleDialog(dialog, requireContext())
        dialog.show()
    }

    // ---------------- 备份模块选择 ----------------

    private fun moduleLabel(ctx: Context, module: BackupModule, count: Int?): String {
        val name = ctx.getString(module.labelRes)
        return if (count == null) name else ctx.getString(R.string.backup_module_with_count, name, count)
    }

    private fun showModuleSelectionDialog(
        ctx: Context,
        titleRes: Int,
        message: String,
        labels: List<String>,
        checked: BooleanArray,
        onCancel: (() -> Unit)? = null,
        onConfirm: (BooleanArray) -> Unit,
    ) {
        val density = ctx.resources.displayMetrics.density
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((24 * density).toInt(), (8 * density).toInt(), (24 * density).toInt(), (8 * density).toInt())
        }
        container.addView(TextView(ctx).apply {
            text = message
            textSize = 14f
            setPadding(0, 0, 0, (8 * density).toInt())
        })
        labels.forEachIndexed { index, label ->
            container.addView(CheckBox(ctx).apply {
                text = label
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                isChecked = checked[index]
                setOnCheckedChangeListener { _, isChecked -> checked[index] = isChecked }
            })
        }
        val dialog = AlertDialog.Builder(ctx)
            .setTitle(titleRes)
            .setView(ScrollView(ctx).apply { addView(container) })
            .setPositiveButton(android.R.string.ok) { _, _ -> onConfirm(checked) }
            .setNegativeButton(android.R.string.cancel) { _, _ -> onCancel?.invoke() }
            .setOnCancelListener { onCancel?.invoke() }
            .create()
        DialogStyleUtils.styleDialog(dialog, ctx)
        dialog.show()
    }

    private fun showExportModuleDialog(ctx: Context, onConfirm: (Set<BackupModule>) -> Unit) {
        val modules = BackupModule.entries
        val checked = BooleanArray(modules.size) { modules[it] in BackupModule.defaultExport }
        showModuleSelectionDialog(
            ctx = ctx,
            titleRes = R.string.export_user_data,
            message = ctx.getString(R.string.export_user_data_tips),
            labels = modules.map { moduleLabel(ctx, it, null) },
            checked = checked,
        ) { result ->
            val selected = modules.filterIndexed { index, _ -> result[index] }.toSet()
            if (selected.isEmpty()) {
                Toast.makeText(ctx, R.string.backup_module_none_selected, Toast.LENGTH_SHORT).show()
            } else {
                onConfirm(selected)
            }
        }
    }

    private fun showImportModuleDialog(
        ctx: Context,
        cacheFile: File,
        info: UserDataBackupManager.BackupInfo,
    ) {
        val available = BackupModule.entries.filter { it in info.modules }
        if (available.isEmpty()) {
            cacheFile.delete()
            lifecycleScope.launch { ctx.importErrorDialog(R.string.import_empty_backup) }
            return
        }
        val checked = BooleanArray(available.size) { available[it] in BackupModule.defaultImport }
        val labels = available.map { moduleLabel(ctx, it, info.modules[it]) }
        val tips = ctx.getString(R.string.import_choose_modules_tips) +
                if (info.legacy) "\n" + ctx.getString(R.string.import_legacy_tips) else ""
        showModuleSelectionDialog(
            ctx = ctx,
            titleRes = R.string.import_choose_modules,
            message = tips,
            labels = labels,
            checked = checked,
            onCancel = { cacheFile.delete() },
        ) { result ->
            val selected = available.filterIndexed { index, _ -> result[index] }.toSet()
            if (selected.isEmpty()) {
                Toast.makeText(ctx, R.string.backup_module_none_selected, Toast.LENGTH_SHORT).show()
                cacheFile.delete()
            } else {
                showImportModeDialog(ctx, cacheFile, selected)
            }
        }
    }

    private fun showImportModeDialog(ctx: Context, cacheFile: File, modules: Set<BackupModule>) {
        val modeLabels = arrayOf(
            ctx.getString(R.string.import_mode_merge),
            ctx.getString(R.string.import_mode_overwrite)
        )
        var choice = 0
        val dialog = AlertDialog.Builder(ctx)
            .setTitle(R.string.import_mode_title)
            .setSingleChoiceItems(modeLabels, choice) { _, which -> choice = which }
            .setPositiveButton(R.string.import_confirm) { _, _ ->
                val mode = if (choice == 0) ImportMode.MERGE else ImportMode.OVERWRITE
                performImport(ctx, cacheFile, modules, mode)
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> cacheFile.delete() }
            .setOnCancelListener { cacheFile.delete() }
            .create()
        DialogStyleUtils.styleDialog(dialog, ctx)
        dialog.show()
    }

    private fun performImport(
        ctx: Context,
        cacheFile: File,
        modules: Set<BackupModule>,
        mode: ImportMode,
    ) {
        lifecycleScope.withLoadingDialog(ctx) {
            withContext(NonCancellable + Dispatchers.IO) {
                try {
                    UserDataBackupManager.import(cacheFile.inputStream(), modules, mode).getOrThrow()
                    cacheFile.delete()
                    withContext(Dispatchers.Main) {
                        Toast.makeText(ctx, R.string.user_data_imported, Toast.LENGTH_SHORT).show()
                        delay(400.milliseconds)
                        com.yuyan.imemodule.utils.AppUtil.showRestartNotification(ctx)
                        com.yuyan.imemodule.utils.AppUtil.exit()
                    }
                } catch (e: Exception) {
                    ctx.importErrorDialog(e)
                }
            }
        }
    }

    private fun privacyModeSummary(): String {
        val mode = otherPrefs.privacyMode.getValue()
        val res = when (mode) {
            PrivacyMode.normal -> R.string.setting_privacy_mode_summary_normal
            PrivacyMode.privacy -> R.string.setting_privacy_mode_summary_privacy
            PrivacyMode.incognito -> R.string.setting_privacy_mode_summary_incognito
        }
        return getString(res)
    }

    private fun applyMode(mode: PrivacyMode) {
        if (mode == otherPrefs.privacyMode.getValue()) return
        otherPrefs.privacyMode.setValue(mode)
        PrivacyManager.applyMode()
        preferenceScreen.findPreference<CardPrivacyModePreference>(KEY_PRIVACY_MODE)
            ?.updateMode(mode, privacyModeSummary())
    }
}

package com.yuyan.imemodule.ui.fragment

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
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
import com.yuyan.imemodule.utils.TimeUtils
import com.yuyan.imemodule.utils.addCategory
import com.yuyan.imemodule.utils.addPreference
import com.yuyan.imemodule.utils.importErrorDialog
import com.yuyan.imemodule.utils.queryFileName
import com.yuyan.imemodule.view.widget.BackupDialog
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
                    importLauncher.launch("application/zip")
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

    // ---------------- 备份模块选择 ----------------

    private fun moduleLabel(ctx: Context, module: BackupModule, count: Int?): String {
        val name = ctx.getString(module.labelRes)
        return if (count == null) name else ctx.getString(R.string.backup_module_with_count, name, count)
    }

    private fun showExportModuleDialog(ctx: Context, onConfirm: (Set<BackupModule>) -> Unit) {
        val modules = BackupModule.entries
        val checked = BooleanArray(modules.size) { modules[it] in BackupModule.defaultExport }
        BackupDialog.show(
            ctx = ctx,
            title = ctx.getString(R.string.export_user_data),
            subtitle = ctx.getString(R.string.export_user_data_tips),
            sectionTitle = ctx.getString(R.string.backup_section_export),
            moduleLabels = modules.map { moduleLabel(ctx, it, null) },
            checked = checked,
            confirmLabel = ctx.getString(R.string.backup_export_confirm),
        ) { result, _ ->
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
        val tips = ctx.getString(R.string.import_choose_modules_tips) +
                if (info.legacy) "\n" + ctx.getString(R.string.import_legacy_tips) else ""
        BackupDialog.show(
            ctx = ctx,
            title = ctx.getString(R.string.import_choose_modules),
            subtitle = tips,
            sectionTitle = ctx.getString(R.string.backup_section_import),
            moduleLabels = available.map { moduleLabel(ctx, it, info.modules[it]) },
            checked = checked,
            modeLabels = listOf(
                ctx.getString(R.string.backup_mode_merge),
                ctx.getString(R.string.backup_mode_overwrite)
            ),
            modeHints = listOf(
                ctx.getString(R.string.backup_mode_merge_tips),
                ctx.getString(R.string.backup_mode_overwrite_tips)
            ),
            initialMode = 0,
            confirmLabel = ctx.getString(R.string.import_confirm),
            onCancel = { cacheFile.delete() },
        ) { result, modeIndex ->
            val selected = available.filterIndexed { index, _ -> result[index] }.toSet()
            if (selected.isEmpty()) {
                Toast.makeText(ctx, R.string.backup_module_none_selected, Toast.LENGTH_SHORT).show()
                cacheFile.delete()
            } else {
                performImport(ctx, cacheFile, selected, if (modeIndex == 0) ImportMode.MERGE else ImportMode.OVERWRITE)
            }
        }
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

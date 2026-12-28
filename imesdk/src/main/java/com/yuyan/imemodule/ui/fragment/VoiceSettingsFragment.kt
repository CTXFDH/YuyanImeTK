package com.yuyan.imemodule.ui.fragment

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceViewHolder
import com.yuyan.imemodule.R
import com.yuyan.imemodule.speech.AsrModelManager
import com.yuyan.imemodule.speech.AsrSupport
import com.yuyan.imemodule.speech.models.AsrModelRegistry
import com.yuyan.imemodule.prefs.behavior.RecognitionMode
import com.yuyan.imemodule.utils.CardPreference
import com.yuyan.imemodule.utils.DevicesUtils
import com.yuyan.imemodule.utils.addCategory
import com.yuyan.imemodule.utils.addPreference
import com.yuyan.imemodule.utils.addSwitchPreference
import splitties.resources.drawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VoiceSettingsFragment : PreferenceFragmentCompat() {

    private lateinit var importModelLauncher: ActivityResultLauncher<String>
    private var progressPreference: InlineProgressBarPreference? = null

    class InlineProgressBarPreference(context: Context) : Preference(context) {
        var statusText: String = "正在解压并导入语音模型文件，请稍候..."
            set(value) {
                field = value
                notifyChanged()
            }

        init {
            isSelectable = false
            layoutResource = R.layout.sdk_layout_preference_progress
        }

        override fun onBindViewHolder(holder: PreferenceViewHolder) {
            super.onBindViewHolder(holder)
            val tvStatus = holder.findViewById(R.id.tv_import_status) as? TextView
            tvStatus?.text = statusText
        }
    }

    /** 左右双列模型下载入口：左 X-ASR，右 SenseVoice，各自独立点击下载。 */
    class ModelDownloadPairPreference(context: Context) : CardPreference(context) {

        data class Slot(val title: String, val status: String, val onClick: () -> Unit)

        var left: Slot? = null
        var right: Slot? = null

        override fun onBindViewHolder(holder: PreferenceViewHolder) {
            super.onBindViewHolder(holder)

            holder.findViewById(R.id.icon_box)?.isVisible = false
            (holder.findViewById(android.R.id.title)?.parent as? View)?.isVisible = false
            holder.findViewById(R.id.arrow_right)?.isVisible = false
            holder.findViewById(R.id.card_item_content)?.minimumHeight = 0

            val inline = holder.findViewById(R.id.inline_expand_container) as? LinearLayout ?: return
            inline.removeAllViews()
            inline.isVisible = true

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            listOfNotNull(left, right).forEachIndexed { index, slot ->
                row.addView(
                    buildCell(slot),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (index > 0) marginStart = DevicesUtils.dip2px(12)
                    }
                )
            }
            inline.addView(row)
        }

        private fun buildCell(slot: Slot): View {
            val ctx = context
            val pad = DevicesUtils.dip2px(14)
            val box = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.TOP
                setPadding(pad, pad, pad, pad)
                minimumHeight = DevicesUtils.dip2px(84)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = DevicesUtils.dip2px(14).toFloat()
                    setColor(ContextCompat.getColor(ctx, R.color.settings_segment_bg))
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { slot.onClick() }
            }
            val titleTv = TextView(ctx).apply {
                text = slot.title
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(ctx, R.color.settings_title_text))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val statusTv = TextView(ctx).apply {
                text = slot.status
                textSize = 12.5f
                setTextColor(ContextCompat.getColor(ctx, R.color.settings_summary_text))
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = DevicesUtils.dip2px(4) }
            }
            box.addView(titleTv)
            box.addView(statusTv)
            return box
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        importModelLauncher = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            if (uris.isEmpty()) return@registerForActivityResult
            val ctx = requireContext()
            progressPreference?.isVisible = true
            lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) {
                    AsrModelManager(ctx).importArchives(uris)
                }
                progressPreference?.isVisible = false
                if (result.ok > 0) {
                    Toast.makeText(ctx, "成功导入 ${result.ok} 个模型", Toast.LENGTH_LONG).show()
                    onCreatePreferences(null, null)
                } else {
                    Toast.makeText(ctx, "模型导入失败，请检查压缩包中是否包含 onnx 模型文件", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        checkAndRequestMicPermission()
    }

    private fun checkAndRequestMicPermission() {
        val activity = activity ?: return
        val permission = com.hjq.permissions.Permission.RECORD_AUDIO
        if (!com.hjq.permissions.XXPermissions.isGranted(activity, permission)) {
            com.hjq.permissions.XXPermissions.with(activity)
                .permission(permission)
                .request(object : com.hjq.permissions.OnPermissionCallback {
                    override fun onGranted(permissions: MutableList<String>, allGranted: Boolean) {}
                    override fun onDenied(permissions: MutableList<String>, doNotAskAgain: Boolean) {}
                })
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext()).apply {

            addCategory("离线语音引擎") {
                isIconSpaceReserved = false

                val modelManager = AsrModelManager(requireContext())

                val xReady = modelManager.isModelReady()
                val sReady = modelManager.isRefinerInstalled()

                // 可见档位：装哪个显示哪个；两个都装才显示「X-ASR+SenseVoice」，且相加档排第一位
                val slots = mutableListOf<Pair<String, RecognitionMode>>()
                if (xReady && sReady) slots.add(Pair("X-ASR+SenseVoice", RecognitionMode.TWO_PASS))
                if (xReady) slots.add(Pair("X-ASR", RecognitionMode.STREAMING_ONLY))
                if (sReady) slots.add(Pair("SenseVoice", RecognitionMode.OFFLINE_ONLY))

                val availableModes = slots.map { it.second }
                val currentRaw = preferenceManager.sharedPreferences
                    ?.getString("voice_recognition_mode", RecognitionMode.TWO_PASS.name)
                    ?: RecognitionMode.TWO_PASS.name
                val currentMode = RecognitionMode.decode(currentRaw)
                val effectiveMode = if (currentMode in availableModes) currentMode else availableModes.firstOrNull()

                val recognitionModePref = com.yuyan.imemodule.utils.CardSegmentedListPreference(requireContext()).apply {
                    key = "voice_recognition_mode"
                    setTitle("语音识别模型")
                    isSingleLineTitle = false
                    wrapChips = true
                    summaryProvider = Preference.SummaryProvider<ListPreference> { pref ->
                        if (!xReady && !sReady) {
                            "未导入模型"
                        } else when (RecognitionMode.decode((pref as ListPreference).value)) {
                            RecognitionMode.STREAMING_ONLY -> "X-ASR 边说边录"
                            RecognitionMode.OFFLINE_ONLY -> "SenseVoice 说后识别"
                            RecognitionMode.TWO_PASS -> "X-ASR+SenseVoice 边说边录，说完校验"
                        }
                    }
                    entries = slots.map { it.first }.toTypedArray()
                    chipLabels = slots.map { it.first }.toTypedArray()
                    entryValues = slots.map { it.second.name }.toTypedArray()
                    effectiveMode?.let { setDefaultValue(it.name) }
                    if (effectiveMode != null) value = effectiveMode.name
                    setIcon(requireContext().drawable(R.drawable.ic_menu_language))
                }
                addPreference(recognitionModePref)

                val openUrl = { url: String ->
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    } catch (_: Exception) {
                        Toast.makeText(requireContext(), "无法唤起浏览器下载", Toast.LENGTH_LONG).show()
                    }
                }

                val firstPassProfile = AsrModelRegistry.streamingProfiles
                    .firstOrNull { it.id == "x-asr-480ms-zh-en-punct-int8" }
                    ?: AsrModelRegistry.streamingProfiles.firstOrNull()
                val refinerProfile = AsrModelRegistry.refinerProfile

                val downloadPair = ModelDownloadPairPreference(requireContext())
                downloadPair.left = firstPassProfile?.let { prof ->
                    ModelDownloadPairPreference.Slot(
                        "X-ASR",
                        if (modelManager.isModelReady()) "已安装" else "未下载"
                    ) { openUrl(prof.downloadUrl) }
                }
                downloadPair.right = refinerProfile?.let { prof ->
                    ModelDownloadPairPreference.Slot(
                        "SenseVoice",
                        if (modelManager.isRefinerInstalled()) "已安装" else "未下载；模型与词表分别下载后一起导入"
                    ) {
                        if (prof.tokenDownloadUrl.isNotBlank()) {
                            AlertDialog.Builder(requireContext())
                                .setTitle(prof.name)
                                .setItems(arrayOf("下载模型本体（228.5MB）", "下载词表 tokens.txt")) { _, which ->
                                    openUrl(
                                        if (which == 0) prof.downloadUrl
                                        else prof.tokenDownloadUrl
                                    )
                                }
                                .show()
                        } else {
                            openUrl(prof.downloadUrl)
                        }
                    }
                }
                addPreference(downloadPair)

                addPreference(
                    "导入模型",
                    "可一次选择多个模型包导入",
                    R.drawable.ic_menu_edit
                ) {
                    importModelLauncher.launch("*/*")
                }

                progressPreference = InlineProgressBarPreference(requireContext()).apply {
                    isVisible = false
                }
                addPreference(progressPreference!!)

                addSwitchPreference(
                    "离线模型常驻内存",
                    "保持语音引擎常驻，消除首次点击按住说话时的模型加载延时",
                    "asr_keep_engine_alive",
                    false,
                    R.drawable.ic_menu_touch
                ) { isChecked ->
                    val ctx = requireContext()
                    Thread {
                        if (isChecked) {
                            AsrSupport.warmup(ctx)
                        } else {
                            AsrSupport.releaseModel()
                        }
                    }.start()
                }
            }

            addCategory("语音交互模式") {
                isIconSpaceReserved = false

                val triggerModePref = com.yuyan.imemodule.utils.CardSegmentedListPreference(requireContext()).apply {
                    key = "voice_input_trigger_mode"
                    setTitle("语音键盘触发方式")
                    isSingleLineTitle = false
                    summaryProvider = Preference.SummaryProvider<ListPreference> { pref ->
                        val v = (pref as ListPreference).value
                        if (v == com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.CLICK_TO_TOGGLE.name) {
                            "点击说话，再点结束"
                        } else {
                            "按住说话，松开结束"
                        }
                    }
                    entries = arrayOf("按住说话，松开结束", "点击说话，再点结束")
                    chipLabels = arrayOf("按住说话", "点击说话")
                    entryValues = arrayOf(
                        com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.HOLD_TO_TALK.name,
                        com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.CLICK_TO_TOGGLE.name
                    )
                    setDefaultValue(com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.HOLD_TO_TALK.name)
                    setIcon(requireContext().drawable(R.drawable.ic_menu_touch))
                }
                addPreference(triggerModePref)
            }

            addCategory("使用说明与建议") {
                isIconSpaceReserved = false

                addPreference(
                    "语音键盘使用说明",
                    "在语音键盘中支持【按住说话】和【点击说话】两种触发模式（可在上方设置切换）；开启录音后，说话完毕结束识别即可自动上屏；顶部框支持左右滑动快速控制光标。",
                    R.drawable.ic_menu_feedback
                )
            }

            com.yuyan.imemodule.utils.CardPreferenceStyler.stylePreferenceScreen(this)
        }
    }
}

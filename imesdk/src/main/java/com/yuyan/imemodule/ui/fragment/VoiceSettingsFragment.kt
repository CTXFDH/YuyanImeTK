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
import com.yuyan.imemodule.speech.AsrEngine
import com.yuyan.imemodule.speech.AsrModelManager
import com.yuyan.imemodule.speech.AsrSupport
import com.yuyan.imemodule.speech.TinyAsrModelManager
import com.yuyan.imemodule.speech.models.AsrModelRegistry
import com.yuyan.imemodule.prefs.behavior.RecognitionMode
import com.yuyan.imemodule.utils.CardPreference
import com.yuyan.imemodule.utils.DevicesUtils
import com.yuyan.imemodule.utils.DialogStyleUtils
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

    /** 三列模型卡片行：TinyASR（已内置）/ X-ASR / SenseVoice，各列展示状态与点击动作。 */
    class ModelCardRowPreference(context: Context) : CardPreference(context) {

        data class Slot(
            val title: String,
            val status: String,
            val onClick: (() -> Unit)? = null
        )

        var slots: List<Slot> = emptyList()

        override fun onBindViewHolder(holder: PreferenceViewHolder) {
            super.onBindViewHolder(holder)

            holder.findViewById(R.id.icon_box)?.isVisible = false
            (holder.findViewById(android.R.id.title)?.parent as? View)?.isVisible = false
            holder.findViewById(R.id.arrow_right)?.isVisible = false
            // 本条目不使用默认标题区，整行隐藏，避免残留最小高度/内边距把卡片往下顶
            holder.findViewById(R.id.card_item_content)?.isVisible = false

            val inline = holder.findViewById(R.id.inline_expand_container) as? LinearLayout ?: return
            inline.removeAllViews()
            inline.isVisible = true
            inline.setPadding(
                DevicesUtils.dip2px(16), DevicesUtils.dip2px(12),
                DevicesUtils.dip2px(16), DevicesUtils.dip2px(12)
            )

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            slots.forEachIndexed { index, slot ->
                row.addView(
                    buildCell(slot),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (index > 0) marginStart = DevicesUtils.dip2px(10)
                    }
                )
            }
            inline.addView(row)
        }

        private fun buildCell(slot: Slot): View {
            val ctx = context
            val pad = DevicesUtils.dip2px(12)
            val box = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(pad, pad, pad, pad)
                minimumHeight = DevicesUtils.dip2px(104)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = DevicesUtils.dip2px(14).toFloat()
                    setColor(ContextCompat.getColor(ctx, R.color.settings_segment_bg))
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { slot.onClick?.invoke() }
            }
            val titleTv = TextView(ctx).apply {
                text = slot.title
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(ctx, R.color.settings_title_text))
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val statusTv = TextView(ctx).apply {
                text = slot.status
                textSize = 12.5f
                setTextColor(ContextCompat.getColor(ctx, R.color.settings_summary_text))
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = DevicesUtils.dip2px(2) }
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
                    Toast.makeText(ctx, "模型导入失败，请检查文件是否完整", Toast.LENGTH_LONG).show()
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

    /** 已安装模型点击：先释放常驻引擎，确认后删除模型目录并刷新页面。 */
    private fun confirmDeleteModel(title: String, modelId: String) {
        val ctx = requireContext()
        val dialog = AlertDialog.Builder(ctx)
            .setTitle("删除模型")
            .setMessage("确定删除已安装的 $title 吗？删除后需重新导入才能使用语音识别。")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        AsrSupport.releaseModel()
                        AsrModelManager(ctx).deleteModel(modelId)
                    }
                    Toast.makeText(ctx, "已删除 $title", Toast.LENGTH_LONG).show()
                    onCreatePreferences(null, null)
                }
            }
            .create()
        DialogStyleUtils.styleDialog(dialog, ctx)
        dialog.show()
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val rootCtx = requireContext()
        val openUrl: (String) -> Unit = { url ->
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
                Toast.makeText(rootCtx, "无法唤起浏览器打开链接", Toast.LENGTH_LONG).show()
            }
        }

        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext()).apply {
            // 自动收麦档仅对 TinyASR 开放；ONNX 链路（X-ASR / SenseVoice / 组合档）不提供该交互。
            var triggerModePref: com.yuyan.imemodule.utils.CardSegmentedListPreference? = null
            var toolbarTriggerModePref: com.yuyan.imemodule.utils.CardSegmentedListPreference? = null

            // 触发方式档位：基础两档，仅 TinyASR 追加「自动收麦」。
            fun triggerSlots(tiny: Boolean): Triple<List<String>, List<String>, List<String>> {
                val entries = mutableListOf("点击说话，再点结束", "按住说话，松开结束")
                val values = mutableListOf(
                    com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.CLICK_TO_TOGGLE.name,
                    com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.HOLD_TO_TALK.name
                )
                val chips = mutableListOf("点击说话", "按住说话")
                if (tiny) {
                    entries.add("说完停顿，自动结束")
                    values.add(com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.AUTO_STOP.name)
                    chips.add("自动收麦")
                }
                return Triple(entries, values, chips)
            }

            // 引擎切换后即时重算两个触发偏好的胶囊档位；切到 ONNX 时残留的自动收麦值回落到点击切换。
            fun refreshTriggerSlots() {
                val tiny = AsrEngine.read(rootCtx) == AsrEngine.TINYASR
                val (entries, values, chips) = triggerSlots(tiny)
                val fallback = com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.CLICK_TO_TOGGLE.name
                listOf(triggerModePref, toolbarTriggerModePref).forEach { pref ->
                    pref ?: return@forEach
                    pref.entries = entries.toTypedArray()
                    pref.entryValues = values.toTypedArray()
                    pref.chipLabels = chips.toTypedArray()
                    if (!tiny && pref.value == com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.AUTO_STOP.name) {
                        pref.value = fallback
                    }
                    pref.refreshSlots()
                }
            }

            addCategory("离线语音引擎") {
                isIconSpaceReserved = false

                val ctx = requireContext()
                val modelManager = AsrModelManager(ctx)
                val firstPassProfile = AsrModelRegistry.streamingProfiles
                    .firstOrNull { it.id == "x-asr-480ms-zh-en-punct-int8" }
                    ?: AsrModelRegistry.streamingProfiles.firstOrNull()
                // X-ASR 卡片只判定对应第一遍 onnx 模型是否齐备，不把内置 TinyASR 或其它模型计入。
                val xReady = firstPassProfile != null &&
                    modelManager.isModelInstalled(firstPassProfile.id)
                val sReady = modelManager.isRefinerInstalled()
                val engine = AsrEngine.read(ctx)

                // 内置 TinyASR 模型后台释放（幂等），完成后刷新卡片状态。
                val tinyManager = TinyAsrModelManager(ctx)
                if (!tinyManager.isReady()) {
                    lifecycleScope.launch {
                        withContext(Dispatchers.IO) { tinyManager.ensureAssetsInstalled() }
                        onCreatePreferences(null, null)
                    }
                }

                // 结合档；第二行：三个单件模型并排。
                data class EngineSlot(val label: String, val value: String, val mode: RecognitionMode?)
                val comboSlots = mutableListOf<EngineSlot>()
                if (xReady && sReady) comboSlots.add(EngineSlot(
                    "X-ASR+SenseVoice",
                    "${AsrEngine.ONNX.name}:${RecognitionMode.TWO_PASS.name}",
                    RecognitionMode.TWO_PASS
                ))
                val singleSlots = mutableListOf<EngineSlot>()
                singleSlots.add(EngineSlot(
                    "TinyASR",
                    "${AsrEngine.TINYASR.name}:${RecognitionMode.STREAMING_ONLY.name}",
                    RecognitionMode.STREAMING_ONLY
                ))
                if (xReady) singleSlots.add(EngineSlot(
                    "X-ASR",
                    "${AsrEngine.ONNX.name}:${RecognitionMode.STREAMING_ONLY.name}",
                    RecognitionMode.STREAMING_ONLY
                ))
                if (sReady) singleSlots.add(EngineSlot(
                    "SenseVoice",
                    "${AsrEngine.ONNX.name}:${RecognitionMode.OFFLINE_ONLY.name}",
                    RecognitionMode.OFFLINE_ONLY
                ))
                val allSlots = comboSlots + singleSlots

                val currentMode = RecognitionMode.decode(
                    preferenceManager.sharedPreferences
                        ?.getString("voice_recognition_mode", RecognitionMode.TWO_PASS.name)
                        ?: RecognitionMode.TWO_PASS.name
                )
                val currentValue = when (engine) {
                    AsrEngine.TINYASR -> "${AsrEngine.TINYASR.name}:${RecognitionMode.STREAMING_ONLY.name}"
                    AsrEngine.ONNX -> allSlots.firstOrNull {
                        it.value.startsWith("${AsrEngine.ONNX.name}:") && it.mode == currentMode
                    }?.value
                        ?: allSlots.firstOrNull { it.value.startsWith("${AsrEngine.ONNX.name}:") }?.value
                        ?: allSlots.first().value
                }
                var combinedPref: com.yuyan.imemodule.utils.CardSegmentedListPreference? = null
                // 写引擎/模式配置 → 释放旧链路句柄 → 只刷新胶囊选中态与摘要，不重建整屏（避免整列表重绑闪烁）。
                fun applySelection(value: String) {
                    val editor = preferenceManager.sharedPreferences!!.edit()
                    val parts = value.split(":")
                    editor.putString(AsrEngine.PREF, parts[0])
                    if (parts.size > 1) editor.putString("voice_recognition_mode", parts[1])
                    editor.apply()
                    AsrSupport.releaseModel()
                    combinedPref?.value = value
                    refreshTriggerSlots()
                }

                combinedPref = com.yuyan.imemodule.utils.CardSegmentedListPreference(ctx).apply {
                    // 不绑定持久化 key：引擎/模式由 asr_engine、voice_recognition_mode 两个 SP 承载，
                    // 避免历史残留的合并值回填导致摘要与真实引擎不一致。
                    key = null
                    setTitle("语音引擎")
                    isSingleLineTitle = false
                    wrapChips = false
                    maxChipsPerRow = 0
                    // 上行两个结合档各占 1.5 份（半行），下行三个单件各占 1 份（三分之一行）。
                    val comboCols = comboSlots.size.takeIf { it > 0 }
                    val singleCols = singleSlots.size.takeIf { it > 0 }
                    chipRowColumns = listOfNotNull(comboCols, singleCols)
                    chipRowWeights = buildList {
                        if (comboCols != null) add(1.5f)
                        if (singleCols != null) add(1f)
                    }
                    // 默认展开，点标题行可收起/再展开（非常驻）。
                    persistentExpanded = false
                    isExpanded = true
                    entries = allSlots.map { it.label }.toTypedArray()
                    chipLabels = allSlots.map { it.label }.toTypedArray()
                    entryValues = allSlots.map { it.value }.toTypedArray()
                    setDefaultValue(currentValue)
                    value = currentValue
                    setIcon(ctx.drawable(R.drawable.ic_menu_voice))
                    summaryProvider = Preference.SummaryProvider<ListPreference> { pref ->
                        when (pref.value) {
                            AsrEngine.TINYASR.name,
                            "${AsrEngine.TINYASR.name}:${RecognitionMode.STREAMING_ONLY.name}" -> "分段流式，开箱即用"
                            "${AsrEngine.ONNX.name}:${RecognitionMode.TWO_PASS.name}" -> "流式边说边录，说完整句校验"
                            "${AsrEngine.ONNX.name}:${RecognitionMode.STREAMING_ONLY.name}" -> "流式，边说边录"
                            "${AsrEngine.ONNX.name}:${RecognitionMode.OFFLINE_ONLY.name}" -> "非流式，整句识别"
                            else -> "选择语音识别引擎"
                        }
                    }
                    setOnPreferenceChangeListener { _, newValue ->
                        val v = newValue as String
                        applySelection(v)
                        true
                    }
                }
                addPreference(combinedPref!!)

                val refinerProfile = AsrModelRegistry.refinerProfile
                val cardRow = ModelCardRowPreference(ctx)
                cardRow.slots = listOfNotNull(
                    ModelCardRowPreference.Slot(
                        "TinyASR", "已内置"
                    ) { applySelection("${AsrEngine.TINYASR.name}:${RecognitionMode.STREAMING_ONLY.name}") },
                    firstPassProfile?.let { prof ->
                        ModelCardRowPreference.Slot(
                            "X-ASR",
                            if (xReady) "已安装" else "点击下载",
                            onClick = {
                                if (xReady) confirmDeleteModel("X-ASR", prof.id)
                                else openUrl(prof.downloadUrl)
                            }
                        )
                    },
                    refinerProfile?.let { prof ->
                        ModelCardRowPreference.Slot(
                            "SenseVoice",
                            if (sReady) "已安装" else "点击下载",
                            onClick = {
                                if (sReady) {
                                    confirmDeleteModel("SenseVoice", prof.id)
                                } else {
                                    openUrl(prof.downloadUrl)
                                }
                            }
                        )
                    }
                )
                addPreference(cardRow)

                addPreference(
                    "导入模型",
                    "可一次选择多个模型包导入",
                    R.drawable.ic_menu_edit
                ) {
                    importModelLauncher.launch("*/*")
                }

                progressPreference = InlineProgressBarPreference(ctx).apply {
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
                    val ctx2 = requireContext()
                    Thread {
                        if (isChecked) {
                            AsrSupport.warmup(ctx2)
                        } else {
                            AsrSupport.releaseModel()
                        }
                    }.start()
                }
            }

            addCategory("语音交互模式") {
                isIconSpaceReserved = false

                addSwitchPreference(
                    "提示音",
                    "开始 / 结束说话时播放提示音",
                    "voice_tip_sound_enable",
                    true,
                    R.drawable.ic_menu_sound
                )

                val tinyAsr = AsrEngine.read(rootCtx) == AsrEngine.TINYASR
                val (kbEntries, kbValues, kbChips) = triggerSlots(tinyAsr)

                triggerModePref = com.yuyan.imemodule.utils.CardSegmentedListPreference(requireContext()).apply {
                    key = "voice_input_trigger_mode"
                    setTitle("语音键盘触发方式")
                    isSingleLineTitle = false
                    summaryProvider = Preference.SummaryProvider<ListPreference> { pref ->
                        when ((pref as ListPreference).value) {
                            com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.HOLD_TO_TALK.name -> "按住说话，松开结束"
                            com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.AUTO_STOP.name -> "说完停顿，自动结束"
                            else -> "点击说话，再点结束"
                        }
                    }
                    entries = kbEntries.toTypedArray()
                    chipLabels = kbChips.toTypedArray()
                    entryValues = kbValues.toTypedArray()
                    setDefaultValue(com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.CLICK_TO_TOGGLE.name)
                    setIcon(requireContext().drawable(R.drawable.ic_menu_touch))
                }
                addPreference(triggerModePref!!)

                val (tbEntries, tbValues, tbChips) = triggerSlots(tinyAsr)

                toolbarTriggerModePref = com.yuyan.imemodule.utils.CardSegmentedListPreference(requireContext()).apply {
                    key = "toolbar_voice_trigger_mode"
                    setTitle("工具栏语音按钮触发方式")
                    isSingleLineTitle = false
                    summaryProvider = Preference.SummaryProvider<ListPreference> { pref ->
                        when ((pref as ListPreference).value) {
                            com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.HOLD_TO_TALK.name -> "按住说话，松开结束"
                            com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.AUTO_STOP.name -> "说完停顿，自动结束"
                            else -> "点击说话，再点结束"
                        }
                    }
                    entries = tbEntries.toTypedArray()
                    chipLabels = tbChips.toTypedArray()
                    entryValues = tbValues.toTypedArray()
                    setDefaultValue(com.yuyan.imemodule.prefs.behavior.VoiceInputTriggerMode.CLICK_TO_TOGGLE.name)
                    setIcon(requireContext().drawable(R.drawable.ic_menu_touch))
                }
                addPreference(toolbarTriggerModePref!!)
            }

            com.yuyan.imemodule.utils.CardPreferenceStyler.stylePreferenceScreen(this)
        }
    }
}

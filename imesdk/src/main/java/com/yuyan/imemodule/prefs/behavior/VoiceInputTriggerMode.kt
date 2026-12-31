package com.yuyan.imemodule.prefs.behavior

import com.yuyan.imemodule.view.preference.ManagedPreference

enum class VoiceInputTriggerMode {
    HOLD_TO_TALK,
    CLICK_TO_TOGGLE,

    /** 说完停顿后由引擎自动收麦；仅 TinyASR 链路可选，ONNX 链路回落为点击切换。 */
    AUTO_STOP;

    companion object : ManagedPreference.StringLikeCodec<VoiceInputTriggerMode> {
        override fun decode(raw: String): VoiceInputTriggerMode =
            entries.firstOrNull { it.name == raw } ?: CLICK_TO_TOGGLE
    }
}

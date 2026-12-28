package com.yuyan.imemodule.prefs.behavior

import com.yuyan.imemodule.view.preference.ManagedPreference

enum class RecognitionMode {
    /** 边说边录：只跑第一遍流式模型，出字直接上屏。 */
    STREAMING_ONLY,

    /** 说完整句识别：录音期间不出字，结束后整段交非流式模型一次性识别。 */
    OFFLINE_ONLY,

    /** 边说边录 + 整句校验：流式出草稿，结束后定稿模型重听替换（默认）。 */
    TWO_PASS;

    companion object : ManagedPreference.StringLikeCodec<RecognitionMode> {
        override fun decode(raw: String): RecognitionMode =
            entries.firstOrNull { it.name == raw } ?: TWO_PASS
    }
}

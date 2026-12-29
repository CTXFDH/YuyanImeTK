package com.yuyan.imemodule.speech

import android.content.Context
import androidx.preference.PreferenceManager

/**
 * 离线语音引擎选择。两套链路互斥、不混跑：
 * - [ONNX]：X-ASR 流式 + SenseVoice CTC 定稿（onnxruntime/sherpa-onnx）。
 * - [TINYASR]：独立 TinyASR（Rust 静态库）；STREAMING_ONLY 直通上屏，
 *   TWO_PASS 时结束后再交 SenseVoice 定稿。
 */
enum class AsrEngine {
    ONNX,
    TINYASR;

    companion object {
        const val PREF = "asr_engine"

        fun read(context: Context): AsrEngine {
            val raw = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF, null)
            return entries.firstOrNull { it.name == raw } ?: TINYASR
        }
    }
}

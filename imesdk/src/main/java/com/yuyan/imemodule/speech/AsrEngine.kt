package com.yuyan.imemodule.speech

import android.content.Context
import androidx.preference.PreferenceManager

/**
 * 离线语音引擎选择。两套链路互斥、不混跑：
 * - [ONNX]：现有 X-ASR 流式 + SenseVoice CTC 定稿（onnxruntime/sherpa-onnx）。
 * - [TINYASR]：独立 TinyASR（Rust 静态库），结果直接上屏，不做两遍融合。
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

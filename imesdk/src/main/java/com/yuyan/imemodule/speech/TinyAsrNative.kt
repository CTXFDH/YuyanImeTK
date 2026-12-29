package com.yuyan.imemodule.speech

import android.util.Log

/**
 * JNI 桥接到独立的 TinyASR 离线后端（Rust 静态库，GPL-3.0-or-later）。
 * 与 [AsrNative]（onnxruntime/sherpa-onnx 链路）完全独立，不共享句柄。
 *
 * native 侧返回 UTF-8 的事件 JSON 字符串，由 Kotlin 侧解析 partial / commit 文本。
 */
object TinyAsrNative {

    private const val TAG = "TinyAsrNative"

    init {
        try {
            System.loadLibrary("tinyasr_jni")
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to load libtinyasr_jni.so", e)
        }
    }

    /** 加载识别模型 + VAD + 可选分段模型，返回 models 句柄；0 表示失败。 */
    @JvmStatic
    external fun nativeLoadModels(asr: String, vad: String, para: String): Long

    /** 在已加载模型上开启会话，返回 session 句柄；0 表示失败。 */
    @JvmStatic
    external fun nativeStartSession(models: Long, lang: String): Long

    /** 推送一段 16bit/16k/mono PCM，返回事件 JSON 字符串；无事件返回 null。 */
    @JvmStatic
    external fun nativePush(session: Long, pcm: ByteArray): String?

    /** 结束会话并返回最终事件 JSON 字符串；无事件返回 null。 */
    @JvmStatic
    external fun nativeStop(session: Long): String?

    /** 释放会话句柄。 */
    @JvmStatic
    external fun nativeReleaseSession(session: Long)

    /** 释放模型句柄。 */
    @JvmStatic
    external fun nativeReleaseModels(models: Long)
}

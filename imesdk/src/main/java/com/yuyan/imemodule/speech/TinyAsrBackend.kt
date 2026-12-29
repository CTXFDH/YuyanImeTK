package com.yuyan.imemodule.speech

import android.content.Context
import android.util.Log
import org.json.JSONArray

/**
 * 独立第三套离线语音后端，封装 TinyASR Rust 静态库。
 * 与 [OfflineAsrBackend]（X-ASR + SenseVoice）互不引用，模型目录、native 句柄均独立。
 *
 * 回调契约与 [AsrBackend] 一致：partial 走实时上屏，stop 后回传最终文本。
 */
class TinyAsrBackend(private val context: Context) : AsrBackend {

    private companion object {
        const val TAG = "TinyAsrBackend"
        const val LANG = "zh"
    }

    override val name: String = "TinyASR"

    private val modelManager = TinyAsrModelManager(context)

    @Volatile
    private var modelsHandle = 0L
    @Volatile
    private var sessionHandle = 0L
    @Volatile
    private var initialized = false

    private var resultCallback: ((String) -> Unit)? = null
    private var partialResultCallback: ((String) -> Unit)? = null
    private var stateCallback: ((RecognitionState) -> Unit)? = null
    private var errorCallback: ((String) -> Unit)? = null

    override fun setCallbacks(
        onResult: (String) -> Unit,
        onPartialResult: ((String) -> Unit)?,
        onStateChange: (RecognitionState) -> Unit,
        onError: (String) -> Unit
    ) {
        resultCallback = onResult
        partialResultCallback = onPartialResult
        stateCallback = onStateChange
        errorCallback = onError
    }

    override fun initialize(): Boolean {
        modelManager.ensureAssetsInstalled()
        if (!modelManager.isReady()) {
            Log.e(TAG, "TinyASR model not ready")
            return false
        }
        return try {
            val asr = modelManager.asrFile()!!.absolutePath
            val vad = modelManager.vadFile()!!.absolutePath
            val para = modelManager.paraFile()?.absolutePath ?: ""
            modelsHandle = TinyAsrNative.nativeLoadModels(asr, vad, para)
            if (modelsHandle == 0L) {
                Log.e(TAG, "nativeLoadModels returned 0")
                return false
            }
            initialized = true
            true
        } catch (e: Exception) {
            Log.e(TAG, "initialize failed", e)
            false
        }
    }

    override fun start(): Boolean {
        if (!initialized || modelsHandle == 0L) return false
        return try {
            sessionHandle = TinyAsrNative.nativeStartSession(modelsHandle, LANG)
            sessionHandle != 0L
        } catch (e: Exception) {
            Log.e(TAG, "start failed", e)
            false
        }
    }

    override fun processAudioChunk(buffer: ByteArray) {
        if (sessionHandle == 0L) return
        try {
            val events = TinyAsrNative.nativePush(sessionHandle, buffer) ?: return
            val partial = extractPartial(events)
            if (partial.isNotEmpty()) partialResultCallback?.invoke(partial)
        } catch (e: Exception) {
            Log.w(TAG, "push failed", e)
        }
    }

    override fun setKeepModelAlive(keepAlive: Boolean) {
        // 常驻策略由上层引擎管理，本后端不做特殊处理。
    }

    override fun stop() {
        if (sessionHandle == 0L) return
        val finalText = try {
            val events = TinyAsrNative.nativeStop(sessionHandle)
            extractFinal(events)
        } catch (e: Exception) {
            Log.w(TAG, "stop failed", e)
            ""
        } finally {
            TinyAsrNative.nativeReleaseSession(sessionHandle)
            sessionHandle = 0L
        }
        if (finalText.isNotEmpty()) resultCallback?.invoke(finalText)
        stateCallback?.invoke(RecognitionState.IDLE)
    }

    override fun cancel() {
        if (sessionHandle != 0L) {
            TinyAsrNative.nativeReleaseSession(sessionHandle)
            sessionHandle = 0L
        }
    }

    override fun release() {
        cancel()
        if (modelsHandle != 0L) {
            TinyAsrNative.nativeReleaseModels(modelsHandle)
            modelsHandle = 0L
        }
        initialized = false
    }

    /** 解析 partial 事件：open 段 + tail 段拼为当前临时文本。 */
    private fun extractPartial(events: String): String {
        return try {
            val arr = JSONArray(events)
            val sb = StringBuilder()
            for (i in 0 until arr.length()) {
                val ev = arr.optJSONObject(i) ?: continue
                if (ev.optString("type") != "partial") continue
                appendWords(sb, ev.optJSONArray("open"))
                appendWords(sb, ev.optJSONArray("tail"))
            }
            sb.toString()
        } catch (e: Exception) {
            ""
        }
    }

    /** 解析 commit（定稿）事件：words 拼为最终文本。 */
    private fun extractFinal(events: String?): String {
        if (events.isNullOrEmpty()) return ""
        return try {
            val arr = JSONArray(events)
            val sb = StringBuilder()
            for (i in 0 until arr.length()) {
                val ev = arr.optJSONObject(i) ?: continue
                if (ev.optString("type") != "commit") continue
                appendWords(sb, ev.optJSONArray("words"))
            }
            sb.toString()
        } catch (e: Exception) {
            ""
        }
    }

    private fun appendWords(sb: StringBuilder, words: JSONArray?) {
        words ?: return
        for (j in 0 until words.length()) {
            val w = words.optJSONObject(j) ?: continue
            sb.append(w.optString("text"))
        }
    }
}

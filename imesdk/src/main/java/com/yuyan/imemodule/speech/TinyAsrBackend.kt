package com.yuyan.imemodule.speech

import android.content.Context
import android.util.Log
import androidx.preference.PreferenceManager
import com.yuyan.imemodule.prefs.behavior.RecognitionMode
import com.yuyan.imemodule.service.AsrInferenceClient
import org.json.JSONArray
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream

/**
 * 独立第三套离线语音后端，封装 TinyASR Rust 静态库。
 * 与 [OfflineAsrBackend]（X-ASR + SenseVoice）互不引用，模型目录、native 句柄均独立。
 *
 * 回调契约与 [AsrBackend] 一致：partial 走实时上屏，stop 后回传最终文本。
 *
 * 识别模式：
 * - [RecognitionMode.STREAMING_ONLY]：纯 TinyASR 直通，结果直接上屏。
 * - [RecognitionMode.TWO_PASS]：TinyASR 边说边录出初稿，结束后把整段录音交
 *   SenseVoice 定稿模型重听做第二遍校验；定稿缺失/失败/为空时回退初稿。
 */
class TinyAsrBackend(private val context: Context) : AsrBackend {

    private companion object {
        const val TAG = "TinyAsrBackend"
        const val LANG = "zh"
        private const val PREF_RECOGNITION_MODE = "voice_recognition_mode"
    }

    override val name: String = "TinyASR"

    private val modelManager = TinyAsrModelManager(context)

    @Volatile
    private var modelsHandle = 0L
    @Volatile
    private var sessionHandle = 0L
    @Volatile
    private var initialized = false

    private val accumulatedStreamingText = StringBuilder()

    private var resultCallback: ((String) -> Unit)? = null
    private var partialResultCallback: ((String) -> Unit)? = null
    private var stateCallback: ((RecognitionState) -> Unit)? = null
    private var errorCallback: ((String) -> Unit)? = null

    // 第二遍定稿（结合档）：模式、onnx service 客户端、refiner 是否就绪、整段 PCM 缓冲。
    private var mode: RecognitionMode = RecognitionMode.STREAMING_ONLY
    private var refinerClient: AsrInferenceClient? = null
    private var refinerReady = false
    private var pcmBuffer: ByteArrayOutputStream? = null
    // 最长保留 15s 音频（16k / 16bit / mono）：超出不再缓存，也跳过定稿。
    private val maxPcmBytes = 15L * 16000L * 2L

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
            refinerClient = AsrInferenceClient(context)
            initialized = true
            true
        } catch (e: Exception) {
            Log.e(TAG, "initialize failed", e)
            false
        }
    }

    private fun readMode(): RecognitionMode {
        val raw = PreferenceManager.getDefaultSharedPreferences(context)
            .getString(PREF_RECOGNITION_MODE, null)
        return RecognitionMode.decode(raw ?: RecognitionMode.STREAMING_ONLY.name)
    }

    override fun start(): Boolean {
        if (!initialized || modelsHandle == 0L) return false
        accumulatedStreamingText.setLength(0)
        mode = readMode()
        val onnxManager = AsrModelManager(context)
        val isInstalled = onnxManager.isRefinerInstalled()
        refinerReady = (mode == RecognitionMode.TWO_PASS) && isInstalled
        Log.i(TAG, "start: mode=$mode, refinerInstalled=$isInstalled, refinerReady=$refinerReady")
        if (refinerReady) {
            if (refinerClient == null) {
                refinerClient = AsrInferenceClient(context)
            }
            refinerReady = runBlocking { refinerClient?.ensureBound() == true }
            Log.i(TAG, "start: refinerClient bound=$refinerReady")
        }
        pcmBuffer = if (refinerReady) ByteArrayOutputStream() else null
        Log.i(TAG, "start: pcmBuffer initialized = ${pcmBuffer != null}")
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
        val buf = pcmBuffer
        if (buf != null && buf.size() < maxPcmBytes) {
            buf.write(buffer)
        }
        try {
            val events = TinyAsrNative.nativePush(sessionHandle, buffer) ?: return

            // 实时处理 TinyASR VAD 分句 commit 事件：一旦 VAD 确认一句，立即提交上屏，
            // 确保停顿说话时第一句不会被清空丢失，第二句也能即时上屏不卡顿。
            val commits = extractCommitEvents(events)
            for (commitText in commits) {
                if (commitText.isNotEmpty()) {
                    val finalText = if (mode == RecognitionMode.TWO_PASS && refinerReady) {
                        refineIfAvailable(commitText)
                    } else {
                        commitText
                    }
                    resultCallback?.invoke(finalText)
                }
            }

            val partial = extractPartial(events)
            if (partial.isNotEmpty()) {
                partialResultCallback?.invoke(partial)
            }
        } catch (e: Exception) {
            Log.w(TAG, "push failed", e)
        }
    }

    override fun setKeepModelAlive(keepAlive: Boolean) {
        // 常驻策略由上层引擎管理，本后端不做特殊处理。
    }

    private fun extractCommitEvents(events: String): List<String> {
        val list = mutableListOf<String>()
        try {
            val arr = JSONArray(events)
            for (i in 0 until arr.length()) {
                val ev = arr.optJSONObject(i) ?: continue
                if (ev.optString("type") == "commit") {
                    val sb = StringBuilder()
                    appendWords(sb, ev.optJSONArray("words"))
                    val t = sb.toString()
                    if (t.isNotBlank()) list.add(t)
                }
            }
        } catch (_: Exception) {}
        return list
    }

    override fun stop() {
        if (sessionHandle == 0L) return
        val draft = try {
            val events = TinyAsrNative.nativeStop(sessionHandle)
            extractFinal(events)
        } catch (e: Exception) {
            Log.w(TAG, "stop failed", e)
            ""
        } finally {
            TinyAsrNative.nativeReleaseSession(sessionHandle)
            sessionHandle = 0L
        }

        val finalDraft = if (draft.isNotBlank()) {
            accumulatedStreamingText.toString() + draft
        } else {
            accumulatedStreamingText.toString()
        }

        val finalText = if (mode == RecognitionMode.TWO_PASS && refinerReady) {
            refineIfAvailable(finalDraft)
        } else {
            finalDraft
        }
        pcmBuffer = null
        accumulatedStreamingText.setLength(0)
        if (finalText.isNotEmpty()) resultCallback?.invoke(finalText)
        stateCallback?.invoke(RecognitionState.IDLE)
    }

    /**
     * 第一遍 TinyASR 初稿出完后，若已安装定稿模型，把整段 PCM 交给第二遍
     * SenseVoice 重听做整句替换。定稿为空 / 缺失 / 异常时一律回退初稿。
     */
    private fun refineIfAvailable(draft: String): String {
        if (draft.isEmpty()) return draft
        val refined = refineWholePcm()
        return refined.ifBlank { draft }
    }

    /** 直接用缓存的整段 PCM 跑非流式定稿模型，失败 / 为空返回空串。 */
    private fun refineWholePcm(): String {
        val manager = AsrModelManager(context)
        val refinerDir = manager.getRefinerModelDir()
        val pcm = pcmBuffer?.toByteArray()
        Log.i(TAG, "refineWholePcm: refinerDir=${refinerDir?.absolutePath}, pcmBytes=${pcm?.size}, refinerClient=$refinerClient")
        if (refinerDir == null || pcm == null || pcm.isEmpty() || pcm.size > maxPcmBytes) {
            Log.w(TAG, "refineWholePcm skipped: refinerDir=${refinerDir?.absolutePath}, pcm=${pcm?.size}")
            return ""
        }
        return try {
            val refined = runBlocking { refinerClient?.refineAsr(refinerDir.absolutePath, pcm) ?: "" }
            Log.i(TAG, "refineWholePcm result: '$refined'")
            if (refined.isNotBlank()) refined else ""
        } catch (e: Exception) {
            Log.e(TAG, "refine pass failed", e)
            ""
        }
    }

    override fun cancel() {
        if (sessionHandle != 0L) {
            TinyAsrNative.nativeReleaseSession(sessionHandle)
            sessionHandle = 0L
        }
        pcmBuffer = null
    }

    override fun release() {
        cancel()
        if (modelsHandle != 0L) {
            TinyAsrNative.nativeReleaseModels(modelsHandle)
            modelsHandle = 0L
        }
        refinerClient?.let { client ->
            try {
                runBlocking { client.releaseAsr() }
            } catch (_: Exception) {}
            client.unbind()
        }
        refinerClient = null
        refinerReady = false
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

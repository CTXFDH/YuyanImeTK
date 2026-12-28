package com.yuyan.imemodule.speech

import android.content.Context
import androidx.preference.PreferenceManager
import com.yuyan.imemodule.prefs.behavior.RecognitionMode
import com.yuyan.imemodule.service.AsrInferenceClient
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream

class OfflineAsrBackend(private val context: Context) : AsrBackend {

    companion object {
        private const val PREF_RECOGNITION_MODE = "voice_recognition_mode"
    }

    override val name: String
        get() = AsrModelManager(context).getSelectedModelInfo()?.name ?: "本地语音识别"

    private val client = AsrInferenceClient(context)
    private var initialized = false

    // 当前会话使用的识别模式，start() 时从设置读取。
    private var mode: RecognitionMode = RecognitionMode.TWO_PASS

    // 整段 PCM 缓存，供非流式定稿模型重听。
    private var pcmBuffer: ByteArrayOutputStream? = null
    // 最长保留 15s 音频（16k / 16bit / mono）：超出不再缓存，也跳过定稿，
    // 避免整段音频越过 Binder 单事务上限并占用内存。
    private val maxPcmBytes = 15L * 16000L * 2L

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

    private val asrCallback = object : AsrInferenceClient.AsrCallback {
        override fun onPartialResult(text: String) {
            partialResultCallback?.invoke(text)
        }

        override fun onFinalResult(text: String) {
            resultCallback?.invoke(text)
        }

        override fun onError(message: String) {
            errorCallback?.invoke(message)
        }
    }

    private fun readMode(): RecognitionMode {
        val raw = PreferenceManager.getDefaultSharedPreferences(context)
            .getString(PREF_RECOGNITION_MODE, null)
        return RecognitionMode.decode(raw ?: RecognitionMode.TWO_PASS.name)
    }

    override fun initialize(): Boolean {
        return try {
            val ok = runBlocking { client.ensureBound() }
            if (!ok) {
                return false
            }
            initialized = true
            try {
                val modelManager = AsrModelManager(context)
                val modelDir = modelManager.getSelectedModelDir()?.absolutePath
                if (modelManager.isModelReady() && modelDir != null) {
                    val preStartOk = runBlocking { client.startAsr(modelDir, asrCallback) }
                    if (!preStartOk) {
                        android.util.Log.e("OfflineAsrBackend", "Pre-start ASR failed for $modelDir")
                    } else {
                        runBlocking { client.stopAsr() }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("OfflineAsrBackend", "Error pre-starting ASR model", e)
            }
            true
        } catch (e: Exception) {
            android.util.Log.e("OfflineAsrBackend", "Error binding ASR service", e)
            false
        }
    }

    override fun start(): Boolean {
        if (!initialized) return false
        mode = readMode()
        return try {
            pcmBuffer = ByteArrayOutputStream()
            val manager = AsrModelManager(context)
            when (mode) {
                RecognitionMode.OFFLINE_ONLY -> {
                    // 纯整句：不启动流式引擎，只缓存整段 PCM，结束后一次性整句识别。
                    if (!manager.isRefinerInstalled()) {
                        errorCallback?.invoke("离线语音模型未下载，请先在设置中下载模型")
                        return false
                    }
                    true
                }
                else -> {
                    if (!manager.isModelReady()) {
                        errorCallback?.invoke("离线语音模型未下载，请先在设置中下载模型")
                        return false
                    }
                    val modelDir = manager.getSelectedModelDir()?.absolutePath ?: return false
                    runBlocking { client.startAsr(modelDir, asrCallback) }
                }
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        } catch (_: Exception) {
            false
        }
    }

    override fun processAudioChunk(buffer: ByteArray) {
        if (!initialized) return
        val buf = pcmBuffer
        if (buf != null && buf.size() < maxPcmBytes) {
            buf.write(buffer)
        }
        if (mode != RecognitionMode.OFFLINE_ONLY) {
            client.pushAsrAudio(buffer)
        }
    }

    override fun setKeepModelAlive(keepAlive: Boolean) {
        client.setKeepModelAlive(keepAlive)
    }

    override fun stop() {
        if (!initialized) return
        val result = when (mode) {
            RecognitionMode.OFFLINE_ONLY -> refineWholePcm()
            RecognitionMode.STREAMING_ONLY -> stopStreaming()
            RecognitionMode.TWO_PASS -> refineIfAvailable(stopStreaming())
        }
        pcmBuffer = null

        if (result.isNotEmpty()) {
            resultCallback?.invoke(result)
        }
        stateCallback?.invoke(RecognitionState.IDLE)
    }

    private fun stopStreaming(): String {
        return try {
            runBlocking { client.stopAsr() }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            ""
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * 第一遍流式初稿出完后，若已安装非流式定稿模型，把整段 PCM 交给第二遍
     * 重听做整句替换。定稿为空 / 缺失 / 异常时一律回退初稿。
     */
    private fun refineIfAvailable(draft: String): String {
        if (draft.isEmpty()) return draft
        val refined = refineWholePcm()
        return refined.ifBlank { draft }
    }

    /** 直接用缓存的整段 PCM 跑非流式定稿模型，失败 / 为空返回空串。 */
    private fun refineWholePcm(): String {
        val manager = AsrModelManager(context)
        val refinerDir = manager.getRefinerModelDir() ?: return ""
        val pcm = pcmBuffer?.toByteArray()
        if (pcm == null || pcm.isEmpty() || pcm.size > maxPcmBytes) return ""
        return try {
            val refined = runBlocking { client.refineAsr(refinerDir.absolutePath, pcm) }
            if (refined.isNotBlank()) refined else ""
        } catch (e: Exception) {
            android.util.Log.w("OfflineAsrBackend", "refine pass failed", e)
            ""
        }
    }

    override fun cancel() {
        pcmBuffer = null
        if (initialized) {
            client.cancelAsr()
        }
    }

    override fun release() {
        pcmBuffer = null
        if (initialized) {
            try {
                runBlocking { client.releaseAsr() }
            } catch (_: Exception) {}
            client.unbind()
            initialized = false
        }
    }
}

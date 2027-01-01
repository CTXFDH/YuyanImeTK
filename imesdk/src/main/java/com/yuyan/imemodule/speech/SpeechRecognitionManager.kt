package com.yuyan.imemodule.speech

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresPermission
import java.util.ArrayDeque

class SpeechRecognitionManager(private val context: Context) {

    companion object {
        private const val TAG = "SpeechRecognitionManager"
        private const val SAMPLE_RATE = 16000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val BUFFER_SIZE_SECONDS = 0.1f
        // 语音判定走相对环境底噪的自适应阈值：底噪基线 × 余量系数，floor 为绝对地板，
        // 防止环境安静、基线接近 0 时阈值过低被轻微电流声触发。
        private const val NOISE_FLOOR = 20.0
        // 余量系数：判定语音的阈值 = 底噪基线 × 该系数；基线只吸收低能量帧，余量可适当放宽，
        // 让只比底噪高一点的小声语音也能通过开口判定。
        private const val NOISE_MARGIN = 1.25
        // 基线只吸收接近底噪的低能量帧：当前帧高于基线该倍数即视为人声/瞬态尖峰，不并入基线，
        // 避免说话声把底噪基线抬高、后续小声帧被误判成静音/环境音。
        private const val BASELINE_ACCEPT_FACTOR = 1.25
        // 底噪基线慢跟随 EMA 系数：越大越稳，越小越能跟上环境底噪漂移。
        private const val BASELINE_FOLLOW_ALPHA = 0.85
        // 帧间 RMS 平滑系数：越大越跟手，越小越能压住单帧瞬态尖峰。
        private const val RMS_SMOOTH_ALPHA = 0.5
        // 连续语音 / 静音确认帧数：避免单帧瞬态噪声误判开口，或打断静音计时。
        private const val VOICE_CONFIRM_FRAMES = 2
        private const val SILENCE_CONFIRM_FRAMES = 2
        // 波形幅度量程：RMS 超出环境基线多少（16bit 幅值）映射为有效音量，超过即封顶。
        private const val AMP_SCALE = 1500.0
        // RMS 余量低于此裁剪线视为底噪，波形幅度记 0。
        private const val AMP_NOISE_FLOOR = 25.0
        private const val JOIN_TIMEOUT_MS = 5000L
        // 自动收麦：开口后连续静音超过该时长即主动结束会话（仅 TinyASR 链路开启）。
        private const val AUTO_STOP_TIMEOUT_MS = 1500L
    }

    private var backend: AsrBackend? = null
    @Volatile
    private var recordingThread: RecordingThread? = null
    private val recordingLock = Any()
    @Volatile
    private var releaseRequested = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private var sessionId = 0

    @Volatile
    private var loadingInProgress = false
    @Volatile
    private var loadingCancelled = false

    private var resultCallback: ((String) -> Unit)? = null
    private var partialResultCallback: ((String) -> Unit)? = null
    private var stateCallback: ((RecognitionState) -> Unit)? = null
    @Volatile
    private var currentState: RecognitionState = RecognitionState.IDLE
    private var errorCallback: ((String, Boolean) -> Unit)? = null
    private var amplitudeCallback: ((Float) -> Unit)? = null
    private var spectrumCallback: ((FloatArray) -> Unit)? = null

    private var preStartedRecord: AudioRecord? = null
    private val preStartTimeoutRunnable = Runnable { cancelPreStart() }

    /** 是否由引擎自动收麦（开口后静音超时主动结束）；默认关闭，由触发入口按引擎与偏好开启。 */
    @Volatile
    var autoStopEnabled = false

    /** 超时自然结束回调（主线程）：由自动收麦静音超时触发，上层据此完成收尾与界面回收。 */
    var onAutoFinish: (() -> Unit)? = null

    fun setCallbacks(
        onResult: (String) -> Unit,
        onPartialResult: (String) -> Unit,
        onStateChange: (RecognitionState) -> Unit,
        onError: (String, Boolean) -> Unit,
        onAmplitude: (Float) -> Unit,
        onSpectrum: (FloatArray) -> Unit
    ) {
        resultCallback = onResult
        partialResultCallback = onPartialResult
        stateCallback = onStateChange
        errorCallback = onError
        amplitudeCallback = onAmplitude
        spectrumCallback = onSpectrum
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun startRecognition() {
        if (releaseRequested || synchronized(recordingLock) { recordingThread != null }) {
            return
        }

        setState(RecognitionState.PROCESSING)

        val currentBackend = synchronized(preloadLock) { backend }
        if (currentBackend == null || synchronized(preloadLock) { isPreloading }) {
            synchronized(preloadLock) {
                if (loadingInProgress) {
                    loadingCancelled = false
                    return
                }
                loadingInProgress = true
                loadingCancelled = false
            }
            Thread {
                try {
                    synchronized(preloadLock) {
                        while (isPreloading) {
                            try {
                                preloadLock.wait()
                            } catch (_: InterruptedException) {
                                Thread.currentThread().interrupt()
                                return@Thread
                            }
                        }
                    }
                    val ok = preload()
                    if (!ok || synchronized(preloadLock) { backend } == null) {
                        mainHandler.post {
                            errorCallback?.invoke("未导入模型", true)
                            setState(RecognitionState.ERROR)
                        }
                        return@Thread
                    }
                    if (loadingCancelled) {
                        mainHandler.post {
                            setState(RecognitionState.IDLE)
                        }
                        return@Thread
                    }
                    mainHandler.post {
                        if (!releaseRequested && recordingThread == null && !loadingCancelled) {
                            startRecording()
                        }
                    }
                } finally {
                    synchronized(preloadLock) {
                        loadingInProgress = false
                        preloadLock.notifyAll()
                    }
                }
            }.start()
            return
        }

        startRecording()
    }

    private fun startRecording() {
        synchronized(recordingLock) {
            if (releaseRequested || recordingThread != null) return
            val currentBackend = synchronized(preloadLock) { backend } ?: run {
                setState(RecognitionState.ERROR)
                return
            }
            synchronized(preloadLock) { sessionId++ }
            Log.d(TAG, "startRecording autoStopEnabled=$autoStopEnabled")

            val preStarted = synchronized(this) {
                preStartedRecord.also { preStartedRecord = null }
            }
            mainHandler.removeCallbacks(preStartTimeoutRunnable)

            val thread = RecordingThread(currentBackend, preStarted)
            thread.setCallbacks(
                onResult = { text -> resultCallback?.invoke(text) },
                onPartialResult = { text -> partialResultCallback?.invoke(text) },
                onError = { err -> errorCallback?.invoke(err, false) }
            )
            currentBackend.setCallbacks(
                onResult = { text -> resultCallback?.invoke(text) },
                onPartialResult = { text -> partialResultCallback?.invoke(text) },
                onStateChange = { state -> setState(state) },
                onError = { err -> errorCallback?.invoke(err, false) }
            )
            // Keep the worker registered until its finally block has actually completed.
            recordingThread = thread
            thread.start()
        }
    }

    private fun onRecordingThreadFinished(thread: RecordingThread) {
        val shouldReturnToIdle = synchronized(recordingLock) {
            if (recordingThread === thread) recordingThread = null
            thread.stopRequested && !releaseRequested
        }
        if (shouldReturnToIdle) {
            mainHandler.post {
                if (!releaseRequested) setState(RecognitionState.IDLE)
            }
        }
    }

    fun stopRecognition() {
        val thread = synchronized(recordingLock) { recordingThread }
        if (thread == null) {
            if (loadingInProgress) {
                loadingCancelled = true
                setState(RecognitionState.IDLE)
            }
            return
        }
        thread.requestStop()
        setState(RecognitionState.PROCESSING)

        // Do not clear recordingThread here. The worker owns that transition and
        // clears it only after AudioRecord and the backend have been released.
        Thread({
            try {
                thread.join(JOIN_TIMEOUT_MS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
            if (thread.isAlive) {
                Log.w(TAG, "Recording worker did not stop within ${JOIN_TIMEOUT_MS}ms; a new session remains blocked")
            }
        }, "AsrStopWaiter").start()
    }

    fun release() {
        if (releaseRequested) return
        releaseRequested = true
        loadingCancelled = true
        cancelPreStart()

        // The worker's finally block calls backend.stop(); release() waits for it
        // before releasing native backend resources.
        val thread = synchronized(recordingLock) { recordingThread }
        thread?.requestStop()
        setState(RecognitionState.PROCESSING)

        Thread({
            try {
                thread?.join()
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }

            val backendToRelease = synchronized(preloadLock) {
                while (isPreloading) {
                    try {
                        preloadLock.wait()
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        break
                    }
                }
                val current = backend
                backend = null
                current
            }
            try {
                backendToRelease?.release()
            } catch (e: Exception) {
                Log.e(TAG, "ASR backend release failed", e)
            } finally {
                mainHandler.post { setState(RecognitionState.IDLE) }
            }
        }, "AsrRelease").start()
    }

    private fun setState(state: RecognitionState) {
        currentState = state
        stateCallback?.invoke(state)
    }

    private val preloadLock = Object()
    private var isPreloading = false

    fun startPreStart() {}

    fun cancelPreStart() {
        mainHandler.removeCallbacks(preStartTimeoutRunnable)
        synchronized(this) {
            preStartedRecord?.release()
            preStartedRecord = null
        }
    }

    private fun preload(): Boolean {
        synchronized(preloadLock) {
            // release() may race with the asynchronous loading worker. Do not
            // create a backend after the manager has begun shutting down.
            if (releaseRequested) return false
            if (backend != null) return true
            isPreloading = true
        }
        try {
            val b = AsrBackendFactory.create(context)
            if (b != null) {
                val ok = b.initialize()
                if (ok) {
                    synchronized(preloadLock) {
                        backend = b
                    }
                    return true
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "preload failed", e)
        } finally {
            synchronized(preloadLock) {
                isPreloading = false
            }
        }
        return false
    }

    /** 计算一帧 PCM 的 RMS 能量（16bit 幅值），语音判定由上层做帧平滑与阈值比对。 */
    private fun frameRms(data: ByteArray): Double {
        var energy = 0L
        for (i in data.indices step 2) {
            if (i + 1 >= data.size) break
            val s = (data[i].toInt() and 0xFF) or ((data[i + 1].toInt() and 0xFF) shl 8)
            val sample = if (s > 32767) s - 65536 else s
            energy += (sample * sample).toLong()
        }
        return kotlin.math.sqrt((energy / (data.size / 2)).toDouble())
    }

    private inner class RecordingThread(
        private val currentBackend: AsrBackend,
        private val preStarted: AudioRecord? = null
    ) : Thread("AsrRecording") {

        private val spectrumAnalyzer = SpectrumAnalyzer()

        @Volatile
        var stopRequested = false

        /** 本轮是否因自动收麦静音超时退出（区别于手动停止 / 释放）。 */
        @Volatile
        private var autoStopTimeout = false

        @Volatile
        private var audioRecord: AudioRecord? = null

        fun requestStop() {
            stopRequested = true
            // AudioRecord.read() may be blocked. Stopping it from the owner thread
            // helps unblock read so the worker can reach its finally block.
            try {
                audioRecord?.stop()
            } catch (_: Exception) {
                // The recorder may not have started yet or may already be stopped.
            }
        }

        private var resResultCallback: ((String) -> Unit)? = null
        private var resPartialCallback: ((String) -> Unit)? = null
        private var resErrorCallback: ((String) -> Unit)? = null

        fun setCallbacks(
            onResult: (String) -> Unit,
            onPartialResult: (String) -> Unit,
            onError: (String) -> Unit
        ) {
            resResultCallback = onResult
            resPartialCallback = onPartialResult
            resErrorCallback = onError
        }

        override fun run() {
            var recorder: AudioRecord? = null
            var backendStartAttempted = false
            try {
                recorder = preStarted ?: createAudioRecord()
                if (recorder == null) {
                    mainHandler.post {
                        errorCallback?.invoke("无法启动录音", false)
                        setState(RecognitionState.ERROR)
                    }
                    return
                }
                audioRecord = recorder
                if (stopRequested || releaseRequested) return

                // 先把麦克风开起来：后端 start 是跨进程 Binder + nativeReset，
                // 等待期间如果不采音，用户开口的前一小段会被丢掉。先 startRecording，
                // 就绪前读到的音频留在 AudioRecord 内部缓冲，后端起来后按序喂入。
                if (!stopRequested && recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.startRecording()
                }

                backendStartAttempted = true
                if (!currentBackend.start()) {
                    mainHandler.post {
                        errorCallback?.invoke("启动引擎失败", false)
                        setState(RecognitionState.ERROR)
                    }
                    return
                }
                if (stopRequested || releaseRequested) return

                mainHandler.post { setState(RecognitionState.LISTENING) }

                val buffer = ShortArray((SAMPLE_RATE * BUFFER_SIZE_SECONDS).toInt())
                val byteBuffer = ByteArray(buffer.size * 2)
                var speechDetected = false
                val preSpeechBuffer = ArrayDeque<ByteArray>()
                // 保留约 0.8s 开口前的前置音频，软起首字不至于被门限判断丢掉；超出后滚存最旧块。
                val maxPreSpeechChunks = 8
                // 自动收麦：最近一次检测到语音的时间戳，开口后用于静音超时判定。
                var lastSpeechTime = 0L
                // 环境自适应基线与帧平滑状态（开口前估底噪，开口后冻结基线）。
                var smoothedRms = 0.0
                var baselineRms = 0.0
                var baselineFrames = 0
                var consecutiveVoiceFrames = 0
                var consecutiveSilentFrames = 0

                while (!interrupted() && !stopRequested && !releaseRequested) {
                    if (autoStopEnabled && speechDetected &&
                        consecutiveSilentFrames >= SILENCE_CONFIRM_FRAMES &&
                        System.currentTimeMillis() - lastSpeechTime > AUTO_STOP_TIMEOUT_MS) {
                        Log.d(TAG, "auto stop timeout reached, ending session")
                        autoStopTimeout = true
                        requestStop()
                        break
                    }
                    val nread = recorder.read(buffer, 0, buffer.size)
                    if (nread > 0) {
                        for (i in 0 until nread) {
                            val sample = buffer[i].toInt()
                            byteBuffer[i * 2] = (sample and 0xFF).toByte()
                            byteBuffer[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
                        }
                        val chunk = byteBuffer.copyOf(nread * 2)
                        val rms = frameRms(chunk)
                        // 波形幅度取 RMS 相对环境基线的余量；余量低于底噪裁剪线记 0。
                        val headroom = (rms - baselineRms).coerceAtLeast(0.0)
                        val ampLevel = if (headroom < AMP_NOISE_FLOOR) 0f else
                            ((headroom - AMP_NOISE_FLOOR) / AMP_SCALE).toFloat().coerceIn(0f, 1f)
                        Log.d(TAG, "wave rms=${rms.toInt()} baseline=${baselineRms.toInt()} amp=$ampLevel")
                        val spectrum = spectrumAnalyzer.analyze(buffer, nread)
                        mainHandler.post {
                            amplitudeCallback?.invoke(ampLevel.coerceIn(0f, 1f))
                            spectrumCallback?.invoke(spectrum)
                        }
                        smoothedRms = RMS_SMOOTH_ALPHA * smoothedRms + (1 - RMS_SMOOTH_ALPHA) * rms

                        // 未开口：基线只吸收接近底噪的低能量帧，人声/瞬态尖峰不并入，避免基线被抬高；
                        // 一旦开口，基线冻结，不再把说话声算进去。
                        if (!speechDetected) {
                            if (baselineFrames == 0) {
                                baselineRms = rms
                            } else if (baselineRms <= NOISE_FLOOR || rms <= baselineRms * BASELINE_ACCEPT_FACTOR) {
                                // 冷启动：基线还在地板附近时直接跟随，避免卡在 0 起不来；
                                // 稳态后只吸收接近底噪的低能量帧，人声/尖峰不并入。
                                baselineRms = BASELINE_FOLLOW_ALPHA * baselineRms +
                                        (1 - BASELINE_FOLLOW_ALPHA) * rms
                            }
                            baselineFrames++
                        }
                        val silenceThreshold = kotlin.math.max(NOISE_FLOOR, baselineRms * NOISE_MARGIN)
                        val voiced = smoothedRms > silenceThreshold

                        if (!speechDetected) {
                            preSpeechBuffer.addLast(chunk)
                            if (preSpeechBuffer.size > maxPreSpeechChunks) {
                                preSpeechBuffer.removeFirst()
                            }
                            if (voiced) {
                                consecutiveVoiceFrames++
                                if (consecutiveVoiceFrames >= VOICE_CONFIRM_FRAMES) {
                                    speechDetected = true
                                    lastSpeechTime = System.currentTimeMillis()
                                    while (preSpeechBuffer.isNotEmpty()) {
                                        currentBackend.processAudioChunk(preSpeechBuffer.removeFirst())
                                    }
                                }
                            } else {
                                consecutiveVoiceFrames = 0
                            }
                        } else {
                            if (voiced) {
                                consecutiveSilentFrames = 0
                                lastSpeechTime = System.currentTimeMillis()
                            } else {
                                consecutiveSilentFrames++
                            }
                            currentBackend.processAudioChunk(chunk)
                        }
                    } else if (nread < 0) {
                        if (!stopRequested && !releaseRequested) {
                            Log.w(TAG, "AudioRecord.read returned $nread")
                        }
                        break
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Recording worker failed", e)
                mainHandler.post {
                    if (!stopRequested && !releaseRequested) {
                        errorCallback?.invoke("录音过程发生错误：${e.message ?: "未知错误"}", false)
                        setState(RecognitionState.ERROR)
                    }
                }
            } finally {
                try {
                    recorder?.let {
                        if (it.recordingState == AudioRecord.RECORDSTATE_RECORDING) it.stop()
                    }
                } catch (_: Exception) { }
                try { recorder?.release() } catch (_: Exception) { }
                audioRecord = null
                if (backendStartAttempted) {
                    try { currentBackend.stop() } catch (e: Exception) {
                        Log.w(TAG, "ASR backend stop failed", e)
                    }
                }
                // 未开启常驻：说完即释放后端句柄，下次识别重新加载，不在内存常驻。
                if (AsrBackendFactory.releaseIfNotKeptAlive(context)) {
                    synchronized(preloadLock) { backend = null }
                }
                onRecordingThreadFinished(this)
                // 自动收麦超时结束：通知上层完成最后定稿与界面回收（主线程）。
                if (autoStopTimeout && !releaseRequested) {
                    mainHandler.post { onAutoFinish?.invoke() }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(): AudioRecord? {
        val minBufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        val bufferSize = maxOf(minBufferSize, SAMPLE_RATE * 2)
        try {
            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
                bufferSize
            )
            if (record.state == AudioRecord.STATE_INITIALIZED) {
                return record
            }
            record.release()
        } catch (_: Exception) {
        }
        return null
    }
}

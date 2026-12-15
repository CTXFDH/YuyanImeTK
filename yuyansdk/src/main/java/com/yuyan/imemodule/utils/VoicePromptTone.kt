package com.yuyan.imemodule.utils

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.prefs.InputFeedbacks
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * 语音输入的状态提示音（开始/结束）。
 *
 * 提示音用代码实时合成（正弦音 + 起音淡入 + 指数衰减），不依赖任何音频素材：
 * 开始时是上扬的两连音（"叮—咚"），结束时是单个低音，听感接近系统通知音。
 *
 * 静音规则：按键音被静音（静音时段 / 「静音30分」）或系统关闭了“触摸音效”时不出声。
 */
object VoicePromptTone {
    private const val SAMPLE_RATE = 44_100
    private const val MAX_AMPLITUDE = 0.42

    private class Note(val freq: Double, val durationMs: Int, val delayMs: Int = 0)

    // 开始：A5 → E6 上扬两连音
    private val startNotes = listOf(
        Note(880.00, durationMs = 110),
        Note(1318.51, durationMs = 150, delayMs = 80)
    )

    // 结束：E5 单音收尾
    private val stopNotes = listOf(Note(659.25, durationMs = 150))

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentTrack: AudioTrack? = null
    private var releaseRunnable: Runnable? = null

    /** 语音开始聆听的提示音 */
    fun playStart() = play(startNotes)

    /** 语音结束的提示音 */
    fun playStop() = play(stopNotes)

    private fun play(notes: List<Note>) {
        val context = Launcher.instance.context
        if (InputFeedbacks.isSilentNow()) return
        if (!isSystemSoundEffectEnabled(context)) return

        val totalMs = notes.maxOf { it.delayMs + it.durationMs }
        val totalSamples = SAMPLE_RATE * totalMs / 1000
        val buffer = ShortArray(totalSamples)
        for (note in notes) {
            val startSample = SAMPLE_RATE * note.delayMs / 1000
            val noteSamples = SAMPLE_RATE * note.durationMs / 1000
            for (i in 0 until noteSamples) {
                val index = startSample + i
                if (index >= totalSamples) break
                val seconds = i.toDouble() / SAMPLE_RATE
                val progress = i.toDouble() / noteSamples
                val attack = (progress / 0.05).coerceAtMost(1.0)   // 5% 淡入，避免起音爆响
                val decay = exp(-4.5 * progress)                    // 指数衰减，像"叮"的一声
                val sample = sin(2 * PI * note.freq * seconds) * attack * decay
                val value = (buffer[index] + sample * Short.MAX_VALUE * MAX_AMPLITUDE)
                    .coerceIn(Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble()).toInt()
                buffer[index] = value.toShort()
            }
        }

        releaseTrack()
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(buffer.size * 2)
                .build()
        } catch (_: Throwable) {
            return
        }
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return
        }
        runCatching { track.write(buffer, 0, buffer.size) }
        currentTrack = track
        runCatching { track.play() }

        val runnable = Runnable { releaseTrack(track) }
        releaseRunnable = runnable
        mainHandler.postDelayed(runnable, totalMs.toLong() + 150L)
    }

    private fun releaseTrack(target: AudioTrack? = currentTrack) {
        releaseRunnable?.let { mainHandler.removeCallbacks(it) }
        releaseRunnable = null
        val track = target ?: return
        if (currentTrack === track) currentTrack = null
        runCatching { if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop() }
        runCatching { track.release() }
    }

    private fun isSystemSoundEffectEnabled(context: android.content.Context): Boolean = try {
        Settings.System.getInt(context.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, 1) != 0
    } catch (_: Throwable) {
        true
    }
}

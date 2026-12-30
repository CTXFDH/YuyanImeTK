package com.yuyan.imemodule.utils

import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import androidx.preference.PreferenceManager
import com.yuyan.imemodule.R
import com.yuyan.imemodule.application.Launcher

/**
 * 语音输入的开始 / 结束提示音。
 *
 * 音频素材与 CyIME 保持同一套（res/raw/voice_start.wav、voice_end.wav），
 * 声音、时长、听感完全一致：开始是一声上扬的“叮咚”，结束是一声“叮”。
 *
 * 说明：这是语音功能本身的反馈音，与按键音设置无关——
 * 按键音静音时段、「静音30分」、系统“触摸音效”开关都不会让它静音。
 * 仅受设置页“提示音”开关控制，默认开启。
 */
object VoicePromptTone {
    private const val PREF_TIP_SOUND_ENABLED = "voice_tip_sound_enable"

    private val mainHandler = Handler(Looper.getMainLooper())

    private var soundPool: SoundPool? = null
    private var startSoundId = 0
    private var endSoundId = 0
    private val loadedIds = HashSet<Int>()

    /** 提前加载素材，保证第一次点语音键就有声音 */
    fun preload() {
        if (soundPool != null) return
        val pool = try {
            SoundPool.Builder()
                .setMaxStreams(2)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()
        } catch (_: Throwable) {
            return
        }
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) loadedIds.add(sampleId)
        }
        val context = Launcher.instance.context
        startSoundId = runCatching { pool.load(context, R.raw.voice_start, 1) }.getOrDefault(0)
        endSoundId = runCatching { pool.load(context, R.raw.voice_end, 1) }.getOrDefault(0)
        soundPool = pool
    }

    /** 提示音开关：设置页关闭后，开始 / 结束聆听都不再发声。 */
    private fun tipSoundEnabled(): Boolean =
        PreferenceManager.getDefaultSharedPreferences(Launcher.instance.context)
            .getBoolean(PREF_TIP_SOUND_ENABLED, true)

    /** 开始聆听的提示音 */
    fun playStart() { if (tipSoundEnabled()) play(startSoundId, retries = 3) }

    /** 结束聆听的提示音 */
    fun playStop() { if (tipSoundEnabled()) play(endSoundId, retries = 3) }

    private fun play(soundId: Int, retries: Int) {
        preload()
        val pool = soundPool
        if (pool == null || soundId == 0) return
        val streamId = runCatching { pool.play(soundId, 1f, 1f, 1, 0, 1f) }.getOrDefault(0)
        if (streamId == 0 && retries > 0 && soundId !in loadedIds) {
            // 素材还没加载完（冷启动第一次点）时稍后重试，避免丢音
            mainHandler.postDelayed({ play(soundId, retries - 1) }, 120L)
        }
    }
}

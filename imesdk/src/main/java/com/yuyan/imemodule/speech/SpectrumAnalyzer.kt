package com.yuyan.imemodule.speech

import android.util.Log
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 轻量 FFT 频谱分析器：把一帧 PCM 采样拆成 [bandCount] 个对数频段，
 * 每个频段输出 0~1 的归一化能量，供频谱可视化使用。
 */
class SpectrumAnalyzer(
    private val fftSize: Int = 512,
    private val sampleRate: Int = 16000,
    private val bandCount: Int = 16,
) {
    private val bandEdges: IntArray
    private val re = FloatArray(fftSize)
    private val im = FloatArray(fftSize)
    private val hannWindow = FloatArray(fftSize) { i ->
        0.5f - 0.5f * cos(2.0 * PI * i / (fftSize - 1)).toFloat()
    }
    // 各频段底噪基线：开场若干帧取最低能量作为稳态底噪，之后明显高于它才算有效语音。
    private val bandBaseline = FloatArray(bandCount) { -120f }
    private var warmupFrames = 5
    // 高于底噪基线多少 dB 才算该频段有语音。
    private val noiseMarginDb = 8f

    init {
        val fMin = 80.0
        val fMax = 7500.0
        val binWidth = sampleRate.toDouble() / fftSize
        val edges = IntArray(bandCount + 1)
        for (i in 0..bandCount) {
            val freq = fMin * (fMax / fMin).pow(i.toDouble() / bandCount)
            edges[i] = (freq / binWidth).toInt().coerceIn(0, fftSize / 2 - 1)
        }
        for (i in 1..bandCount) {
            if (edges[i] <= edges[i - 1]) edges[i] = (edges[i - 1] + 1).coerceAtMost(fftSize / 2 - 1)
        }
        bandEdges = edges
    }

    fun analyze(samples: ShortArray, length: Int): FloatArray {
        val n = fftSize
        val offset = (length - n).coerceAtLeast(0)
        for (i in 0 until n) {
            val src = offset + i
            val v = if (src < length) samples[src].toFloat() else 0f
            re[i] = v * hannWindow[i]
            im[i] = 0f
        }
        fft(re, im, n)

        val dbs = FloatArray(bandCount)
        for (b in 0 until bandCount) {
            var energy = 0f
            for (bin in bandEdges[b] until bandEdges[b + 1]) {
                energy += re[bin] * re[bin] + im[bin] * im[bin]
            }
            val db = 20f * log10(sqrt(energy) / 32768f + 1e-5f)
            dbs[b] = db
        }

        // 开场若干帧取各频段最低能量作为稳态底噪基线。
        if (warmupFrames > 0) {
            for (b in 0 until bandCount) {
                if (dbs[b] < bandBaseline[b]) bandBaseline[b] = dbs[b]
            }
            warmupFrames--
        }

        // 频段级相对门限：低于底噪基线 + 余量视为无有效声音，记到底噪以下。
        val voicedDb = FloatArray(bandCount) { b ->
            if (dbs[b] < bandBaseline[b] + noiseMarginDb) -120f else dbs[b]
        }

        // 固定量程映射：地板抬高到贴近底噪，避免安静底噪被拉伸成高谱。
        val floorDb = -28f
        val ceilDb = -5f
        val range = ceilDb - floorDb
        Log.d("SpectrumAnalyzer", "db max=${dbs.max().toInt()} avg=${dbs.average().toFloat().toInt()}")
        return FloatArray(bandCount) { b ->
            ((voicedDb[b] - floorDb) / range).coerceIn(0f, 1f)
        }
    }

    private fun fft(re: FloatArray, im: FloatArray, n: Int) {
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wRe = cos(angle).toFloat()
            val wIm = sin(angle).toFloat()
            for (i in 0 until n step len) {
                var curRe = 1f
                var curIm = 0f
                val half = len / 2
                for (k in 0 until half) {
                    val aRe = re[i + k]
                    val aIm = im[i + k]
                    val bRe = re[i + k + half] * curRe - im[i + k + half] * curIm
                    val bIm = re[i + k + half] * curIm + im[i + k + half] * curRe
                    re[i + k] = aRe + bRe
                    im[i + k] = aIm + bIm
                    re[i + k + half] = aRe - bRe
                    im[i + k + half] = aIm - bIm
                    val nRe = curRe * wRe - curIm * wIm
                    curIm = curRe * wIm + curIm * wRe
                    curRe = nRe
                }
            }
            len = len shl 1
        }
    }
}

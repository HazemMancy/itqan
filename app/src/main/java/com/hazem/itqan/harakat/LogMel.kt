package com.hazem.itqan.harakat

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin

/**
 * Whisper's 80-bin log-mel spectrogram of 16 kHz audio, at its real length (no 30 s padding): a 400-point periodic Hann
 * window every 160 samples, centred with reflect padding, power spectrum, Slaney mel filters from 0 to 8 kHz, log10,
 * floored 8 below the loudest value, then (x + 4) / 4. The last frame is dropped, as Whisper's feature extractors do.
 */
object LogMel {
    const val RATE = 16_000
    const val N_FFT = 400
    const val HOP = 160
    const val N_MELS = 80
    private const val BINS = N_FFT / 2 + 1

    private val window = FloatArray(N_FFT) { i -> (0.5 - 0.5 * cos(2 * PI * i / N_FFT)).toFloat() }
    private val cosTable = FloatArray(BINS * N_FFT) { k -> cos(2 * PI * (k / N_FFT) * (k % N_FFT) / N_FFT).toFloat() }
    private val sinTable = FloatArray(BINS * N_FFT) { k -> sin(2 * PI * (k / N_FFT) * (k % N_FFT) / N_FFT).toFloat() }

    /** [N_MELS] x [BINS] Slaney-normalised triangular filters (librosa's defaults). */
    val filters: Array<FloatArray> by lazy { melFilters() }

    /** Number of frames [compute] returns for [samples] samples. */
    fun frames(samples: Int): Int = samples / HOP

    /** Returns the spectrogram as [N_MELS] rows of [frames] values, row after row. */
    fun compute(audio: FloatArray): FloatArray {
        val n = frames(audio.size)
        if (n <= 0) return FloatArray(0)
        val pad = N_FFT / 2
        fun at(i: Int): Float {
            // Reflect padding without repeating the edge sample.
            var j = i - pad
            val last = audio.size - 1
            while (j < 0 || j > last) {
                if (j < 0) j = -j
                if (j > last) j = 2 * last - j
            }
            return audio[j]
        }
        val out = FloatArray(N_MELS * n)
        val frame = FloatArray(N_FFT)
        val power = FloatArray(BINS)
        var top = Float.NEGATIVE_INFINITY
        for (t in 0 until n) {
            val start = t * HOP
            for (i in 0 until N_FFT) frame[i] = at(start + i) * window[i]
            for (k in 0 until BINS) {
                var re = 0f
                var im = 0f
                val base = k * N_FFT
                for (i in 0 until N_FFT) {
                    re += frame[i] * cosTable[base + i]
                    im -= frame[i] * sinTable[base + i]
                }
                power[k] = re * re + im * im
            }
            for (m in 0 until N_MELS) {
                val f = filters[m]
                var s = 0f
                for (k in 0 until BINS) s += f[k] * power[k]
                val v = log10(max(s.toDouble(), 1e-10)).toFloat()
                out[m * n + t] = v
                if (v > top) top = v
            }
        }
        val floor = top - 8f
        for (i in out.indices) out[i] = (max(out[i], floor) + 4f) / 4f
        return out
    }

    private fun hzToMel(f: Double): Double {
        val fsp = 200.0 / 3
        val minLogHz = 1000.0
        val minLogMel = minLogHz / fsp
        val logStep = ln(6.4) / 27.0
        return if (f >= minLogHz) minLogMel + ln(f / minLogHz) / logStep else f / fsp
    }

    private fun melToHz(m: Double): Double {
        val fsp = 200.0 / 3
        val minLogHz = 1000.0
        val minLogMel = minLogHz / fsp
        val logStep = ln(6.4) / 27.0
        return if (m >= minLogMel) minLogHz * exp(logStep * (m - minLogMel)) else fsp * m
    }

    private fun melFilters(): Array<FloatArray> {
        val fft = DoubleArray(BINS) { it * (RATE / 2.0) / (BINS - 1) }
        val lo = hzToMel(0.0)
        val hi = hzToMel(RATE / 2.0)
        val melF = DoubleArray(N_MELS + 2) { melToHz(lo + (hi - lo) * it / (N_MELS + 1)) }
        return Array(N_MELS) { i ->
            val enorm = 2.0 / (melF[i + 2] - melF[i])
            FloatArray(BINS) { k ->
                val lower = (fft[k] - melF[i]) / (melF[i + 1] - melF[i])
                val upper = (melF[i + 2] - fft[k]) / (melF[i + 2] - melF[i + 1])
                (max(0.0, minOf(lower, upper)) * enorm).toFloat()
            }
        }
    }
}

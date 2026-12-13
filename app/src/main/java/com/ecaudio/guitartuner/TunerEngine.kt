package com.ecaudio.guitartuner

import kotlin.math.*

data class PitchResult(val hz: Double, val clarity: Double, val confidence: Double)

/**
 * McLeod-style normalized difference detector.
 * It favors the first strong periodic peak, reducing octave errors when
 * a guitar string's second harmonic is louder than its fundamental.
 */
class TunerEngine(private val sampleRate: Int = 48000) {
    fun detect(input: ShortArray, inputSampleRate: Int = sampleRate): PitchResult? {
        if (input.size < 4096 || inputSampleRate < 8000) return null

        val x = DoubleArray(input.size) { input[it] / 32768.0 }
        val mean = x.average()
        var energy = 0.0
        for (i in x.indices) {
            x[i] -= mean
            energy += x[i] * x[i]
        }
        val rms = sqrt(energy / x.size)
        if (rms < 0.0025) return null

        // Hann window reduces edge discontinuities without changing pitch.
        for (i in x.indices) {
            val window = 0.5 - 0.5 * cos(2.0 * PI * i / (x.size - 1))
            x[i] *= window
        }

        val minLag = (inputSampleRate / 1400.0).toInt().coerceAtLeast(2)
        val maxLag = (inputSampleRate / 62.0).toInt().coerceAtMost(x.size / 2)
        if (maxLag <= minLag + 2) return null

        val nsdf = DoubleArray(maxLag + 2)
        for (lag in 1..maxLag) {
            var correlation = 0.0
            var normalization = 0.0
            val limit = x.size - lag
            for (i in 0 until limit) {
                val a = x[i]
                val b = x[i + lag]
                correlation += a * b
                normalization += a * a + b * b
            }
            nsdf[lag] = if (normalization > 1e-15) 2.0 * correlation / normalization else 0.0
        }

        // Locate positive local maxima; prefer the earliest strong peak
        // instead of blindly choosing a harmonic or the largest later peak.
        val peaks = ArrayList<Int>()
        var strongest = 0.0
        for (lag in minLag + 1 until maxLag) {
            val value = nsdf[lag]
            if (value > 0.0 && value >= nsdf[lag - 1] && value > nsdf[lag + 1]) {
                peaks.add(lag)
                if (value > strongest) strongest = value
            }
        }
        if (peaks.isEmpty() || strongest < 0.55) return null
        val threshold = strongest * 0.90
        val candidate = peaks.firstOrNull { nsdf[it] >= threshold } ?: return null

        val left = nsdf[candidate - 1]
        val center = nsdf[candidate]
        val right = nsdf[candidate + 1]
        val denominator = left - 2.0 * center + right
        val offset = if (abs(denominator) > 1e-12) {
            (0.5 * (left - right) / denominator).coerceIn(-0.5, 0.5)
        } else 0.0

        val frequency = inputSampleRate / (candidate + offset)
        if (!frequency.isFinite() || frequency !in 60.0..1400.0) return null

        val clarity = center.coerceIn(0.0, 1.0)
        if (clarity < 0.58) return null
        val confidence = (clarity * min(1.0, rms / 0.02)).coerceIn(0.0, 1.0)
        return PitchResult(frequency, clarity, confidence)
    }
}

class PitchSmoother {
    private val history = ArrayDeque<Double>()
    private var smoothed: Double? = null

    fun reset() {
        history.clear()
        smoothed = null
    }

    fun push(hz: Double): Double {
        history.addLast(hz)
        while (history.size > 5) history.removeFirst()
        val median = history.sorted()[history.size / 2]
        val previous = smoothed
        smoothed = if (previous == null ||
            abs(1200.0 * ln(median / previous) / ln(2.0)) > 180.0
        ) {
            median
        } else {
            // Smooth in log-frequency so the response is uniform in cents.
            exp(ln(previous) * 0.72 + ln(median) * 0.28)
        }
        return smoothed!!
    }
}

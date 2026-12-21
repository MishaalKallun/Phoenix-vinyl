package com.personal.tunog.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

/**
 * Spectrum analyzer for the retro player: the music's level in 16 bands, from 50 Hz to
 * 16 kHz, measured from the decoded audio on its way out (read only, so it never changes
 * the sound). It only runs while something on screen is showing it.
 */
object Spectrum {
    const val BANDS = 16

    /** Screens showing the analyzer; it measures only while this is above 0. */
    @Volatile var watchers = 0

    private val _levels = MutableStateFlow(FloatArray(BANDS))
    /** 0..1 per band, about 30 times a second. */
    val levels: StateFlow<FloatArray> = _levels.asStateFlow()

    private class BandPass(f: Double, fs: Int, q: Double = 2.2) {
        val b0: Double; val b2: Double; val a1: Double; val a2: Double
        var z1 = 0.0; var z2 = 0.0
        var energy = 0.0
        init {
            val w = 2 * PI * f / fs
            val alpha = sin(w) / (2 * q)
            val a0 = 1 + alpha
            b0 = alpha / a0; b2 = -alpha / a0
            a1 = -2 * cos(w) / a0; a2 = (1 - alpha) / a0
        }
        fun step(x: Double) {
            val y = b0 * x + z1
            z1 = -a1 * y + z2
            z2 = b2 * x - a2 * y
            energy += y * y
        }
    }

    private var rate = 0
    private var filters: Array<BandPass> = emptyArray()
    private var count = 0
    private var step = 1
    private val smooth = FloatArray(BANDS)

    /** Called by the audio output for each block of mono samples (-1..1). Audio thread. */
    fun feed(sampleRate: Int, mono: DoubleArray, n: Int) {
        if (sampleRate != rate) {
            rate = sampleRate
            step = if (sampleRate > 50_000) 2 else 1 // half the work for high-res files
            val fs = sampleRate / step
            filters = Array(BANDS) { i -> BandPass(50.0 * (16_000.0 / 50.0).pow(i / (BANDS - 1.0)).coerceAtMost(fs * 0.45), fs) }
            count = 0
        }
        var i = 0
        while (i < n) {
            val x = mono[i]
            for (f in filters) f.step(x)
            count++
            i += step
        }
        val window = rate / step / 30
        if (count >= window) {
            val out = FloatArray(BANDS)
            for (b in 0 until BANDS) {
                val rms = kotlin.math.sqrt(filters[b].energy / count)
                filters[b].energy = 0.0
                // -48 dB … -6 dB → 0 … 1 (a narrower window, so the bars move more), falling back gently
                val db = 20 * log10(rms.coerceAtLeast(1e-6)) + b * 0.4 // tilt: highs carry less energy
                val v = ((db + 48) / 42).toFloat().coerceIn(0f, 1f)
                smooth[b] = if (v > smooth[b]) v else smooth[b] * 0.82f + v * 0.18f
                out[b] = smooth[b]
            }
            count = 0
            _levels.value = out
        }
    }

    /** Lets the bars fall to rest when playback stops. False once they're down (stop calling). */
    fun idle(): Boolean {
        var moving = false
        for (b in 0 until BANDS) {
            smooth[b] = if (smooth[b] < 0.005f) 0f else smooth[b] * 0.85f
            if (smooth[b] > 0f) moving = true
        }
        _levels.value = smooth.copyOf()
        return moving
    }
}

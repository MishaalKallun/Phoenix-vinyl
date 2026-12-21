package com.personal.tunog.playback

import android.content.Context
import androidx.media3.common.Metadata
import org.json.JSONObject
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

/**
 * Volume levelling. Songs carrying ReplayGain tags use them; otherwise the app measures a
 * song's loudness (EBU R128 / ITU BS.1770) the first time it's played and evens it out from
 * the next play on, so quiet and loud masters sit at a similar level (-18 LUFS).
 */
class LoudnessStore(context: Context) {
    private val file = File(context.filesDir, "loudness.json")
    private val map = HashMap<String, Pair<Double, Double>>() // key -> (LUFS, peak 0..1)

    init {
        runCatching {
            if (file.exists()) {
                val o = JSONObject(file.readText())
                for (k in o.keys()) o.getJSONArray(k).let { map[k] = it.getDouble(0) to it.getDouble(1) }
            }
        }
    }

    @Synchronized fun get(key: String): Pair<Double, Double>? = map[key]

    /**
     * Called on the playback thread at a song change: remember it now, write the file a few
     * seconds later on a thread of its own, so the change of song never waits on the disk.
     */
    @Synchronized fun put(key: String, lufs: Double, peak: Double) {
        map[key] = lufs to peak
        if (savePending) return
        savePending = true
        saver.schedule({ save() }, 5, java.util.concurrent.TimeUnit.SECONDS)
    }

    private var savePending = false
    private val saver = java.util.concurrent.Executors.newSingleThreadScheduledExecutor()

    private fun save() {
        val o = JSONObject()
        synchronized(this) {
            savePending = false
            for ((k, v) in map) o.put(k, org.json.JSONArray().put(v.first).put(v.second))
        }
        runCatching {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(o.toString())
            tmp.renameTo(file)
        }
    }

    @Synchronized fun count() = map.size

    companion object {
        const val TARGET_LUFS = -18.0

        /** Gain that brings [lufs] to the target without letting [peak] clip; within -12…+6 dB. */
        fun gainFor(lufs: Double, peak: Double): Double {
            var g = (TARGET_LUFS - lufs).coerceIn(-12.0, 6.0)
            if (peak > 0) g = minOf(g, -20 * log10(peak) - 0.3)
            return g
        }

        private val rgTrack = Regex("""REPLAYGAIN_TRACK_GAIN\W+(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

        /** A stable name for a song from its tags (not its pictures), or null when it has none. */
        fun keyOf(m: Metadata?): String? {
            if (m == null || m.length() == 0) return null
            val text = (0 until m.length()).map { m[it] }
                .filterNot { it.javaClass.simpleName.contains("Picture") || it.javaClass.simpleName.contains("Apic") }
                .joinToString("|") { it.toString() }
            if (text.isBlank()) return null
            return text.hashCode().toUInt().toString(16) + ":" + text.length
        }

        /** ReplayGain track gain from the tags, if the song has one. */
        fun replayGainOf(m: Metadata?): Double? {
            if (m == null) return null
            for (i in 0 until m.length()) {
                rgTrack.find(m[i].toString())?.let { return it.groupValues[1].toDoubleOrNull() }
            }
            return null
        }
    }
}

/** Integrated loudness meter (ITU-R BS.1770-4, K-weighted, gated). */
class LoudnessMeter(private val rate: Int, private val channels: Int) {
    private class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double)

    // K-weighting: a high shelf (+4 dB) then a high-pass, designed for this sample rate
    private val shelf: Biquad = run {
        val f0 = 1681.974450955533; val g = 3.999843853973347; val q = 0.7071752369554196
        val k = kotlin.math.tan(PI * f0 / rate)
        val vh = 10.0.pow(g / 20); val vb = vh.pow(0.4996667741545416)
        val a0 = 1 + k / q + k * k
        Biquad((vh + vb * k / q + k * k) / a0, 2 * (k * k - vh) / a0, (vh - vb * k / q + k * k) / a0,
            2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
    }
    private val hp: Biquad = run {
        val f0 = 38.13547087602444; val q = 0.5003270373238773
        val k = kotlin.math.tan(PI * f0 / rate)
        val a0 = 1 + k / q + k * k
        Biquad(1.0, -2.0, 1.0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
    }

    private val z = Array(channels) { DoubleArray(4) }
    private val subLen = rate / 10 // 100 ms
    private var subCount = 0
    private var subSum = 0.0
    private val subs = ArrayList<Double>()
    var peak = 0.0; private set

    /** Seconds measured so far. */
    val seconds: Double get() = subs.size / 10.0

    fun reset() { for (s in z) s.fill(0.0) }

    /** One frame: a sample per channel, each -1…1. */
    fun add(ch: Int, x: Double) {
        val ax = abs(x)
        if (ax > peak) peak = ax
        val s = z[ch]
        val y1 = shelf.b0 * x + s[0]
        s[0] = shelf.b1 * x - shelf.a1 * y1 + s[1]
        s[1] = shelf.b2 * x - shelf.a2 * y1
        val y2 = hp.b0 * y1 + s[2]
        s[2] = hp.b1 * y1 - hp.a1 * y2 + s[3]
        s[3] = hp.b2 * y1 - hp.a2 * y2
        subSum += y2 * y2
        if (ch == channels - 1 && ++subCount >= subLen) {
            subs += subSum / subCount
            subSum = 0.0; subCount = 0
        }
    }

    /** Integrated loudness in LUFS, or null when there isn't enough to judge. */
    fun integrated(): Double? {
        if (subs.size < 4) return null
        // 400 ms blocks, 75% overlap
        val blocks = DoubleArray(subs.size - 3) { (subs[it] + subs[it + 1] + subs[it + 2] + subs[it + 3]) / 4 }
        fun lufs(e: Double) = -0.691 + 10 * log10(e.coerceAtLeast(1e-12))
        val abs = blocks.filter { lufs(it) > -70 }
        if (abs.isEmpty()) return null
        val rel = lufs(abs.average()) - 10
        val gated = abs.filter { lufs(it) > rel }
        return if (gated.isEmpty()) null else lufs(gated.average())
    }
}

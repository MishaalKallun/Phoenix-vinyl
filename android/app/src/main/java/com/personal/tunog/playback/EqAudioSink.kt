package com.personal.tunog.playback

import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.pow

/**
 * Sits in front of the audio output and, when asked to, shapes the sound: the equalizer and
 * volume levelling. It works on decoded PCM in the source's own format (16/24/32-bit or
 * float), so 24-bit files keep their resolution. With both off (or neutral) buffers pass
 * through untouched and playback stays bit-perfect.
 *
 * The output is told about each new song at the exact sample where it starts (a new
 * [configure] with that song's tags), so per-song levelling never lands mid-song.
 */
class EqAudioSink(sink: AudioSink, private val store: EqStore) : ForwardingAudioSink(sink) {
    private var encoding = C.ENCODING_INVALID
    private var channels = 0
    private var rate = 0

    // ---- levelling for the current song
    private var songKey: String? = null
    private var levelDb = 0.0
    private var meter: LoudnessMeter? = null

    // ---- EQ filters
    private var built: EqProfile? = null
    private var builtLevel = Double.NaN
    private var builtRate = 0
    private var filters: Array<Peak> = emptyArray()
    private var pre = 1.0
    /** [channel][band][z1, z2] */
    private var z: Array<Array<DoubleArray>> = emptyArray()

    // The same buffer is handed back when the output was full; never process it twice.
    private var lastBuffer: ByteBuffer? = null
    private var lastPts = Long.MIN_VALUE
    /** A buffer handed over untouched that the output hasn't taken all of yet. */
    private var passBuffer: ByteBuffer? = null
    private var passPts = Long.MIN_VALUE
    /** Our processed copy of the decoder's (read-only) buffer, and where that buffer started. */
    private var out: ByteBuffer = ByteBuffer.allocateDirect(0)
    private var inputStart = 0
    private var measuredBuffer: ByteBuffer? = null
    private var measuredPts = Long.MIN_VALUE

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        finishSong()
        encoding = if (inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW) inputFormat.pcmEncoding else C.ENCODING_INVALID
        channels = inputFormat.channelCount
        rate = inputFormat.sampleRate
        startSong(inputFormat)
        resetState()
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    private fun startSong(f: Format) {
        val key = LoudnessStore.keyOf(f.metadata)
        val tag = LoudnessStore.replayGainOf(f.metadata)
        songKey = key
        val known = key?.let { store.loudness.get(it) }
        levelDb = when {
            tag != null -> tag.coerceIn(-12.0, 6.0)
            known != null -> LoudnessStore.gainFor(known.first, known.second)
            else -> 0.0
        }
        // learn songs we know nothing about yet — only while levelling is on; measuring runs
        // filters over every sample, which a slow player shouldn't pay for when it's unused
        meter = if (store.levellingOn && tag == null && known == null && key != null && rate > 0 && channels > 0 && bytesPerSample() > 0)
            LoudnessMeter(rate, channels) else null
        Log.d(TAG, "song key=$key tag=$tag known=${known?.first} level=%.1f dB".format(levelDb))
    }

    private fun finishSong() {
        val m = meter ?: return
        val key = songKey ?: return
        meter = null
        if (m.seconds < 30) return // too little heard to judge
        val l = m.integrated() ?: return
        store.loudness.put(key, l, m.peak)
        Log.d(TAG, "measured key=$key %.1f LUFS peak %.3f over %.0f s".format(l, m.peak, m.seconds))
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        // A buffer the output couldn't take in full comes back again: measure each one once.
        if (buffer !== measuredBuffer || presentationTimeUs != measuredPts) {
            measuredBuffer = buffer
            measuredPts = presentationTimeUs
            meter?.let { measure(buffer, it) }
            if (Spectrum.watchers > 0) spectrum(buffer)
        }
        // The output must be handed the same buffer until it has taken all of it: one that
        // started out untouched stays untouched, even if shaping is switched on meanwhile.
        if (buffer === passBuffer && presentationTimeUs == passPts) {
            val done = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
            if (done || !buffer.hasRemaining()) { passBuffer = null; passPts = Long.MIN_VALUE }
            return done
        }
        passBuffer = null
        val retry = buffer === lastBuffer && presentationTimeUs == lastPts
        if (!retry) {
            lastBuffer = null
            val p = store.active
            val level = if (store.levellingOn) levelDb else 0.0
            val cross = store.crossfeedOn && channels == 2
            val shaping = p != null || abs(level) >= 0.05 || cross
            if (shaping && rate > 0 && channels > 0 && bytesPerSample() > 0) {
                // copy, then shape the copy (the decoder's buffer can't be written to)
                val n = buffer.remaining()
                if (out.capacity() < n) out = ByteBuffer.allocateDirect(n * 2).order(ByteOrder.nativeOrder())
                out.clear()
                inputStart = buffer.position()
                out.put(buffer.duplicate())
                out.flip()
                process(out, p, level, cross)
                lastBuffer = buffer
                lastPts = presentationTimeUs
            } else if (built != null || !builtLevel.isNaN()) {
                built = null; builtLevel = Double.NaN; filters = emptyArray()
            }
        }
        if (lastBuffer !== buffer) {
            val done = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
            if (!done && buffer.hasRemaining()) { passBuffer = buffer; passPts = presentationTimeUs }
            return done
        }
        // hand over the processed copy, then mark the same amount of the original as used
        val done = super.handleBuffer(out, presentationTimeUs, encodedAccessUnitCount)
        buffer.position(inputStart + out.position())
        if (done || !out.hasRemaining()) { lastBuffer = null; lastPts = Long.MIN_VALUE }
        return done
    }

    override fun flush() {
        resetState()
        meter?.reset()
        super.flush()
    }

    override fun reset() {
        finishSong()
        super.reset()
    }

    private fun bytesPerSample() = when (encoding) {
        C.ENCODING_PCM_16BIT -> 2
        C.ENCODING_PCM_24BIT -> 3
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
        else -> 0
    }

    private fun resetState() {
        lastBuffer = null
        lastPts = Long.MIN_VALUE
        passBuffer = null
        passPts = Long.MIN_VALUE
        measuredBuffer = null
        measuredPts = Long.MIN_VALUE
        for (ch in z) for (b in ch) { b[0] = 0.0; b[1] = 0.0 }
        lpL = 0.0; lpR = 0.0
    }

    // ---- crossfeed: each ear also hears the other side, low-passed and a little quieter,
    // the way speakers sound. Softens hard-panned old stereo on headphones.
    private var lpL = 0.0
    private var lpR = 0.0
    private var ys = DoubleArray(2)

    private fun sample(b: ByteBuffer, at: Int): Double = when (encoding) {
        C.ENCODING_PCM_16BIT -> b.getShort(at) / 32768.0
        C.ENCODING_PCM_24BIT -> {
            val v = (b.get(at).toInt() and 0xff) or ((b.get(at + 1).toInt() and 0xff) shl 8) or (b.get(at + 2).toInt() shl 16)
            v / 8388608.0
        }
        C.ENCODING_PCM_32BIT -> b.getInt(at) / 2147483648.0
        else -> b.getFloat(at).toDouble()
    }

    private var mono = DoubleArray(0)

    /** Feeds the spectrum analyzer with a mono mix (reads only). */
    private fun spectrum(buffer: ByteBuffer) {
        val bytes = bytesPerSample()
        if (bytes == 0 || channels == 0 || rate == 0) return
        val b = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val frame = bytes * channels
        val frames = (b.limit() - b.position()) / frame
        if (mono.size < frames) mono = DoubleArray(frames)
        var pos = b.position()
        for (i in 0 until frames) {
            var s = 0.0
            for (ch in 0 until channels) s += sample(b, pos + ch * bytes)
            mono[i] = s / channels
            pos += frame
        }
        Spectrum.feed(rate, mono, frames)
    }

    /** Feeds the loudness meter (reads only; the song itself is untouched). */
    private fun measure(buffer: ByteBuffer, m: LoudnessMeter) {
        val b = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val bytes = bytesPerSample()
        val frame = bytes * channels
        var pos = b.position()
        val end = b.limit()
        while (pos + frame <= end) {
            for (ch in 0 until channels) m.add(ch, sample(b, pos + ch * bytes))
            pos += frame
        }
    }

    private fun rebuild(p: EqProfile?, level: Double) {
        val newFilters = if (p == null) emptyArray() else EQ_BANDS.indices
            .filter { abs(p.gains[it]) >= 0.05f && EQ_BANDS[it] < rate * 0.45f }
            .map { Peak(EQ_BANDS[it], p.gains[it], rate) }.toTypedArray()
        // keep filter memory across gain changes so slider moves don't click
        if (newFilters.size != filters.size || z.size != channels) {
            z = Array(channels) { Array(newFilters.size) { DoubleArray(2) } }
        }
        filters = newFilters
        pre = 10.0.pow(((p?.preamp ?: 0f) + level) / 20.0)
        built = p
        builtLevel = level
        builtRate = rate
    }

    private fun process(buffer: ByteBuffer, p: EqProfile?, level: Double, cross: Boolean) {
        if (p !== built || level != builtLevel || builtRate != rate) rebuild(p, level)
        val b = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val bytes = bytesPerSample()
        val frame = bytes * channels
        var pos = b.position()
        val end = b.limit()
        if (ys.size < channels) ys = DoubleArray(channels)
        val lpA = kotlin.math.exp(-2.0 * Math.PI * CROSS_HZ / rate)
        while (pos + frame <= end) {
            for (ch in 0 until channels) {
                val at = pos + ch * bytes
                var y = sample(b, at) * pre
                val st = z[ch]
                for (k in filters.indices) {
                    val f = filters[k]
                    val s = st[k]
                    val o = f.b0 * y + s[0]
                    s[0] = f.b1 * y - f.a1 * o + s[1]
                    s[1] = f.b2 * y - f.a2 * o
                    y = o
                }
                ys[ch] = y
            }
            if (cross) {
                val l = ys[0]; val r = ys[1]
                lpL = (1 - lpA) * l + lpA * lpL
                lpR = (1 - lpA) * r + lpA * lpR
                ys[0] = (l + CROSS_LEVEL * lpR) / (1 + CROSS_LEVEL)
                ys[1] = (r + CROSS_LEVEL * lpL) / (1 + CROSS_LEVEL)
            }
            for (ch in 0 until channels) {
                val at = pos + ch * bytes
                var y = ys[ch]
                if (y > 1.0) y = 1.0 else if (y < -1.0) y = -1.0
                when (encoding) {
                    C.ENCODING_PCM_16BIT -> b.putShort(at, (y * 32767.0).toInt().toShort())
                    C.ENCODING_PCM_24BIT -> {
                        val v = (y * 8388607.0).toInt()
                        b.put(at, v.toByte()); b.put(at + 1, (v shr 8).toByte()); b.put(at + 2, (v shr 16).toByte())
                    }
                    C.ENCODING_PCM_32BIT -> b.putInt(at, (y * 2147483647.0).toLong().toInt())
                    else -> b.putFloat(at, y.toFloat())
                }
            }
            pos += frame
        }
    }

    companion object {
        private const val TAG = "EqSink"
        private const val CROSS_HZ = 700.0
        private const val CROSS_LEVEL = 0.4
    }
}

package com.personal.tunog.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** The ten bands of the graphic EQ, in Hz. */
val EQ_BANDS = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
const val EQ_MAX_DB = 12f

data class EqProfile(
    val id: String,
    val name: String,
    /** dB per band, one for each of [EQ_BANDS]. */
    val gains: List<Float>,
    /** Overall level in dB; negative keeps boosted bands from clipping. */
    val preamp: Float,
    val builtIn: Boolean = false,
) {
    val isFlat: Boolean get() = gains.all { abs(it) < 0.05f } && abs(preamp) < 0.05f

    fun toJson() = JSONObject().put("id", id).put("name", name).put("preamp", preamp.toDouble())
        .put("gains", JSONArray().apply { gains.forEach { put(it.toDouble()) } })

    companion object {
        fun fromJson(o: JSONObject) = EqProfile(
            id = o.getString("id"), name = o.getString("name"),
            gains = o.getJSONArray("gains").let { a -> List(EQ_BANDS.size) { i -> if (i < a.length()) a.getDouble(i).toFloat() else 0f } },
            preamp = o.optDouble("preamp", 0.0).toFloat(),
        )

        /** Headroom that keeps the loudest boost from clipping. */
        fun autoPreamp(gains: List<Float>) = -(gains.maxOrNull() ?: 0f).coerceAtLeast(0f)

        private fun preset(id: String, name: String, vararg g: Int) =
            g.map { it.toFloat() }.let { EqProfile("preset:$id", name, it, autoPreamp(it), builtIn = true) }

        val presets = listOf(
            preset("flat", "Flat", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            preset("bass", "Bass boost", 6, 5, 4, 2, 0, 0, 0, 0, 0, 0),
            preset("warm", "Warm", 3, 3, 2, 1, 0, 0, -1, -1, -2, -2),
            preset("v", "V-shape", 5, 4, 2, 0, -2, -2, 0, 2, 4, 5),
            preset("vocal", "Vocal", -2, -2, -1, 0, 2, 3, 3, 2, 0, -1),
            preset("treble", "Treble boost", 0, 0, 0, 0, 0, 0, 1, 3, 4, 5),
            preset("rock", "Rock", 4, 3, 2, 0, -1, 0, 2, 3, 3, 3),
            preset("loud", "Late night", 6, 4, 2, 0, -1, -1, 0, 1, 3, 4),
        )
    }
}

/**
 * Equalizer settings: on/off, the profile being listened to (with any unsaved changes), and
 * the user's saved profiles. The audio thread reads [active] directly.
 */
class EqStore(context: Context) {
    private val file = File(context.filesDir, "eq.json")

    data class State(
        val enabled: Boolean = false,
        /** Which profile the current settings came from. */
        val selectedId: String = EqProfile.presets.first().id,
        /** The settings being heard (may differ from the saved profile: see [dirty]). */
        val working: EqProfile = EqProfile.presets.first(),
        val custom: List<EqProfile> = emptyList(),
        val dirty: Boolean = false,
        /** Even out loud and quiet songs (ReplayGain tags, or measured loudness). */
        val levelling: Boolean = false,
        /** Headphone crossfeed: blends a little of each side into the other, like speakers. */
        val crossfeed: Boolean = false,
    ) {
        val all: List<EqProfile> get() = EqProfile.presets + custom
        val selected: EqProfile? get() = all.firstOrNull { it.id == selectedId }
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** What the audio thread applies, or null to pass audio through untouched (bit-perfect). */
    @Volatile var active: EqProfile? = null
        private set

    /** Read by the audio thread. */
    @Volatile var levellingOn = false
        private set

    /** Read by the audio thread. */
    @Volatile var crossfeedOn = false
        private set

    val loudness = LoudnessStore(context)

    init { load() }

    fun setEnabled(on: Boolean) = change { it.copy(enabled = on) }

    fun setLevelling(on: Boolean) = change { it.copy(levelling = on) }

    fun setCrossfeed(on: Boolean) = change { it.copy(crossfeed = on) }

    fun select(p: EqProfile) = change { it.copy(selectedId = p.id, working = p, dirty = false) }

    fun setBand(i: Int, db: Float) = change { s ->
        val g = s.working.gains.toMutableList().also { it[i] = db.coerceIn(-EQ_MAX_DB, EQ_MAX_DB) }
        s.copy(working = s.working.copy(gains = g), dirty = true)
    }

    fun setPreamp(db: Float) = change { it.copy(working = it.working.copy(preamp = db.coerceIn(-EQ_MAX_DB, 6f)), dirty = true) }

    fun autoPreamp() = setPreamp(EqProfile.autoPreamp(_state.value.working.gains))

    /** Back to the saved version of the selected profile. */
    fun revert() = change { s -> s.selected?.let { s.copy(working = it, dirty = false) } ?: s }

    /** Saves changes into the selected custom profile. */
    fun save() = change { s ->
        val sel = s.selected ?: return@change s
        if (sel.builtIn) return@change s
        val updated = s.working.copy(id = sel.id, name = sel.name, builtIn = false)
        s.copy(custom = s.custom.map { if (it.id == sel.id) updated else it }, working = updated, dirty = false)
    }

    /** Saves the current settings as a new profile. */
    fun saveAs(name: String) = change { s ->
        val p = s.working.copy(id = UUID.randomUUID().toString(), name = name.trim().ifBlank { "My profile" }, builtIn = false)
        s.copy(custom = s.custom + p, selectedId = p.id, working = p, dirty = false)
    }

    fun rename(id: String, name: String) = change { s ->
        val n = name.trim().ifBlank { return@change s }
        s.copy(
            custom = s.custom.map { if (it.id == id) it.copy(name = n) else it },
            working = if (s.selectedId == id) s.working.copy(name = n) else s.working,
        )
    }

    fun delete(id: String) = change { s ->
        val left = s.custom.filterNot { it.id == id }
        if (s.selectedId == id) s.copy(custom = left, selectedId = EqProfile.presets.first().id, working = EqProfile.presets.first(), dirty = false)
        else s.copy(custom = left)
    }

    private fun change(f: (State) -> State) {
        _state.update(f)
        publish()
        save(_state.value)
    }

    private fun publish() {
        val s = _state.value
        active = if (s.enabled && !s.working.isFlat) s.working else null
        levellingOn = s.levelling
        crossfeedOn = s.crossfeed
    }

    private fun load() {
        runCatching {
            if (!file.exists()) return@runCatching
            val o = JSONObject(file.readText())
            val custom = o.optJSONArray("custom")?.let { a -> List(a.length()) { EqProfile.fromJson(a.getJSONObject(it)) } } ?: emptyList()
            val working = o.optJSONObject("working")?.let(EqProfile::fromJson)
            val selectedId = o.optString("selected", EqProfile.presets.first().id)
            val sel = (EqProfile.presets + custom).firstOrNull { it.id == selectedId }
            _state.value = State(
                enabled = o.optBoolean("enabled"),
                selectedId = sel?.id ?: EqProfile.presets.first().id,
                working = working?.copy(builtIn = false) ?: sel ?: EqProfile.presets.first(),
                custom = custom,
                dirty = o.optBoolean("dirty"),
                levelling = o.optBoolean("levelling"),
                crossfeed = o.optBoolean("crossfeed"),
            )
        }
        publish()
    }

    private fun save(s: State) {
        runCatching {
            val o = JSONObject()
                .put("enabled", s.enabled).put("selected", s.selectedId).put("dirty", s.dirty).put("levelling", s.levelling).put("crossfeed", s.crossfeed)
                .put("working", s.working.toJson())
                .put("custom", JSONArray().apply { s.custom.forEach { put(it.toJson()) } })
            val tmp = File(file.path + ".tmp")
            tmp.writeText(o.toString())
            tmp.renameTo(file)
        }
    }
}

// ---------------------------------------------------------------------------- DSP

/** Peaking filter for one band (RBJ "Audio EQ Cookbook"), applied in transposed direct form II. */
internal class Peak(f: Float, gainDb: Float, fs: Int, q: Double = 1.41) {
    val b0: Double; val b1: Double; val b2: Double; val a1: Double; val a2: Double
    init {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2 * PI * f / fs
        val alpha = sin(w0) / (2 * q)
        val a0 = 1 + alpha / a
        b0 = (1 + alpha * a) / a0
        b1 = (-2 * cos(w0)) / a0
        b2 = (1 - alpha * a) / a0
        a1 = (-2 * cos(w0)) / a0
        a2 = (1 - alpha / a) / a0
    }
}

/** Gain in dB of [p] at [freq] (for drawing the curve), summing the bands. */
fun eqResponseDb(p: EqProfile, freq: Double, fs: Int = 48_000): Double {
    var db = p.preamp.toDouble()
    val w = 2 * PI * freq / fs
    val cw = cos(w); val c2w = cos(2 * w)
    for (i in EQ_BANDS.indices) {
        val g = p.gains[i]
        if (abs(g) < 0.05f) continue
        val f = Peak(EQ_BANDS[i], g, fs)
        // |H(e^jw)|^2 for a biquad with a0 = 1
        val num = f.b0 * f.b0 + f.b1 * f.b1 + f.b2 * f.b2 + 2 * (f.b0 * f.b1 + f.b1 * f.b2) * cw + 2 * f.b0 * f.b2 * c2w
        val den = 1 + f.a1 * f.a1 + f.a2 * f.a2 + 2 * (f.a1 + f.a1 * f.a2) * cw + 2 * f.a2 * c2w
        db += 10 * kotlin.math.log10(num / den)
    }
    return db
}


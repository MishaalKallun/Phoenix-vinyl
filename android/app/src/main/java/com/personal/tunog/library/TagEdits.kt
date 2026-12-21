package com.personal.tunog.library

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

/** Your corrections to a song's tags. Null fields keep the file's own value. */
data class TagEdit(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val year: Int? = null,
    val trackNo: Int? = null,
    /** Songs sharing a group are one album, even across folders (for albums split in two). */
    val group: String? = null,
    /** Hidden from the library (a duplicate, a broken file…). */
    val hidden: Boolean = false,
) {
    val isEmpty get() = this == TagEdit()

    fun applyTo(t: Track) = t.copy(
        title = title ?: t.title,
        artist = artist ?: t.artist,
        album = album ?: t.album,
        albumArtist = albumArtist ?: t.albumArtist,
        year = year ?: t.year,
        trackNo = trackNo ?: t.trackNo,
        group = group ?: t.group,
    )

    fun toJson(): JSONObject = JSONObject().putOpt("t", title).putOpt("a", artist).putOpt("al", album)
        .putOpt("aa", albumArtist).putOpt("y", year).putOpt("n", trackNo).putOpt("g", group).put("h", hidden)

    companion object {
        fun fromJson(o: JSONObject) = TagEdit(
            o.optString("t").ifEmpty { null }, o.optString("a").ifEmpty { null }, o.optString("al").ifEmpty { null },
            o.optString("aa").ifEmpty { null }, o.optInt("y", -1).takeIf { it >= 0 }, o.optInt("n", -1).takeIf { it >= 0 },
            o.optString("g").ifEmpty { null }, o.optBoolean("h"),
        )
    }
}

/**
 * Tag corrections kept on the player (Drive access is read-only, so the files themselves
 * are never changed). They survive rescans and apply everywhere in the app.
 */
class TagEdits(context: Context) {
    private val file = File(context.filesDir, "tag_edits.json")
    private val _edits = MutableStateFlow<Map<String, TagEdit>>(emptyMap())
    val edits: StateFlow<Map<String, TagEdit>> = _edits.asStateFlow()

    init {
        runCatching {
            if (file.exists()) {
                val o = JSONObject(file.readText())
                _edits.value = o.keys().asSequence().associateWith { TagEdit.fromJson(o.getJSONObject(it)) }
            }
        }
    }

    /** Sets (or with an empty edit, clears) the corrections for these songs. */
    fun set(changes: Map<String, TagEdit>) {
        val m = _edits.value.toMutableMap()
        changes.forEach { (id, e) -> if (e.isEmpty) m.remove(id) else m[id] = e }
        _edits.value = m
        save(m)
    }

    fun get(id: String): TagEdit = _edits.value[id] ?: TagEdit()

    @Synchronized
    private fun save(m: Map<String, TagEdit>) = runCatching {
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, v.toJson()) }
        val tmp = File(file.path + ".tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(file)
    }
}

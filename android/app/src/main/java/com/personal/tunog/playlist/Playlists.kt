package com.personal.tunog.playlist

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import com.personal.tunog.library.Track
import com.personal.tunog.youtube.YtItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * One song in a playlist (or in the offline list): enough to show it and play it,
 * whether it lives on Google Drive or on YouTube.
 */
data class Entry(
    val kind: String, // "drive" | "yt"
    val id: String,
    val title: String,
    val artist: String,
    val art: String?,
    val durationMs: Long,
) {
    val mediaId: String get() = "$kind:$id"

    /** Drive songs use the library's current tags and art when the song is still there. */
    fun toMediaItem(library: Map<String, Track>): MediaItem = when (kind) {
        "drive" -> library[id]?.toMediaItem() ?: Track(
            id = id, fileName = "", size = 0, modified = "", folder = "", title = title, artist = artist,
            album = "", albumArtist = null, trackNo = 0, discNo = 0, year = 0, durationMs = durationMs,
            sampleRate = 0, bits = 0, artPath = art?.let { Uri.parse(it).path }, enriched = false,
        ).toMediaItem()
        else -> YtItem(id, title, artist, durationMs / 1000, art).toMediaItem()
    }

    fun toJson(): JSONObject = JSONObject().put("k", kind).put("id", id).put("t", title).put("a", artist)
        .putOpt("art", art).put("d", durationMs)

    companion object {
        fun fromJson(o: JSONObject) = Entry(
            o.getString("k"), o.getString("id"), o.optString("t"), o.optString("a"),
            o.optString("art").ifEmpty { null }, o.optLong("d"),
        )
    }
}

/** Songs and YouTube results become entries; radio stations can't be saved. */
fun MediaItem.toEntry(): Entry? {
    val kind = mediaId.substringBefore(':')
    if (kind != "drive" && kind != "yt") return null
    val md = mediaMetadata
    return Entry(
        kind = kind,
        id = mediaId.substringAfter(':'),
        title = md.title?.toString() ?: "",
        artist = md.artist?.toString() ?: "",
        art = md.artworkUri?.toString(),
        durationMs = md.durationMs ?: 0L,
    )
}

fun Track.toEntry(): Entry = toMediaItem().toEntry()!!

data class Playlist(
    val id: String,
    val name: String,
    val entries: List<Entry>,
    /** Set for playlists imported from the YouTube account, so they can be refreshed. */
    val youtubeId: String? = null,
) {
    val art: String? get() = entries.firstNotNullOfOrNull { it.art }
}

class PlaylistRepository(context: Context, private val scope: CoroutineScope) {
    private val file = File(context.filesDir, "playlists.json")
    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) { load() }
    }

    fun create(name: String, entries: List<Entry> = emptyList(), youtubeId: String? = null): String {
        val id = UUID.randomUUID().toString()
        change { it + Playlist(id, name.trim().ifEmpty { "New playlist" }, entries, youtubeId) }
        return id
    }

    fun rename(id: String, name: String) = edit(id) { it.copy(name = name.trim().ifEmpty { it.name }) }
    fun delete(id: String) = change { list -> list.filterNot { it.id == id } }
    fun add(id: String, entries: List<Entry>) = edit(id) { it.copy(entries = it.entries + entries) }
    fun replace(id: String, entries: List<Entry>) = edit(id) { it.copy(entries = entries) }
    fun removeAt(id: String, index: Int) = edit(id) { p ->
        p.copy(entries = p.entries.toMutableList().apply { if (index in indices) removeAt(index) })
    }
    fun move(id: String, from: Int, to: Int) = edit(id) { p ->
        val l = p.entries.toMutableList()
        if (from in l.indices && to in l.indices) l.add(to, l.removeAt(from))
        p.copy(entries = l)
    }

    fun byYoutubeId(ytId: String): Playlist? = _playlists.value.find { it.youtubeId == ytId }

    // ---- favorites: the "Liked songs" playlist, newest first, always at the top

    val liked: Playlist? get() = _playlists.value.find { it.id == LIKED }

    fun isLiked(mediaId: String): Boolean = liked?.entries?.any { it.mediaId == mediaId } == true

    /** Likes or unlikes a song; returns true when it is now liked. */
    fun toggleLike(e: Entry): Boolean {
        val now = !isLiked(e.mediaId)
        change { list ->
            val cur = list.find { it.id == LIKED } ?: Playlist(LIKED, "Liked songs", emptyList())
            val entries = if (now) listOf(e) + cur.entries.filterNot { it.mediaId == e.mediaId }
            else cur.entries.filterNot { it.mediaId == e.mediaId }
            listOf(cur.copy(entries = entries)) + list.filterNot { it.id == LIKED }
        }
        return now
    }

    companion object { const val LIKED = "liked" }

    private fun edit(id: String, f: (Playlist) -> Playlist) = change { list -> list.map { if (it.id == id) f(it) else it } }

    private fun change(f: (List<Playlist>) -> List<Playlist>) {
        _playlists.update(f)
        val snapshot = _playlists.value
        scope.launch(Dispatchers.IO) { save(snapshot) }
    }

    private fun load() {
        if (!file.exists()) return
        try {
            val arr = JSONArray(file.readText())
            _playlists.value = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val e = o.getJSONArray("entries")
                Playlist(
                    o.getString("id"), o.getString("name"),
                    List(e.length()) { Entry.fromJson(e.getJSONObject(it)) },
                    o.optString("yt").ifEmpty { null },
                )
            }
        } catch (e: Exception) {
            Log.w("Playlists", "load failed", e)
        }
    }

    @Synchronized
    private fun save(list: List<Playlist>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().put("id", p.id).put("name", p.name).putOpt("yt", p.youtubeId)
                    .put("entries", JSONArray().apply { p.entries.forEach { put(it.toJson()) } })
            )
        }
        val tmp = File(file.path + ".tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
    }
}

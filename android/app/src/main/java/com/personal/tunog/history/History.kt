package com.personal.tunog.history

import android.content.Context
import android.util.Log
import com.personal.tunog.playlist.Entry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One listen: a song played for at least 30 seconds (or half of it, if shorter). */
data class Play(val entry: Entry, val at: Long, val listenedMs: Long)

/** Totals for one song. */
data class SongStats(val entry: Entry, val plays: Int, val listenedMs: Long, val lastPlayed: Long)

/**
 * Listening history, kept on the player: every listen with its time, and per-song totals.
 * Feeds "Recently played", stats, and the mixes.
 */
class HistoryStore(context: Context, private val scope: CoroutineScope) {
    private val file = File(context.filesDir, "history.json")

    private val _plays = MutableStateFlow<List<Play>>(emptyList())
    /** Newest first. */
    val plays: StateFlow<List<Play>> = _plays.asStateFlow()

    init { scope.launch(Dispatchers.IO) { load() } }

    fun record(entry: Entry, listenedMs: Long) {
        _plays.value = (listOf(Play(entry, System.currentTimeMillis(), listenedMs)) + _plays.value).take(MAX)
        val snapshot = _plays.value
        scope.launch(Dispatchers.IO) { save(snapshot) }
    }

    fun clear() {
        _plays.value = emptyList()
        scope.launch(Dispatchers.IO) { file.delete() }
    }

    /** Per-song totals since [since] (ms epoch), most played first. */
    fun songStats(since: Long = 0): List<SongStats> =
        _plays.value.filter { it.at >= since }.groupBy { it.entry.mediaId }.map { (_, ps) ->
            SongStats(ps.first().entry, ps.size, ps.sumOf { it.listenedMs }, ps.maxOf { it.at })
        }.sortedWith(compareByDescending<SongStats> { it.plays }.thenByDescending { it.lastPlayed })

    /** When each song was last played (media id → time). */
    fun lastPlayed(): Map<String, Long> {
        val m = HashMap<String, Long>()
        for (p in _plays.value) m.putIfAbsent(p.entry.mediaId, p.at) // newest first
        return m
    }

    fun playCounts(): Map<String, Int> = _plays.value.groupingBy { it.entry.mediaId }.eachCount()

    private fun load() {
        runCatching {
            if (!file.exists()) return
            val a = JSONArray(file.readText())
            _plays.value = List(a.length()) { i ->
                val o = a.getJSONObject(i)
                Play(Entry.fromJson(o.getJSONObject("e")), o.getLong("at"), o.optLong("ms"))
            }
        }.onFailure { Log.w("History", "load failed", it) }
    }

    @Synchronized
    private fun save(list: List<Play>) {
        runCatching {
            val a = JSONArray()
            list.forEach { a.put(JSONObject().put("e", it.entry.toJson()).put("at", it.at).put("ms", it.listenedMs)) }
            val tmp = File(file.path + ".tmp")
            tmp.writeText(a.toString())
            tmp.renameTo(file)
        }
    }

    companion object { const val MAX = 20_000 }
}

/**
 * Counts how long the current song is actually heard, and logs a listen when it ends:
 * at least 30 seconds, or half of a shorter song. Radio isn't logged. Main thread.
 */
class ListenTracker(
    private val history: HistoryStore,
    private val onListen: (Entry, Long) -> Unit = { _, _ -> },
    private val onNow: (Entry) -> Unit = {},
) {
    private var entry: Entry? = null
    private var durationMs = 0L
    private var heard = 0L
    private var since = 0L

    fun onPlaying(playing: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (playing) { if (since == 0L) since = now }
        else if (since != 0L) { heard += now - since; since = 0L }
    }

    /** The song changed (or playback stopped for good): log the one that was playing. */
    fun switchTo(next: Entry?, nextDurationMs: Long, playing: Boolean) {
        onPlaying(false)
        val e = entry
        if (e != null && (heard >= 30_000 || (durationMs in 1..59_999 && heard >= durationMs / 2))) {
            history.record(e, heard)
            onListen(e, System.currentTimeMillis() - heard)
        }
        entry = next
        durationMs = nextDurationMs
        heard = 0L
        if (playing) onPlaying(true)
        if (next != null && playing && next != e) onNow(next)
    }
}

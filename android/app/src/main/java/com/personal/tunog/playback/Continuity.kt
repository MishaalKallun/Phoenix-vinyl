package com.personal.tunog.playback

import android.util.Log
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import com.personal.tunog.TunogApp
import com.personal.tunog.playlist.Entry
import com.personal.tunog.playlist.toEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What was playing, so the app can pick up where it left off after a restart. */
data class ResumeState(
    val entries: List<Entry>,
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeat: Int,
)

/**
 * Two files: the queue itself (can be thousands of songs, so it's written only when the queue
 * changes, a moment later, off the main thread), and a tiny one with where we are in it
 * (written on every pause, seek, song change and every 15 s while playing).
 */
object Resume {
    private fun file(app: TunogApp) = File(app.filesDir, "resume.json")
    private fun placeFile(app: TunogApp) = File(app.filesDir, "resume_place.json")

    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var pendingQueue: Runnable? = null
    /** True when the saved queue is the whole player queue (no radio mixed in), so indexes match. */
    @Volatile private var songsOnly = true

    /** The queue changed: save it shortly (several changes in a row are written once). Main thread. */
    fun saveQueue(app: TunogApp, player: Player) {
        pendingQueue?.let { main.removeCallbacks(it) }
        val r = Runnable {
            pendingQueue = null
            val n = player.mediaItemCount
            if (n == 0) return@Runnable
            val entries = (0 until n).mapNotNull { player.getMediaItemAt(it).toEntry() }
            if (entries.isEmpty()) return@Runnable // radio
            songsOnly = entries.size == n
            io.execute {
                write(file(app), JSONObject().put("entries", JSONArray().apply { entries.forEach { put(it.toJson()) } }))
            }
            savePlace(app, player)
        }
        pendingQueue = r
        main.postDelayed(r, 1000)
    }

    /** Where we are in the queue: cheap, so it's saved often. Main thread. */
    fun savePlace(app: TunogApp, player: Player) {
        val n = player.mediaItemCount
        if (n == 0) return
        val cur = player.currentMediaItemIndex
        // index among the saved (song-only) entries; the slow count only when radio is mixed in
        val idx = if (songsOnly) cur else (0..cur).count { player.getMediaItemAt(it).toEntry() != null } - 1
        val o = JSONObject()
            .put("index", idx.coerceAtLeast(0))
            .put("pos", player.currentPosition.coerceAtLeast(0))
            .put("shuffle", player.shuffleModeEnabled)
            .put("repeat", player.repeatMode)
        io.execute { write(placeFile(app), o) }
    }

    /** The player is going away: write everything now and wait for it (briefly). Main thread. */
    fun flush(app: TunogApp, player: Player) {
        pendingQueue?.let { main.removeCallbacks(it); it.run() } ?: savePlace(app, player)
        runCatching { io.submit {}.get(2, java.util.concurrent.TimeUnit.SECONDS) }
    }

    private fun write(f: File, o: JSONObject) {
        runCatching {
            val tmp = File(f.path + ".tmp")
            tmp.writeText(o.toString())
            tmp.renameTo(f)
        }
    }

    fun load(app: TunogApp): ResumeState? = runCatching {
        val f = file(app)
        if (!f.exists()) return null
        val o = JSONObject(f.readText())
        val a = o.getJSONArray("entries")
        val entries = List(a.length()) { Entry.fromJson(a.getJSONObject(it)) }
        if (entries.isEmpty()) return null
        // the place file is newer; older saves kept the place inside the queue file
        val p = runCatching { placeFile(app).takeIf { it.exists() }?.let { JSONObject(it.readText()) } }.getOrNull() ?: o
        ResumeState(entries, p.optInt("index").coerceIn(0, entries.lastIndex), p.optLong("pos"), p.optBoolean("shuffle"), p.optInt("repeat"))
    }.getOrNull()
}

/**
 * Downloads the next song in the queue into the play cache while this one plays, so the
 * change of song is seamless even on a slow connection. Waits until the current song is
 * fully cached first, so the two don't compete for bandwidth.
 */
class Prefetcher(private val app: TunogApp, private val scope: CoroutineScope) {
    private var job: Job? = null
    private var writer: CacheWriter? = null
    private var target: String? = null

    /** Call on the main thread whenever the current song or the queue changes. */
    fun update(player: Player) {
        val nextIndex = player.nextMediaItemIndex
        if (nextIndex == -1 || player.currentMediaItem == null) return cancel()
        val next = player.getMediaItemAt(nextIndex)
        val currentKey = player.currentMediaItem?.cacheKey
        val key = next.cacheKey ?: return cancel() // radio
        if (key == target) return
        cancel()
        target = key
        val uri = next.localConfiguration?.uri ?: next.requestMetadata.mediaUri ?: return
        job = scope.launch(Dispatchers.IO) {
            // let the current song finish downloading first (or give up waiting after a while)
            var waited = 0
            while (isActive && currentKey != null && waited < 90 &&
                !(app.mediaCache.hasAll(currentKey) || app.offline.cache.hasAll(currentKey))
            ) { delay(2000); waited += 2 }
            if (!isActive) return@launch
            if (app.mediaCache.hasAll(key) || app.offline.cache.hasAll(key)) return@launch
            runCatching { fetch(uri, key) }
                .onSuccess { Log.d(TAG, "pre-downloaded $key") }
                .onFailure { if (isActive) Log.w(TAG, "pre-download of $key failed: $it") }
        }
    }

    private fun fetch(uri: android.net.Uri, key: String) {
        val spec = MediaSources.resolveForPrefetch(app, DataSpec.Builder().setUri(uri).build()) ?: return
        val source = CacheDataSource.Factory()
            .setCache(app.mediaCache)
            .setUpstreamDataSourceFactory(FreshLink.Factory(app, DefaultHttpDataSource.Factory().setUserAgent("Tunog/0.1").setAllowCrossProtocolRedirects(true)))
            .setCacheKeyFactory { it.key ?: it.uri.toString() }
            .createDataSource()
        val w = CacheWriter(source, spec.buildUpon().setKey(key).build(), null, null)
        writer = w
        w.cache()
    }

    fun cancel() {
        job?.cancel(); job = null
        writer?.cancel(); writer = null
        target = null
    }

    companion object { private const val TAG = "Prefetch" }
}

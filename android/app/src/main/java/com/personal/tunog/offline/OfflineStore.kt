package com.personal.tunog.offline

import android.app.Notification
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.media3.exoplayer.scheduler.Scheduler
import com.personal.tunog.TunogApp
import com.personal.tunog.playback.MediaSources
import com.personal.tunog.playback.cacheKey
import com.personal.tunog.playlist.Entry
import com.personal.tunog.playlist.toEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * Pinned songs: downloaded in full to their own store on the player, never evicted,
 * playable with no connection. Downloads run in [PinService] (a foreground service).
 */
class OfflineStore(private val app: TunogApp, private val scope: CoroutineScope) {

    data class Pin(val entry: Entry?, val state: Int, val percent: Float, val bytes: Long) {
        val done: Boolean get() = state == Download.STATE_COMPLETED
        val failed: Boolean get() = state == Download.STATE_FAILED
    }

    val cache: SimpleCache by lazy {
        SimpleCache(File(app.filesDir, "pinned"), NoOpCacheEvictor(), app.databaseProvider)
    }

    /** Keyed by media id ("drive:<id>" / "yt:<id>"). */
    private val _pins = MutableStateFlow<Map<String, Pin>>(emptyMap())
    val pins: StateFlow<Map<String, Pin>> = _pins.asStateFlow()

    private var ticker: Job? = null

    /** Must first be touched on the main thread (DownloadManager needs a Looper). */
    val manager: DownloadManager by lazy {
        DownloadManager(
            app, app.databaseProvider, cache, MediaSources.download(app), Executors.newFixedThreadPool(2)
        ).apply {
            maxParallelDownloads = 2
            requirements = Requirements(Requirements.NETWORK)
            addListener(object : DownloadManager.Listener {
                override fun onInitialized(downloadManager: DownloadManager) = reload()
                override fun onDownloadChanged(dm: DownloadManager, download: Download, finalException: Exception?) {
                    if (finalException != null) Log.w(TAG, "download ${download.request.id} failed", finalException)
                    put(download)
                    startTicker()
                }
                override fun onDownloadRemoved(dm: DownloadManager, download: Download) {
                    _pins.value = _pins.value - download.request.id
                }
            })
        }
    }

    fun start() {
        if (manager.isInitialized) reload()
    }

    fun pin(items: List<MediaItem>) {
        items.forEach { item ->
            val key = item.cacheKey ?: return@forEach
            if (_pins.value[item.mediaId]?.failed == false) return@forEach
            val uri = item.requestMetadata.mediaUri ?: item.localConfiguration?.uri ?: return@forEach
            val entry = item.toEntry() ?: return@forEach
            val request = DownloadRequest.Builder(item.mediaId, uri)
                .setCustomCacheKey(key)
                .setData(entry.toJson().toString().toByteArray())
                .build()
            DownloadService.sendAddDownload(app, PinService::class.java, request, false)
        }
    }

    fun unpin(mediaIds: List<String>) = mediaIds.forEach {
        DownloadService.sendRemoveDownload(app, PinService::class.java, it, false)
    }

    fun unpinAll() = DownloadService.sendRemoveAllDownloads(app, PinService::class.java, false)

    fun retryFailed() {
        val failed = _pins.value.filterValues { it.failed }
        if (failed.isEmpty()) return
        // Re-adding a failed download restarts it.
        manager.downloadIndex.getDownloads(Download.STATE_FAILED).use { c ->
            while (c.moveToNext()) DownloadService.sendAddDownload(app, PinService::class.java, c.download.request, false)
        }
    }

    private fun reload() {
        val map = HashMap<String, Pin>()
        try {
            manager.downloadIndex.getDownloads().use { c ->
                while (c.moveToNext()) c.download.let { map[it.request.id] = it.toPin() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "could not read downloads", e)
        }
        _pins.value = map
        startTicker()
        if (map.values.any { !it.done && !it.failed }) {
            runCatching { DownloadService.start(app, PinService::class.java) }
        }
    }

    private fun put(d: Download) {
        _pins.value = _pins.value + (d.request.id to d.toPin())
    }

    /** Progress isn't pushed by DownloadManager, so poll while something is downloading. */
    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val active = manager.currentDownloads
                if (active.isEmpty()) break
                active.forEach(::put)
                delay(1000)
            }
        }
    }

    private fun Download.toPin() = Pin(
        entry = runCatching { Entry.fromJson(JSONObject(String(request.data))) }.getOrNull(),
        state = state,
        percent = percentDownloaded.takeIf { it >= 0 } ?: 0f,
        bytes = bytesDownloaded,
    )

    companion object {
        private const val TAG = "Offline"
        const val CHANNEL = "offline"
    }
}

class PinService : DownloadService(
    7, DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL, null, 0, 0
) {
    override fun getDownloadManager(): DownloadManager = (application as TunogApp).offline.manager

    override fun getScheduler(): Scheduler? = null

    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification =
        DownloadNotificationHelper(this, OfflineStore.CHANNEL).buildProgressNotification(
            this, android.R.drawable.stat_sys_download, null,
            "Saving ${downloads.size} song${if (downloads.size == 1) "" else "s"} for offline",
            downloads, notMetRequirements,
        )
}

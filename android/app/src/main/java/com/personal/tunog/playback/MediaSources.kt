package com.personal.tunog.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import com.personal.tunog.TunogApp
import com.personal.tunog.drive.DriveClient

/** Cache key of a song: the Drive file id, or "yt:<videoId>". Null for radio. */
fun cacheKeyOf(mediaId: String): String? = when {
    mediaId.startsWith("drive:local:") -> null // a file on the device: nothing to download or cache
    mediaId.startsWith("drive:") -> mediaId.removePrefix("drive:")
    mediaId.startsWith("yt:") -> mediaId
    else -> null
}

val MediaItem.cacheKey: String? get() = cacheKeyOf(mediaId)

/** True when the whole file is in this cache. */
fun Cache.hasAll(key: String): Boolean {
    val len = ContentMetadata.getContentLength(getContentMetadata(key))
    return len > 0 && isCached(key, 0, len)
}

/**
 * Where bytes come from, in order: pinned (offline) copy -> recently played cache -> network.
 * gdrive:<id> and yt:<id> URIs are turned into real URLs only when the network is needed.
 */
object MediaSources {

    private fun http(): DataSource.Factory = DefaultHttpDataSource.Factory()
        .setUserAgent("Tunog/0.1")
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(30_000)

    fun playback(app: TunogApp): DataSource.Factory {
        val recent = CacheDataSource.Factory()
            .setCache(app.mediaCache)
            .setUpstreamDataSourceFactory(http())
            .setCacheKeyFactory { spec -> spec.key ?: spec.uri.toString() }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val pinned = CacheDataSource.Factory()
            .setCache(app.offline.cache)
            .setUpstreamDataSourceFactory(recent)
            .setCacheWriteDataSinkFactory(null) // only the download service writes pins
            .setCacheKeyFactory { spec -> spec.key ?: spec.uri.toString() }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        // content:// (a music folder on the device) is read straight from the file; everything else
        // goes through the caches and the network as before
        return androidx.media3.datasource.DefaultDataSource.Factory(app, ResolvingDataSource.Factory(pinned) { spec -> resolve(app, spec, offlineFirst = true) })
    }

    /** Upstream for pin downloads: copies from the recent cache when the song is already there. */
    fun download(app: TunogApp): DataSource.Factory {
        val recent = CacheDataSource.Factory()
            .setCache(app.mediaCache)
            .setUpstreamDataSourceFactory(http())
            .setCacheWriteDataSinkFactory(null)
            .setCacheKeyFactory { spec -> spec.key ?: spec.uri.toString() }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return androidx.media3.datasource.DefaultDataSource.Factory(app, ResolvingDataSource.Factory(recent) { spec -> resolve(app, spec, offlineFirst = true) })
    }

    /** YouTube video pictures: straight from the network, never stored in the music cache. */
    fun video(app: TunogApp): DataSource.Factory = ResolvingDataSource.Factory(http()) { spec ->
        val id = spec.uri.schemeSpecificPart
        val url = runCatching { app.youtube.resolveVideo(id).url }.getOrDefault("https://offline.invalid/")
        spec.buildUpon().setUri(Uri.parse(url)).build()
    }

    /** The real network request for a song (Drive or YouTube), for pre-downloading. */
    fun resolveForPrefetch(app: TunogApp, spec: DataSpec): DataSpec? {
        val scheme = spec.uri.scheme
        if (scheme != "gdrive" && scheme != "yt") return null
        return resolve(app, spec, offlineFirst = false)
    }

    private fun resolve(app: TunogApp, spec: DataSpec, offlineFirst: Boolean): DataSpec {
        val scheme = spec.uri.scheme
        if (scheme != "gdrive" && scheme != "yt") {
            // Live radio: don't fill the music cache with endless streams.
            return spec.buildUpon().setFlags(spec.flags or DataSpec.FLAG_DONT_CACHE_IF_LENGTH_UNKNOWN).build()
        }
        val id = spec.uri.schemeSpecificPart
        val key = if (scheme == "yt") "yt:$id" else id
        // Already stored in full: play it without touching the network (works offline).
        if (offlineFirst && (app.offline.cache.hasAll(key) || app.mediaCache.hasAll(key))) {
            val url = if (scheme == "gdrive") DriveClient.mediaUrl(id) else "https://offline.invalid/"
            return spec.buildUpon().setUri(Uri.parse(url)).setKey(key).build()
        }
        return when (scheme) {
            "gdrive" -> {
                val headers = HashMap(spec.httpRequestHeaders)
                app.driveAuth.tokenBlocking()?.let { headers["Authorization"] = "Bearer $it" }
                spec.buildUpon()
                    .setUri(Uri.parse(DriveClient.mediaUrl(id)))
                    .setKey(key)
                    .setHttpRequestHeaders(headers)
                    .build()
            }
            else -> {
                val url = runCatching { app.youtube.resolveAudio(id).url }.getOrDefault("https://offline.invalid/")
                spec.buildUpon().setUri(Uri.parse(url)).setKey(key).build()
            }
        }
    }
}

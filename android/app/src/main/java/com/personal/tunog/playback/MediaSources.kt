package com.personal.tunog.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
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

/** The song's file on YouTube isn't the one the player began reading. */
class StreamChangedException : java.io.IOException("The song changed on YouTube")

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
            .setUpstreamDataSourceFactory(FreshLink.Factory(app, http()))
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
            .setUpstreamDataSourceFactory(FreshLink.Factory(app, http()))
            .setCacheWriteDataSinkFactory(null)
            .setCacheKeyFactory { spec -> spec.key ?: spec.uri.toString() }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return androidx.media3.datasource.DefaultDataSource.Factory(app, ResolvingDataSource.Factory(recent) { spec -> resolve(app, spec, offlineFirst = true) })
    }

    /** YouTube video pictures: straight from the network, never stored in the music cache. */
    fun video(app: TunogApp): DataSource.Factory = ResolvingDataSource.Factory(FreshLink.Factory(app, http())) { spec ->
        val id = spec.uri.schemeSpecificPart
        val url = runCatching { app.youtube.resolveVideo(id).url }.getOrDefault("https://offline.invalid/")
        spec.buildUpon().setUri(Uri.parse(url)).setKey(FreshLink.VIDEO + id).build()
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
            if (scheme == "yt" && !app.offline.cache.hasAll(key)) sameVersion(app, spec, key, app.mediaCache.version(key) ?: "unknown", app.offline.cache)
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
                val caches = listOf<Cache>(app.offline.cache, app.mediaCache)
                val saved = caches.firstNotNullOfOrNull { c -> c.version(key)?.takeIf { c.hasSome(key) } } ?: served[key]
                val audio = runCatching { app.youtube.resolveAudio(id, saved) }.getOrNull()
                    ?: return spec.buildUpon().setUri(Uri.parse("https://offline.invalid/")).setKey(key).build()
                sameVersion(app, spec, key, audio.version, *caches.toTypedArray())
                spec.buildUpon().setUri(Uri.parse(audio.url)).setKey(key).build()
            }
        }
    }

    /** Which version of each YouTube song was last handed to the player. */
    private val served = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * YouTube re-encodes its files now and then. A part saved from one version followed by the
     * rest of another is garbage to the player, so parts of any other version are thrown away.
     * Halfway through a song it also has to start reading afresh, which the exception brings about.
     */
    private fun sameVersion(app: TunogApp, spec: DataSpec, key: String, version: String, vararg caches: Cache) {
        var changed = served[key].let { it != null && it != version }
        for (c in caches) {
            if (c.hasSome(key) && c.version(key) != version) { c.drop(key); changed = true }
            c.applyContentMetadataMutations(key, ContentMetadataMutations().set(VERSION, version))
        }
        if (changed && spec.position > 0) throw StreamChangedException()
        served[key] = version
    }

    /** Forgets everything saved of a song that turned out to be unreadable, so it's fetched again. */
    fun forget(app: TunogApp, key: String) {
        app.mediaCache.drop(key)
        if (!app.offline.cache.hasAll(key)) app.offline.cache.drop(key)
        if (key.startsWith("yt:")) app.youtube.invalidate(key.removePrefix("yt:"))
    }

    private const val VERSION = "tunog_version"
    private fun Cache.version(key: String): String? = getContentMetadata(key).get(VERSION, null as String?)
    private fun Cache.hasSome(key: String) = getCachedBytes(key, 0, C.LENGTH_UNSET.toLong()) > 0
    private fun Cache.drop(key: String) {
        removeResource(key)
        // the length belonged to the old file
        applyContentMetadataMutations(key, ContentMetadataMutations().remove(ContentMetadata.KEY_CONTENT_LENGTH).remove(VERSION))
    }
}

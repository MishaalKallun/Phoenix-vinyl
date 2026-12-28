package com.personal.tunog.youtube

import android.net.Uri
import android.util.Log
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.personal.tunog.library.EXTRA_FORMAT
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

data class YtItem(
    val id: String,
    val title: String,
    val channel: String,
    val durationSec: Long,
    val thumbnail: String?,
) {
    fun toMediaItem(): MediaItem {
        val uri = Uri.parse("yt:$id")
        return MediaItem.Builder()
            .setMediaId("yt:$id")
            .setUri(uri)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(channel)
                    .setDurationMs(durationSec.takeIf { it > 0 }?.times(1000))
                    .setArtworkUri(thumbnail?.let { Uri.parse(it) })
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .setExtras(bundleOf(EXTRA_FORMAT to "YouTube"))
                    .build()
            )
            .build()
    }
}

/** A playable audio stream URL for one video. URLs expire after a few hours. */
data class ResolvedAudio(val url: String, val label: String, val at: Long, /** Which encoding it is; the same text means the same bytes. */ val version: String = "")

/** YouTube search + audio stream extraction via NewPipe Extractor. */
class YouTubeRepository(private val scope: CoroutineScope) {

    private val _results = MutableStateFlow<List<YtItem>>(emptyList())
    val results: StateFlow<List<YtItem>> = _results.asStateFlow()
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var searchJob: Job? = null
    private val resolved = ConcurrentHashMap<String, ResolvedAudio>()

    fun search(query: String, songsOnly: Boolean) {
        if (query.isBlank()) return
        searchJob?.cancel()
        searchJob = scope.launch(Dispatchers.IO) {
            _loading.value = true
            _error.value = null
            try {
                init()
                val yt = ServiceList.YouTube
                val filter = if (songsOnly) YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
                else YoutubeSearchQueryHandlerFactory.VIDEOS
                val info = SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(query.trim(), listOf(filter), ""))
                _results.value = info.relatedItems.filterIsInstance<StreamInfoItem>().mapNotNull { it.toYtItem() }
                if (_results.value.isEmpty() && info.errors.isNotEmpty()) {
                    _error.value = "Search failed: ${info.errors.first().message}"
                }
            } catch (e: Exception) {
                Log.w(TAG, "search failed", e)
                _error.value = "Search failed: ${e.message ?: e}"
            } finally {
                _loading.value = false
            }
        }
    }

    /** Blocking. Songs on YouTube Music for [query], for the For you page. */
    fun searchSongs(query: String): List<YtItem> {
        init()
        val yt = ServiceList.YouTube
        val info = SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(query.trim(), listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), ""))
        return info.relatedItems.filterIsInstance<StreamInfoItem>().mapNotNull { it.toYtItem() }
    }

    /** Blocking. What YouTube suggests watching after this video ("up next"). */
    fun related(id: String): List<YtItem> =
        info(id).relatedItems.filterIsInstance<StreamInfoItem>().mapNotNull { it.toYtItem() }

    private val infos = ConcurrentHashMap<String, Pair<StreamInfo, Long>>()

    /** Blocking. The video's stream details, shared by audio and video look-ups for a while. */
    private fun info(id: String): StreamInfo {
        infos[id]?.let { (i, at) -> if (System.currentTimeMillis() - at < URL_TTL_MS) return i }
        init()
        return StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$id").also { infos[id] = it to System.currentTimeMillis() }
    }

    private val resolvedVideo = ConcurrentHashMap<String, ResolvedAudio>()

    /**
     * Blocking. A video-only stream to show alongside the audio: the sharpest up to 720p
     * (the player's screen), preferring H.264, which the hardware decodes most efficiently.
     */
    fun resolveVideo(id: String): ResolvedAudio {
        resolvedVideo[id]?.let { if (System.currentTimeMillis() - it.at < URL_TTL_MS) return it }
        val streams = info(id).videoOnlyStreams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
        val best = streams.filter { it.height in 1..720 }.maxWithOrNull(
            compareBy<org.schabi.newpipe.extractor.stream.VideoStream>({ it.height }, { if (it.format == MediaFormat.MPEG_4) 1 else 0 }, { it.fps })
        ) ?: streams.minByOrNull { it.height } ?: throw IOException("No playable video stream for this video")
        val label = "${best.height}p ${best.format?.name ?: ""}".trim()
        Log.i(TAG, "resolved video $id -> $label")
        return ResolvedAudio(best.content, label, System.currentTimeMillis()).also { resolvedVideo[id] = it }
    }

    /**
     * Blocking. Best audio-only stream for a video, cached for a few hours. While part of the song
     * is already saved, [version] asks for that same file again, if YouTube still has it.
     */
    fun resolveAudio(id: String, version: String? = null): ResolvedAudio {
        resolved[id]?.let { if (System.currentTimeMillis() - it.at < URL_TTL_MS) return it }
        val info = info(id)
        val streams = info.audioStreams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
        val best = streams.firstOrNull { version != null && versionOf(it.content) == version }
            ?: streams.maxWithOrNull(
                compareBy<org.schabi.newpipe.extractor.stream.AudioStream>(
                    { if (it.format == MediaFormat.WEBMA_OPUS) 1 else 0 },
                    { it.averageBitrate },
                )
            ) ?: throw IOException("No playable audio stream for this video")
        val label = "${best.format?.name ?: "audio"} ${best.averageBitrate} kbps"
        Log.i(TAG, "resolved $id -> $label")
        return ResolvedAudio(best.content, label, System.currentTimeMillis(), versionOf(best.content)).also { resolved[id] = it }
    }

    /** Blocking. A new link in place of [dead], unless someone else got one already. The same file if YouTube still has it. */
    @Synchronized fun renewAudio(id: String, dead: String): ResolvedAudio {
        resolved[id]?.let { if (it.url != dead) return it }
        invalidate(id)
        return resolveAudio(id, versionOf(dead))
    }

    /** Blocking. The same for the picture. */
    @Synchronized fun renewVideo(id: String, dead: String): ResolvedAudio {
        resolvedVideo[id]?.let { if (it.url != dead) return it }
        invalidate(id)
        return resolveVideo(id)
    }

    fun invalidate(id: String) {
        resolved.remove(id)
        resolvedVideo.remove(id)
        infos.remove(id)
    }

    private fun StreamInfoItem.toYtItem(): YtItem? {
        val id = Uri.parse(url).getQueryParameter("v") ?: return null
        return YtItem(
            id = id,
            title = name,
            channel = (uploaderName ?: "").removeSuffix(" - Topic"),
            durationSec = duration,
            thumbnail = thumbnails.maxByOrNull { it.height }?.url,
        )
    }

    companion object {
        private const val TAG = "YouTube"
        private const val URL_TTL_MS = 3 * 3600 * 1000L

        /** Format, size and time of encoding, from the stream's address. */
        fun versionOf(url: String): String {
            val q = url.substringAfter('?', "").split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
            return listOf("itag", "clen", "lmt", "xtags").joinToString("/") { q[it] ?: "" }
        }

        @Volatile private var initialized = false

        fun init() {
            if (initialized) return
            synchronized(this) {
                if (!initialized) {
                    NewPipe.init(HttpDownloader, Localization("en", "PH"), ContentCountry("PH"))
                    initialized = true
                }
            }
        }
    }
}

/** NewPipe's HTTP hook, on plain HttpURLConnection. */
private object HttpDownloader : Downloader() {
    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    override fun execute(request: Request): Response {
        val c = URL(request.url()).openConnection() as HttpURLConnection
        c.requestMethod = request.httpMethod()
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", USER_AGENT)
        request.headers().forEach { (k, values) ->
            if (values.isNotEmpty()) c.setRequestProperty(k, values.joinToString(","))
        }
        request.dataToSend()?.let { data ->
            c.doOutput = true
            c.outputStream.use { it.write(data) }
        }
        try {
            val code = c.responseCode
            if (code == 429) throw ReCaptchaException("YouTube is rate-limiting requests", request.url())
            val body = (if (code >= 400) c.errorStream else c.inputStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            val headers = c.headerFields.filterKeys { it != null }
            return Response(code, c.responseMessage, headers, body, c.url.toString())
        } finally {
            c.disconnect()
        }
    }
}

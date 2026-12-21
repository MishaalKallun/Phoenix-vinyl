package com.personal.tunog.radio

import android.content.Context
import android.net.Uri
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.personal.tunog.data.Prefs
import com.personal.tunog.library.EXTRA_FORMAT
import com.personal.tunog.library.EXTRA_HLS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class Station(
    val uuid: String,
    val name: String,
    val url: String,
    val favicon: String?,
    val tags: String,
    val state: String,
    val codec: String,
    val bitrate: Int,
    val hls: Boolean,
) {
    val subtitle: String
        get() = listOfNotNull(
            state.ifBlank { null },
            listOf(codec, if (bitrate > 0) "$bitrate kbps" else "").filter { it.isNotBlank() }.joinToString(" ").ifBlank { null },
            tags.split(',').take(3).joinToString(", ").ifBlank { null },
        ).joinToString(" · ")

    fun toMediaItem(): MediaItem {
        val uri = Uri.parse(url)
        return MediaItem.Builder()
            .setMediaId("radio:$uuid")
            .setUri(uri)
            .setRequestMetadata(
                MediaItem.RequestMetadata.Builder()
                    .setMediaUri(uri)
                    .setExtras(bundleOf(EXTRA_HLS to hls))
                    .build()
            )
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(name)
                    .setStation(name)
                    .setArtist("Radio · $state".trimEnd(' ', '·'))
                    .setArtworkUri(favicon?.let { Uri.parse(it) })
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .setExtras(bundleOf(EXTRA_FORMAT to "RADIO"))
                    .build()
            )
            .build()
    }
}

/** Philippine internet radio from the free Radio Browser directory (radio-browser.info). */
class RadioRepository(context: Context, private val prefs: Prefs, private val scope: CoroutineScope) {

    private val cacheFile = File(context.filesDir, "radio_ph.json")

    private val _stations = MutableStateFlow<List<Station>>(emptyList())
    val stations: StateFlow<List<Station>> = _stations.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _favorites = MutableStateFlow(prefs.radioFavorites)
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            if (cacheFile.exists()) runCatching { _stations.value = parse(cacheFile.readText()) }
            val stale = System.currentTimeMillis() - cacheFile.lastModified() > 7L * 24 * 3600 * 1000
            if (_stations.value.isEmpty() || stale) refreshNow()
        }
    }

    fun refresh() {
        scope.launch(Dispatchers.IO) { refreshNow() }
    }

    fun toggleFavorite(uuid: String) {
        val next = _favorites.value.toMutableSet().apply { if (!remove(uuid)) add(uuid) }
        prefs.radioFavorites = next
        _favorites.value = next
    }

    private fun refreshNow() {
        if (_loading.value) return
        _loading.value = true
        _error.value = null
        try {
            val body = fetch()
            val list = parse(body)
            if (list.isNotEmpty()) {
                cacheFile.writeText(body)
                _stations.value = list
            }
        } catch (e: Exception) {
            _error.value = "Couldn't load stations: ${e.message ?: e}"
        } finally {
            _loading.value = false
        }
    }

    private fun fetch(): String {
        var last: Exception? = null
        for (host in HOSTS) {
            try {
                val c = URL("https://$host/json/stations/search?countrycode=PH&hidebroken=true&order=clickcount&reverse=true&limit=1000")
                    .openConnection() as HttpURLConnection
                c.setRequestProperty("User-Agent", "Tunog/0.1")
                c.connectTimeout = 10_000
                c.readTimeout = 20_000
                try {
                    if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode} from $host")
                    return c.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    c.disconnect()
                }
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IOException("no server")
    }

    private fun parse(json: String): List<Station> {
        val arr = JSONArray(json)
        val seen = HashSet<String>()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val url = o.optString("url_resolved").ifBlank { o.optString("url") }
            val name = o.optString("name").trim()
            if (url.isBlank() || name.isBlank() || !seen.add(name.lowercase() + url)) return@mapNotNull null
            Station(
                uuid = o.optString("stationuuid"),
                name = name,
                url = url,
                favicon = o.optString("favicon").ifBlank { null },
                tags = o.optString("tags"),
                state = o.optString("state"),
                codec = o.optString("codec"),
                bitrate = o.optInt("bitrate"),
                hls = o.optInt("hls") == 1,
            )
        }
    }

    companion object {
        private val HOSTS = listOf(
            "all.api.radio-browser.info",
            "de1.api.radio-browser.info",
            "nl1.api.radio-browser.info",
            "at1.api.radio-browser.info",
        )
    }
}

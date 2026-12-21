package com.personal.tunog.youtube

import com.personal.tunog.drive.DriveAuth
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class YtPlaylist(val id: String, val title: String, val count: Int, val thumbnail: String?)

/**
 * The signed-in YouTube account's playlists, via the YouTube Data API (read-only scope).
 * Each call costs 1 unit of the project's 10,000-unit daily quota.
 */
class YouTubeAccount(private val auth: DriveAuth) {

    /** Liked videos first, then the account's own and saved playlists. */
    fun playlists(): List<YtPlaylist> {
        val out = ArrayList<YtPlaylist>()
        runCatching {
            val ch = get("channels?part=contentDetails&mine=true").optJSONArray("items")?.optJSONObject(0)
            val likes = ch?.optJSONObject("contentDetails")?.optJSONObject("relatedPlaylists")?.optString("likes")
            if (!likes.isNullOrEmpty()) out += YtPlaylist(likes, "Liked videos", -1, null)
        }
        var page: String? = null
        do {
            val json = get("playlists?part=snippet,contentDetails&mine=true&maxResults=50" + (page?.let { "&pageToken=${enc(it)}" } ?: ""))
            val items = json.optJSONArray("items")
            for (i in 0 until (items?.length() ?: 0)) {
                val o = items!!.getJSONObject(i)
                val sn = o.getJSONObject("snippet")
                out += YtPlaylist(
                    id = o.getString("id"),
                    title = sn.optString("title"),
                    count = o.optJSONObject("contentDetails")?.optInt("itemCount") ?: 0,
                    thumbnail = thumb(sn),
                )
            }
            page = json.optString("nextPageToken").ifEmpty { null }
        } while (page != null)
        return out
    }

    /** Every playable video in a playlist (private and deleted ones are skipped). */
    fun items(playlistId: String, limit: Int = 1000): List<YtItem> {
        val out = ArrayList<YtItem>()
        var page: String? = null
        do {
            val json = get(
                "playlistItems?part=snippet,contentDetails&maxResults=50&playlistId=${enc(playlistId)}" +
                    (page?.let { "&pageToken=${enc(it)}" } ?: "")
            )
            val items = json.optJSONArray("items")
            val batch = ArrayList<YtItem>()
            for (i in 0 until (items?.length() ?: 0)) {
                val sn = items!!.getJSONObject(i).getJSONObject("snippet")
                val owner = sn.optString("videoOwnerChannelTitle")
                if (owner.isEmpty()) continue // private or deleted
                val id = sn.optJSONObject("resourceId")?.optString("videoId") ?: continue
                batch += YtItem(id, sn.optString("title"), owner.removeSuffix(" - Topic"), 0, thumb(sn))
            }
            out += withDurations(batch)
            page = json.optString("nextPageToken").ifEmpty { null }
        } while (page != null && out.size < limit)
        return out
    }

    private fun withDurations(items: List<YtItem>): List<YtItem> {
        if (items.isEmpty()) return items
        val durations = runCatching {
            val json = get("videos?part=contentDetails&id=" + enc(items.joinToString(",") { it.id }))
            val arr = json.optJSONArray("items")
            (0 until (arr?.length() ?: 0)).associate { i ->
                val o = arr!!.getJSONObject(i)
                o.getString("id") to isoSeconds(o.optJSONObject("contentDetails")?.optString("duration") ?: "")
            }
        }.getOrDefault(emptyMap())
        return items.map { it.copy(durationSec = durations[it.id] ?: 0) }
    }

    private fun thumb(snippet: JSONObject): String? {
        val t = snippet.optJSONObject("thumbnails") ?: return null
        for (k in listOf("maxres", "standard", "high", "medium", "default")) {
            t.optJSONObject(k)?.optString("url")?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return null
    }

    /** "PT1H2M3S" -> 3723 */
    private fun isoSeconds(s: String): Long {
        val m = Regex("P(?:(\\d+)D)?T?(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?").matchEntire(s) ?: return 0
        val (d, h, min, sec) = m.destructured
        return (d.toLongOrNull() ?: 0) * 86400 + (h.toLongOrNull() ?: 0) * 3600 + (min.toLongOrNull() ?: 0) * 60 + (sec.toLongOrNull() ?: 0)
    }

    private fun get(path: String, retry: Boolean = true): JSONObject {
        val token = auth.tokenBlocking() ?: throw IOException("Sign in to YouTube first")
        val c = URL("$API/$path").openConnection() as HttpURLConnection
        c.setRequestProperty("Authorization", "Bearer $token")
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        try {
            val code = c.responseCode
            if (code == 401 && retry) {
                auth.invalidate()
                return get(path, false)
            }
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault(text.take(200))
                throw IOException("YouTube: $msg")
            }
            return JSONObject(text)
        } finally {
            c.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    companion object {
        private const val API = "https://www.googleapis.com/youtube/v3"
    }
}

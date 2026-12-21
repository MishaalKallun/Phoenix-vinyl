package com.personal.tunog.history

import android.content.Context
import android.util.Log
import com.personal.tunog.data.Prefs
import com.personal.tunog.library.Track
import com.personal.tunog.playlist.Entry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Sends your listens to ListenBrainz (listenbrainz.org), with your own user token.
 * Listens made offline wait in a small file and go out with the next one that gets through.
 */
class Scrobbler(
    context: Context,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
    private val library: () -> List<Track>,
) {
    private val pendingFile = File(context.filesDir, "scrobbles-pending.json")
    private val lock = Mutex()

    data class Status(val user: String? = null, val sent: Int = 0, val waiting: Int = 0, val error: String? = null)

    private val _status = MutableStateFlow(Status(user = prefs.token(KEY_USER)))
    val status: StateFlow<Status> = _status.asStateFlow()

    val connected: Boolean get() = prefs.token(KEY_TOKEN) != null

    init { scope.launch(Dispatchers.IO) { _status.value = _status.value.copy(waiting = readPending().length()) } }

    /** Checks a pasted token and, if it's good, keeps it. Returns the ListenBrainz user name or an error. */
    suspend fun connect(token: String): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        runCatching {
            val c = open("https://api.listenbrainz.org/1/validate-token", token.trim())
            val body = c.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(body)
            if (!o.optBoolean("valid")) error("ListenBrainz didn't accept that token")
            val user = o.optString("user_name")
            prefs.setToken(KEY_TOKEN, token.trim())
            prefs.setToken(KEY_USER, user)
            _status.value = Status(user = user, waiting = readPending().length())
            flush()
            user
        }
    }

    fun disconnect() {
        prefs.setToken(KEY_TOKEN, null)
        prefs.setToken(KEY_USER, null)
        _status.value = Status()
    }

    /** A finished listen (see [ListenTracker]). */
    fun listened(entry: Entry, at: Long) {
        if (!connected) return
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                val a = readPending()
                a.put(JSONObject().put("listened_at", at / 1000).put("track_metadata", metadata(entry)))
                // keep at most a few thousand waiting
                val trimmed = if (a.length() > 5000) JSONArray().also { n -> for (i in a.length() - 5000 until a.length()) n.put(a.get(i)) } else a
                writePending(trimmed)
                _status.value = _status.value.copy(waiting = trimmed.length())
            }
            flush()
        }
    }

    /** What's on now (shown on your profile; not stored as a listen). */
    fun playingNow(entry: Entry) {
        val token = prefs.token(KEY_TOKEN) ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                post(token, JSONObject().put("listen_type", "playing_now")
                    .put("payload", JSONArray().put(JSONObject().put("track_metadata", metadata(entry)))))
            }
        }
    }

    /** Sends everything waiting, up to 100 at a time. */
    fun flush() {
        val token = prefs.token(KEY_TOKEN) ?: return
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                var a = readPending()
                while (a.length() > 0) {
                    val n = minOf(100, a.length())
                    val batch = JSONArray().also { b -> for (i in 0 until n) b.put(a.get(i)) }
                    val ok = runCatching {
                        post(token, JSONObject().put("listen_type", if (n == 1) "single" else "import").put("payload", batch))
                    }.onFailure { Log.w(TAG, "send failed", it) }
                    if (ok.isFailure) {
                        _status.value = _status.value.copy(error = ok.exceptionOrNull()?.message, waiting = a.length())
                        return@withLock
                    }
                    a = JSONArray().also { r -> for (i in n until a.length()) r.put(a.get(i)) }
                    writePending(a)
                    _status.value = _status.value.copy(sent = _status.value.sent + n, waiting = a.length(), error = null)
                }
            }
        }
    }

    private fun metadata(e: Entry): JSONObject {
        val t = if (e.kind == "drive") library().firstOrNull { it.id == e.id } else null
        val info = JSONObject()
            .put("media_player", "Phoenix Vinyl")
            .put("submission_client", "Phoenix Vinyl")
        if (e.durationMs > 0) info.put("duration_ms", e.durationMs)
        if (e.kind == "yt") info.put("origin_url", "https://www.youtube.com/watch?v=${e.id}")
        return JSONObject()
            .put("artist_name", e.artist.ifBlank { "Unknown artist" })
            .put("track_name", e.title)
            .apply { t?.album?.takeIf { it.isNotBlank() }?.let { put("release_name", it) } }
            .put("additional_info", info)
    }

    private fun open(url: String, token: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 20_000
            setRequestProperty("Authorization", "Token $token")
        }

    private fun post(token: String, body: JSONObject) {
        val c = open("https://api.listenbrainz.org/1/submit-listens", token)
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = c.responseCode
        if (code == 401) { disconnect(); error("ListenBrainz token was rejected — connect again") }
        if (code !in 200..299) error("ListenBrainz answered $code")
        c.inputStream.close()
    }

    private fun readPending(): JSONArray = runCatching { if (pendingFile.exists()) JSONArray(pendingFile.readText()) else JSONArray() }.getOrDefault(JSONArray())

    private fun writePending(a: JSONArray) {
        val tmp = File(pendingFile.path + ".tmp")
        tmp.writeText(a.toString())
        tmp.renameTo(pendingFile)
    }

    companion object {
        private const val TAG = "Scrobbler"
        private const val KEY_TOKEN = "listenbrainz_token"
        private const val KEY_USER = "listenbrainz_user"
    }
}

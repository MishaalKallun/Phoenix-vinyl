package com.personal.tunog.library

import android.content.Context
import android.util.Log
import com.personal.tunog.drive.DriveClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.coroutines.coroutineContext

/** A file found damaged, and why. Tied to the file's version, so a replaced file starts clean. */
data class Damage(val id: String, val modified: String, val reason: String, val name: String, val folder: String, val at: Long)

/**
 * Finds damaged music files: ones that don't start like the audio file they claim to be, or
 * whose data is blank (all zeros) at the start or in the middle — what's left after a copy
 * or download goes wrong. Damaged files are kept out of the library and listed in Settings.
 * Reads only a few kilobytes of each file from Drive.
 */
class DamageStore(context: Context, private val drive: DriveClient, private val scope: CoroutineScope) {
    private val file = File(context.filesDir, "damaged.json")

    private val _damaged = MutableStateFlow<Map<String, Damage>>(emptyMap())
    val damaged: StateFlow<Map<String, Damage>> = _damaged.asStateFlow()

    data class Progress(val running: Boolean = false, val done: Int = 0, val total: Int = 0, val lastRun: Long = 0, val error: String? = null)
    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    private var job: Job? = null

    init {
        runCatching {
            if (file.exists()) {
                val o = JSONObject(file.readText())
                val d = o.optJSONObject("files") ?: JSONObject()
                _damaged.value = d.keys().asSequence().associateWith { k ->
                    val x = d.getJSONObject(k)
                    Damage(k, x.optString("m"), x.optString("r"), x.optString("n"), x.optString("f"), x.optLong("at"))
                }
                _progress.value = Progress(lastRun = o.optLong("lastRun"))
            }
        }
    }

    /** True when this version of the song is known to be damaged. */
    fun isDamaged(t: Track, map: Map<String, Damage> = _damaged.value) = map[t.id]?.modified == t.modified

    /** Checks every song (or just [only]); runs in the background, one scan at a time. */
    fun check(tracks: List<Track>, only: Set<String>? = null) {
        if (job?.isActive == true) return
        // only Drive files are checked: a song on the device plays from the file itself
        val list = (if (only == null) tracks else tracks.filter { it.id in only }).filterNot { LocalLibrary.isLocal(it.id) }
        job = scope.launch(Dispatchers.IO) {
            _progress.value = _progress.value.copy(running = true, done = 0, total = list.size, error = null)
            try {
                val gate = Semaphore(12) // each check is mostly waiting on Drive
                val found = HashMap<String, Damage>()
                val cleared = HashSet<String>()
                coroutineScope {
                    list.map { t ->
                        async {
                            gate.withPermit {
                                coroutineContext.ensureActive()
                                val reason = runCatching { inspect(t) }.getOrElse { e ->
                                    Log.w(TAG, "couldn't check ${t.fileName}: $e"); null // network trouble isn't damage
                                }
                                synchronized(found) { if (reason != null) found[t.id] = Damage(t.id, t.modified, reason, t.fileName, t.folder, System.currentTimeMillis()) else cleared += t.id }
                                _progress.update { it.copy(done = it.done + 1) }
                            }
                        }
                    }.awaitAll()
                }
                _damaged.update { (it - cleared) + found }
                _progress.update { it.copy(running = false, lastRun = System.currentTimeMillis()) }
                save()
                Log.d(TAG, "checked ${list.size}: ${found.size} damaged")
            } catch (e: Exception) {
                _progress.update { it.copy(running = false, error = if (e is kotlinx.coroutines.CancellationException) null else e.message) }
                _damaged.value.let { save() }
                if (e is kotlinx.coroutines.CancellationException) throw e
            }
        }
    }

    fun cancel() { job?.cancel() }

    /** Records a song that failed to play because its data isn't valid audio. */
    fun markFromPlayback(t: Track) {
        _damaged.update { it + (t.id to Damage(t.id, t.modified, "Couldn't be played: not a valid audio file", t.fileName, t.folder, System.currentTimeMillis())) }
        scope.launch(Dispatchers.IO) { save() }
    }

    /** Puts a file back in the library (e.g. if a check was wrong). */
    fun release(id: String) {
        _damaged.update { it - id }
        scope.launch(Dispatchers.IO) { save() }
    }

    /** Null when the file looks fine, otherwise why it's damaged. */
    private fun inspect(t: Track): String? {
        val head = drive.downloadRange(t.id, 0, 16 * 1024)
        if (head.isEmpty()) return "Empty file"
        if (blank(head, 4096)) return "No audio data at the start (blank)"
        val ext = t.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        signatureProblem(head, ext)?.let { return it }
        if (t.size > 512 * 1024) {
            val mid = drive.downloadRange(t.id, t.size / 2, 4 * 1024)
            if (mid.isNotEmpty() && blank(mid, mid.size)) return "Blank data in the middle (incomplete copy)"
        }
        return null
    }

    private fun blank(b: ByteArray, n: Int): Boolean {
        for (i in 0 until minOf(n, b.size)) if (b[i].toInt() != 0) return false
        return true
    }

    private fun ascii(b: ByteArray, at: Int, s: String) =
        b.size >= at + s.length && s.indices.all { b[at + it].toInt().toChar() == s[it] }

    /** Skips an ID3v2 tag at the start, as many FLAC and MP3 files have one. */
    private fun afterId3(b: ByteArray): Int {
        if (!ascii(b, 0, "ID3") || b.size < 10) return 0
        val size = ((b[6].toInt() and 0x7f) shl 21) or ((b[7].toInt() and 0x7f) shl 14) or ((b[8].toInt() and 0x7f) shl 7) or (b[9].toInt() and 0x7f)
        return 10 + size + (if ((b[5].toInt() and 0x10) != 0) 10 else 0)
    }

    private fun signatureProblem(b: ByteArray, ext: String): String? {
        val start = afterId3(b)
        fun sync(at: Int) = b.size > at + 1 && (b[at].toInt() and 0xff) == 0xff && (b[at + 1].toInt() and 0xe0) == 0xe0
        val ok = when (ext) {
            "flac" -> start >= b.size || ascii(b, start, "fLaC") // a huge ID3 tag can run past what we read
            "mp3" -> start > 0 || sync(0)
            "m4a", "alac", "mp4" -> ascii(b, 4, "ftyp")
            "aac" -> start > 0 || sync(0)
            "ogg", "oga", "opus" -> ascii(b, 0, "OggS")
            "wav" -> ascii(b, 0, "RIFF") && ascii(b, 8, "WAVE")
            "aif", "aiff" -> ascii(b, 0, "FORM")
            "wv" -> ascii(b, 0, "wvpk")
            "ape" -> ascii(b, 0, "MAC ")
            "dsf" -> ascii(b, 0, "DSD ")
            "dff" -> ascii(b, 0, "FRM8")
            else -> true
        }
        return if (ok) null else "Not a valid ${ext.uppercase(Locale.ROOT)} file (its start is wrong)"
    }

    @Synchronized
    private fun save() = runCatching {
        val d = JSONObject()
        _damaged.value.values.forEach { x ->
            d.put(x.id, JSONObject().put("m", x.modified).put("r", x.reason).put("n", x.name).put("f", x.folder).put("at", x.at))
        }
        val o = JSONObject().put("files", d).put("lastRun", _progress.value.lastRun)
        val tmp = File(file.path + ".tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(file)
    }

    companion object { private const val TAG = "DamageCheck" }
}

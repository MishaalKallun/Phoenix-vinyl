package com.personal.tunog.library

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.personal.tunog.data.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * Music in a folder on the device itself (internal storage or an SD card), picked with
 * Android's folder picker. Its songs join the library next to the Drive ones; they play
 * straight from the file, so they never use the download cache.
 *
 * A song's id is "local:" + its document address, so everything that looks songs up by id
 * (playlists, history, likes, tag fixes) works the same as for Drive songs.
 */
class LocalLibrary(private val context: Context, private val prefs: Prefs, private val scope: CoroutineScope) {
    data class Status(val scanning: Boolean = false, val found: Int = 0, val reading: Int = 0, val toRead: Int = 0, val error: String? = null)

    private val indexFile = File(context.filesDir, "local_library.json")
    private val artDir = File(context.filesDir, "art").apply { mkdirs() }

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    private var job: Job? = null

    val folderName: String? get() = prefs.localFolderName

    init {
        job = scope.launch(Dispatchers.IO) {
            load()
            // pick up songs added or removed since last time (a local scan is quick)
            if (prefs.localFolderUri != null) runCatching { scan() }.onFailure { fail(it) }
        }
    }

    /** A folder was picked in Android's folder picker. */
    fun choose(tree: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(tree, flags) }
        // let go of the old folder's permission
        prefs.localFolderUri?.let { old ->
            if (old != tree.toString()) runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(old), flags) }
        }
        prefs.localFolderUri = tree.toString()
        prefs.localFolderName = nameOf(tree)
        _tracks.value = emptyList()
        rescan()
    }

    /** Takes the folder's songs out of the library (the files themselves are untouched). */
    fun remove() {
        job?.cancel()
        prefs.localFolderUri?.let { runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(it), Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        prefs.localFolderUri = null
        prefs.localFolderName = null
        _tracks.value = emptyList()
        _status.value = Status()
        indexFile.delete()
    }

    fun rescan() {
        val previous = job
        job = scope.launch(Dispatchers.IO) {
            previous?.cancel()
            runCatching { scan() }.onFailure { fail(it) }
        }
    }

    private fun fail(e: Throwable) {
        if (e is CancellationException) throw e
        Log.w(TAG, "local scan failed", e)
        _status.update { it.copy(scanning = false, error = e.message ?: e.toString()) }
    }

    private fun nameOf(tree: Uri): String {
        val docId = DocumentsContract.getTreeDocumentId(tree)
        // "primary:Music/Albums" -> "Albums"; "primary:" -> "Internal storage"
        val path = docId.substringAfter(':', "")
        return path.substringAfterLast('/').ifEmpty { if (docId.startsWith("primary")) "Internal storage" else "SD card" }
    }

    private data class Doc(val id: String, val name: String, val mime: String, val size: Long, val modified: Long)

    private fun children(tree: Uri, docId: String): List<Doc> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val out = ArrayList<Doc>()
        context.contentResolver.query(uri, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) out += Doc(c.getString(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getLong(3), c.getLong(4))
        }
        return out
    }

    private suspend fun scan() {
        val treeStr = prefs.localFolderUri ?: return
        val tree = Uri.parse(treeStr)
        val top = prefs.localFolderName ?: "On this device"
        _status.value = Status(scanning = true)
        val old = _tracks.value.associateBy { it.id }
        val found = ArrayList<Track>()
        val covers = HashMap<String, Uri>() // folder -> best cover picture
        val coverRank = HashMap<String, Int>()
        val queue = ArrayDeque<Pair<String, String>>()
        queue.add(DocumentsContract.getTreeDocumentId(tree) to top)
        while (queue.isNotEmpty()) {
            coroutineContext.ensureActive()
            val (docId, path) = queue.removeFirst()
            for (d in children(tree, docId)) {
                val ext = d.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                when {
                    d.mime == DocumentsContract.Document.MIME_TYPE_DIR -> queue.addLast(d.id to "$path/${d.name}")
                    !LibraryRepository.isPlaylistFile(d.name) && (d.mime.startsWith("audio/") || ext in AUDIO_EXT) -> {
                        val id = ID_PREFIX + DocumentsContract.buildDocumentUriUsingTree(tree, d.id)
                        val mod = d.modified.toString()
                        val prev = old[id]
                        found += if (prev != null && prev.modified == mod) prev.copy(folder = path)
                        else Track.fromFile(com.personal.tunog.drive.DriveFile(id, d.name, d.mime, d.size, mod), path)
                    }
                    LibraryRepository.isImage(d.name) -> {
                        val score = LibraryRepository.coverScore(d.name) ?: continue
                        if (score > (coverRank[path] ?: -1)) {
                            coverRank[path] = score
                            covers[path] = DocumentsContract.buildDocumentUriUsingTree(tree, d.id)
                        }
                    }
                }
            }
            _status.update { it.copy(found = found.size) }
        }
        _tracks.value = found
        save()
        _status.update { it.copy(scanning = false) }
        readTags(covers)
    }

    /** Reads real tags and cover art from each new file (quick: it's on the device). */
    private suspend fun readTags(covers: Map<String, Uri>) {
        val pending = _tracks.value.filter { !it.enriched }
        if (pending.isEmpty()) return
        _status.update { it.copy(reading = 0, toRead = pending.size) }
        val done = HashMap<String, Track>()
        for ((n, t) in pending.withIndex()) {
            coroutineContext.ensureActive()
            tagsOf(t, covers[t.folder])?.let { done[t.id] = it }
            if (done.size >= 50 || n == pending.lastIndex) {
                val batch = HashMap(done)
                _tracks.update { list -> list.map { batch[it.id] ?: it } }
                done.clear()
            }
            _status.update { it.copy(reading = n + 1) }
        }
        save()
        _status.update { it.copy(toRead = 0) }
    }

    private fun tagsOf(t: Track, folderCover: Uri?): Track? {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uriOf(t.id))
            fun k(key: Int) = mmr.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
            val artist = k(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: t.artist
            val album = k(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: t.album
            val albumArtist = k(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            val key = artKey(albumArtist ?: artist, album)
            val art = saveArt(key) { mmr.embeddedPicture }
                ?: folderCover?.let { c -> saveArt(key) { runCatching { context.contentResolver.openInputStream(c)?.use { it.readBytes() } }.getOrNull() } }
            t.copy(
                title = k(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: t.title,
                artist = artist, album = album, albumArtist = albumArtist,
                trackNo = k(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.substringBefore('/')?.toIntOrNull() ?: t.trackNo,
                discNo = k(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)?.substringBefore('/')?.toIntOrNull() ?: 0,
                year = k(MediaMetadataRetriever.METADATA_KEY_YEAR)?.take(4)?.toIntOrNull()
                    ?: k(MediaMetadataRetriever.METADATA_KEY_DATE)?.take(4)?.toIntOrNull() ?: 0,
                durationMs = k(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
                sampleRate = k(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0,
                bits = k(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull() ?: 0,
                artPath = art,
                enriched = true,
            )
        } catch (e: Exception) {
            Log.w(TAG, "tags failed for ${t.fileName}: $e")
            t.copy(enriched = true) // a local file that can't be read now won't read better later
        } finally {
            mmr.release()
        }
    }

    private fun saveArt(key: String, bytes: () -> ByteArray?): String? {
        val f = File(artDir, "$key.jpg")
        if (f.exists()) return f.path
        val data = bytes() ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 600) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
        return f.path
    }

    // same key as the Drive library, so an album on both shares one cover file
    private fun artKey(artist: String, album: String): String =
        MessageDigest.getInstance("MD5").digest("${artist.lowercase()}|${album.lowercase()}".toByteArray()).joinToString("") { "%02x".format(it) }

    private fun load() = runCatching {
        if (!indexFile.exists()) return@runCatching
        val arr = JSONObject(indexFile.readText()).getJSONArray("tracks")
        _tracks.value = List(arr.length()) { Track.fromJson(arr.getJSONObject(it)) }
    }

    @Synchronized private fun save() = runCatching {
        val arr = JSONArray()
        _tracks.value.forEach { arr.put(it.toJson()) }
        val tmp = File(indexFile.path + ".tmp")
        tmp.writeText(JSONObject().put("tracks", arr).toString())
        tmp.renameTo(indexFile)
    }

    companion object {
        private const val TAG = "LocalLibrary"
        const val ID_PREFIX = "local:"
        private val AUDIO_EXT = setOf("flac", "mp3", "m4a", "aac", "alac", "ogg", "oga", "opus", "wav", "aif", "aiff", "wv", "ape", "dsf", "dff")

        fun isLocal(trackId: String) = trackId.startsWith(ID_PREFIX)
        fun uriOf(trackId: String): Uri = Uri.parse(trackId.removePrefix(ID_PREFIX))
    }
}

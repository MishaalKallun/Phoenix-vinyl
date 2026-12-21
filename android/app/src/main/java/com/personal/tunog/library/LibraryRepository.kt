package com.personal.tunog.library

import kotlinx.coroutines.flow.stateIn

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.Log
import com.personal.tunog.data.Prefs
import com.personal.tunog.drive.DriveAuth
import com.personal.tunog.drive.DriveClient
import com.personal.tunog.drive.DriveFile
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
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * Library index of audio files under one Google Drive folder.
 * 1. scan: walks the folder tree with the Drive API (fast; guesses tags from paths)
 * 2. enrich: reads real tags + cover art from each file over HTTP (slow; runs in background)
 */
class LibraryRepository(
    context: Context,
    private val prefs: Prefs,
    private val drive: DriveClient,
    private val auth: DriveAuth,
    private val scope: CoroutineScope,
) {
    data class Status(
        val scanning: Boolean = false,
        val foldersScanned: Int = 0,
        val filesFound: Int = 0,
        val enriching: Boolean = false,
        val enriched: Int = 0,
        val toEnrich: Int = 0,
        val error: String? = null,
    )

    private val indexFile = File(context.filesDir, "library.json")
    private val artDir = File(context.filesDir, "art").apply { mkdirs() }

    /** Songs as read from Drive. */
    private val _tracks = MutableStateFlow<List<Track>>(emptyList())

    /** Your tag corrections, kept on the player. */
    val edits = TagEdits(context)

    /** Damaged files found by the check (or by failing to play). */
    val damage = DamageStore(context, drive, scope)

    /** Songs in a music folder on the device itself. */
    val local = LocalLibrary(context, prefs, scope)

    /**
     * Songs as the app shows them: Drive's tags with your corrections on top, without the
     * songs you hid or the files found damaged.
     */
    val tracks: StateFlow<List<Track>> = kotlinx.coroutines.flow.combine(_tracks, local.tracks, edits.edits, damage.damaged) { drive, device, e, bad ->
        (if (device.isEmpty()) drive else drive + device).mapNotNull { t ->
            if (bad.isNotEmpty() && damage.isDamaged(t, bad)) return@mapNotNull null
            val edit = e[t.id] ?: return@mapNotNull t
            if (edit.hidden) null else edit.applyTo(t)
        }
    }.stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())

    /** Every song as read from Drive, for checking files (damaged ones included). */
    fun rawTracks(): List<Track> = _tracks.value + local.tracks.value

    /** Every song including hidden ones, with corrections applied (for the health check). */
    fun allTracks(): List<Track> { val e = edits.edits.value; return rawTracks().map { e[it.id]?.applyTo(it) ?: it } }

    /** Romaji readings of Japanese names. */
    val romaji = RomajiIndex(context, scope).also { it.follow(tracks) }

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    /** Drive folder path -> file id of cover.jpg / folder.jpg in that folder. */
    private val covers = HashMap<String, String>()
    /** "folder/basename" (lowercase) -> file id of a .lrc lyrics file next to the song. */
    private val lyricFiles = HashMap<String, String>()

    fun lrcFileFor(t: Track): String? = synchronized(lyricFiles) {
        lyricFiles["${t.folder}/${t.fileName.substringBeforeLast('.')}".lowercase()]
    }
    private var job: Job? = null

    init {
        job = scope.launch(Dispatchers.IO) {
            val rules = load()
            if (prefs.driveConnected) {
                // covers are picked from the folder listing, so list the folders again once
                // when the rules for picking them have improved; if that fails (offline, say),
                // the library is still there and the next launch tries again
                if (rules < COVER_RULES && _tracks.value.isNotEmpty() && prefs.rootFolderId != null) {
                    try {
                        scan()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "folder rescan failed", e)
                        _status.update { it.copy(scanning = false) }
                    }
                }
                runCatching { folderCovers(); enrich() }.onFailure {
                    if (it is CancellationException) throw it
                    Log.w(TAG, "startup library work failed", it)
                    _status.update { s -> s.copy(scanning = false, enriching = false) }
                }
            }
        }
    }

    fun rescan() = launchJob { scan(); folderCovers(); enrich() }

    /**
     * Albums whose folder has a cover.jpg get it straight away, so the rack isn't blank
     * while the (much slower) tag reading works through the library.
     */
    private suspend fun folderCovers() {
        val waiting = _tracks.value.filter { it.artPath == null }.map { it.folder }.toSet()
        val todo = synchronized(covers) { waiting.filter { it in covers } }
        if (todo.isEmpty()) return
        for ((n, folder) in todo.withIndex()) {
            coroutineContext.ensureActive()
            val path = coverFromFolder(folder, artKey("folder", folder)) ?: continue
            publish(_tracks.value.filter { it.folder == folder && it.artPath == null }.associate { it.id to it.copy(artPath = path) })
            if (n % 20 == 19) save()
        }
        save()
    }

    fun clear() {
        job?.cancel()
        _tracks.value = emptyList()
        covers.clear()
        indexFile.delete()
        _status.value = Status()
    }

    private fun launchJob(block: suspend () -> Unit) {
        val previous = job
        job = scope.launch(Dispatchers.IO) {
            previous?.cancelAndJoinSafely()
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "library job failed", e)
                _status.update { it.copy(scanning = false, enriching = false, error = e.message ?: e.toString()) }
            }
        }
    }

    private suspend fun Job.cancelAndJoinSafely() {
        cancel()
        try { join() } catch (_: Exception) {}
    }

    private suspend fun scan() {
        val root = prefs.rootFolderId ?: throw IOException("Choose a music folder first")
        _status.value = Status(scanning = true)
        val old = _tracks.value.associateBy { it.id }
        val found = ArrayList<Track>()
        val newCovers = HashMap<String, String>()
        val images = HashMap<String, MutableList<DriveFile>>()
        val newLrc = HashMap<String, String>()
        val queue = ArrayDeque<Pair<String, String>>()
        queue.add(root to "")
        var folders = 0
        while (queue.isNotEmpty()) {
            coroutineContext.ensureActive()
            val (id, path) = queue.removeFirst()
            for (f in drive.listChildren(id)) {
                when {
                    f.isFolder -> queue.addLast(f.id to if (path.isEmpty()) f.name else "$path/${f.name}")
                    isAudio(f) -> {
                        val prev = old[f.id]
                        found += if (prev != null && prev.modified == f.modified) prev.copy(folder = path)
                        else Track.fromFile(f, path)
                    }
                    isImage(f.name) -> images.getOrPut(path) { ArrayList() } += f
                    f.name.endsWith(".lrc", ignoreCase = true) ->
                        newLrc["$path/${f.name.substringBeforeLast('.')}".lowercase()] = f.id
                }
            }
            folders++
            _status.update { it.copy(foldersScanned = folders, filesFound = found.size) }
        }
        newCovers.putAll(pickCovers(found.mapTo(HashSet()) { it.folder }, images))
        synchronized(covers) {
            covers.clear()
            covers.putAll(newCovers)
        }
        synchronized(lyricFiles) {
            lyricFiles.clear()
            lyricFiles.putAll(newLrc)
        }
        _tracks.value = found
        save()
        _status.update { it.copy(scanning = false) }
    }

    private suspend fun enrich() {
        // Files found damaged can't be read, so don't retry them on every launch.
        val bad = damage.damaged.value
        val pending = _tracks.value.filter { !it.enriched && !damage.isDamaged(it, bad) }
        if (pending.isEmpty()) return
        _status.update { it.copy(enriching = true, enriched = 0, toEnrich = pending.size, error = null) }
        val batch = HashMap<String, Track>()
        var done = 0
        for (t in pending) {
            coroutineContext.ensureActive()
            val token = auth.tokenBlocking() ?: break
            readTags(t, token)?.let { batch[t.id] = it }
            done++
            if (batch.size >= 25 || done == pending.size) {
                publish(batch)
                batch.clear()
                save() // keep progress if the app is closed mid-scan
            }
            _status.update { it.copy(enriched = done) }
        }
        publish(batch)
        save()
        _status.update { it.copy(enriching = false) }
    }

    private fun publish(updates: Map<String, Track>) {
        if (updates.isEmpty()) return
        _tracks.update { list -> list.map { updates[it.id] ?: it } }
    }

    private fun readTags(t: Track, token: String): Track? {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(DriveClient.mediaUrl(t.id), mapOf("Authorization" to "Bearer $token"))
            fun k(key: Int) = mmr.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }

            val artist = k(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: t.artist
            val album = k(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: t.album
            val albumArtist = k(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            val artKey = artKey(albumArtist ?: artist, album)
            val art = saveArt(artKey) { mmr.embeddedPicture } ?: coverFromFolder(t.folder, artKey)

            t.copy(
                title = k(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: t.title,
                artist = artist,
                album = album,
                albumArtist = albumArtist,
                trackNo = k(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                    ?.substringBefore('/')?.toIntOrNull() ?: t.trackNo,
                discNo = k(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
                    ?.substringBefore('/')?.toIntOrNull() ?: 0,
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
            null // retried on a later run
        } finally {
            mmr.release()
        }
    }

    private fun coverFromFolder(folder: String, key: String): String? {
        val id = synchronized(covers) { covers[folder] } ?: return null
        return saveArt(key) { runCatching { drive.download(id) }.getOrNull() }
    }

    /** Stores a downscaled copy of the album art once per album. */
    private fun saveArt(key: String, bytes: () -> ByteArray?): String? {
        val f = File(artDir, "$key.jpg")
        if (f.exists()) return f.path
        val data = bytes() ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= ART_SIZE) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
        return f.path
    }

    private fun artKey(artist: String, album: String): String {
        val md = MessageDigest.getInstance("MD5").digest("${artist.lowercase()}|${album.lowercase()}".toByteArray())
        return md.joinToString("") { "%02x".format(it) }
    }

    /** Reads the saved index; returns the cover rules it was made with. */
    private fun load(): Int {
        if (!indexFile.exists()) return COVER_RULES
        return try {
            val o = JSONObject(indexFile.readText())
            val arr = o.getJSONArray("tracks")
            _tracks.value = List(arr.length()) { Track.fromJson(arr.getJSONObject(it)) }
                .filterNot { isPlaylistFile(it.fileName) } // indexes from before playlists were skipped
            val c = o.optJSONObject("covers")
            if (c != null) synchronized(covers) {
                for (k in c.keys()) covers[k] = c.getString(k)
            }
            val l = o.optJSONObject("lrc")
            if (l != null) synchronized(lyricFiles) {
                for (k in l.keys()) lyricFiles[k] = l.getString(k)
            }
            o.optInt("coverRules", 1)
        } catch (e: Exception) {
            Log.w(TAG, "could not load library index", e)
            COVER_RULES
        }
    }

    @Synchronized
    private fun save() {
        val arr = JSONArray()
        _tracks.value.forEach { arr.put(it.toJson()) }
        val c = JSONObject()
        synchronized(covers) { covers.forEach { (k, v) -> c.put(k, v) } }
        val l = JSONObject()
        synchronized(lyricFiles) { lyricFiles.forEach { (k, v) -> l.put(k, v) } }
        val tmp = File(indexFile.path + ".tmp")
        tmp.writeText(JSONObject().put("tracks", arr).put("covers", c).put("lrc", l).put("coverRules", COVER_RULES).toString())
        tmp.renameTo(indexFile)
    }

    companion object {
        private const val TAG = "Library"
        private const val ART_SIZE = 600
        private val audioExt = setOf(
            "flac", "mp3", "m4a", "aac", "alac", "ogg", "oga", "opus", "wav", "aif", "aiff", "wv", "ape", "dsf", "dff"
        )
        private val coverName = Regex("^(cover|folder|front|album)\\.(jpe?g|png)$", RegexOption.IGNORE_CASE)

        /** Playlists and cue sheets: Drive gives some of these an audio type, but they aren't songs. */
        private val notSongExt = setOf("m3u", "m3u8", "pls", "cue", "xspf", "wpl", "asx", "log", "lrc")

        fun isPlaylistFile(name: String) = name.substringAfterLast('.', "").lowercase(Locale.ROOT) in notSongExt

        fun isAudio(f: DriveFile) = !isPlaylistFile(f.name) && (
            f.mimeType.startsWith("audio/") ||
                f.name.substringAfterLast('.', "").lowercase(Locale.ROOT) in audioExt)

        fun isCover(name: String) = coverName.matches(name)

        /** Bumped when the cover-picking rules change, so an old index gets its folders listed again. */
        const val COVER_RULES = 2

        private val imageName = Regex("\\.(jpe?g|png|webp)$", RegexOption.IGNORE_CASE)
        fun isImage(name: String) = imageName.containsMatchIn(name)

        /** Pictures of the back, the disc, the inside of the case... never the album's face. */
        private val notFront = Regex(
            "back|inner|inside|inlay|tray|spine|obi|disc|disk|\\bcd\\b|label|rear|sticker|insert|matrix|\\bura\\b",
            RegexOption.IGNORE_CASE,
        )
        private val discFolder = Regex("^(disc|disk|cd|dvd)[\\s._-]*\\d+", RegexOption.IGNORE_CASE)

        /**
         * How much a picture's file name looks like the album cover; null = not a cover at all.
         * cover.jpg / folder.jpg win, then names with "front" or "cover" in them (Cover_01.jpg,
         * large_cover.jpg, cover1.jpg), then a scan's first page or a lone catalogue-number picture.
         */
        internal fun coverScore(name: String): Int? {
            val base = name.substringBeforeLast('.').lowercase(Locale.ROOT)
            if (coverName.matches(name)) return 100
            if (notFront.containsMatchIn(base)) return null
            return when {
                "front" in base -> 90
                "cover" in base || "folder" in base || "jacket" in base -> 80
                "booklet" in base -> if (Regex("\\D0*1$").containsMatchIn(base)) 30 else null
                else -> 20
            }
        }

        private fun best(files: List<DriveFile>?): Pair<Int, DriveFile>? = files
            ?.mapNotNull { f -> coverScore(f.name)?.let { it to f } }
            // the lowest-numbered one when several tie: Cover_01 before Cover_02, 0001 before 0002
            ?.sortedWith(compareByDescending<Pair<Int, DriveFile>> { it.first }.thenBy { it.second.name.length }.thenBy { it.second.name.lowercase(Locale.ROOT) })
            ?.firstOrNull()

        /**
         * Folder path -> file id of its cover, for every folder that holds songs. A folder with no
         * picture of its own borrows one from a "scans"/"artwork" folder inside it, and a
         * "Disc 1"/"CD2" folder borrows the album folder's cover above it.
         */
        internal fun pickCovers(songFolders: Set<String>, images: Map<String, List<DriveFile>>): Map<String, String> {
            val out = HashMap<String, String>()
            for (folder in songFolders) {
                var pick = best(images[folder])
                if (pick == null) {
                    // pictures in a folder directly inside this one, at a lower rank
                    pick = images.entries
                        .filter { (p, _) -> p.substringBeforeLast('/', "") == folder && p != folder }
                        .mapNotNull { (_, files) -> best(files)?.let { (s, f) -> (s - 10) to f } }
                        .maxByOrNull { it.first }
                }
                if (pick == null && folder.contains('/') && discFolder.containsMatchIn(folder.substringAfterLast('/'))) {
                    pick = best(images[folder.substringBeforeLast('/')])
                }
                if (pick != null) out[folder] = pick.second.id
            }
            return out
        }
    }
}

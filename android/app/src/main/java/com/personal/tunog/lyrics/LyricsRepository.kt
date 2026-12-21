package com.personal.tunog.lyrics

import android.content.Context
import android.util.Log
import androidx.media3.common.MediaItem
import com.personal.tunog.drive.DriveClient
import com.personal.tunog.library.LibraryRepository
import com.personal.tunog.library.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlin.math.abs

/** One line; [romaji] is its romanized reading when one was found (for singing along). */
data class LyricLine(val timeMs: Long, val text: String, val romaji: String? = null)

data class Lyrics(
    val lines: List<LyricLine>,
    val synced: Boolean,
    val source: String,
    val instrumental: Boolean = false,
) {
    val hasRomaji: Boolean get() = lines.any { !it.romaji.isNullOrBlank() }
}

/** How romaji is shown: not at all, under each line, or instead of the original. */
enum class RomajiMode { Off, Under, Only }

/** One search result. LRCLIB results carry their lyrics; NetEase ones are fetched on demand. */
data class LyricsHit(
    val source: String,
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationSec: Int,
    /** true/false when known up front (LRCLIB), null when it's only known after fetching. */
    val synced: Boolean?,
    val raw: String?,
    /** Romanized lyrics (LRC), when the source has them. */
    val romaji: String? = null,
)

/**
 * Lyrics for a song, from (in order): a .lrc file next to it on Drive, the LYRICS tag in a
 * FLAC file, then LRCLIB (free, community-run), then NetEase Cloud Music (strong on Asian
 * songs; an unofficial interface, so it may stop working). Results — including "none
 * found" — are cached. Lyrics can also be searched by hand, pasted, and nudged in time.
 */
class LyricsRepository(
    private val context: Context,
    private val drive: DriveClient,
    private val library: LibraryRepository,
) {
    private val dir = File(context.filesDir, "lyrics").apply { mkdirs() }
    private val offsets = context.getSharedPreferences("lyrics_offsets", Context.MODE_PRIVATE)

    /** Bumped whenever lyrics or timing change by hand, so the lyrics panel reloads. */
    private val _changes = kotlinx.coroutines.flow.MutableStateFlow(0)
    val changes: kotlinx.coroutines.flow.StateFlow<Int> = _changes

    // ---- by hand: search, use, paste, timing ----

    /** Keyword suggestions for the search box, from the plainest to the full title. */
    fun suggestions(item: MediaItem): List<String> {
        val md = item.mediaMetadata
        val title = md.title?.toString().orEmpty()
        val artist = md.artist?.toString().orEmpty()
        val clean = cleanYouTubeTitle(title)
        val out = LinkedHashSet<String>()
        val dash = clean.indexOf(" - ")
        if (dash > 0) {
            val left = clean.substring(0, dash).trim()
            val right = clean.substring(dash + 3).trim()
            out += right                       // "How To Save A Life"
            out += "$left $right"              // "The Fray How To Save A Life"
            out += left
        }
        out += clean
        if (artist.isNotBlank() && !clean.contains(artist, ignoreCase = true)) out += "$artist $clean"
        out += title                            // exactly as titled (e.g. the YouTube title)
        return out.filter { it.isNotBlank() }
    }

    /**
     * Searches LRCLIB and NetEase for [query]; versions whose length matches the song come
     * first. With [romajiOnly], only versions that come with romaji (NetEase) are kept.
     */
    suspend fun search(query: String, durationSec: Long, romajiOnly: Boolean = false): List<LyricsHit> = withContext(Dispatchers.IO) {
        val a = async {
            if (romajiOnly) emptyList()
            else runCatching { lrclibSearch(query) }.onFailure { Log.w(TAG, "LRCLIB search", it) }.getOrDefault(emptyList())
        }
        val b = async { runCatching { neteaseSearch(query) }.onFailure { Log.w(TAG, "NetEase search", it) }.getOrDefault(emptyList()) }
        var all = (a.await() + b.await()).distinctBy { it.source + ":" + it.id }
        fun off(h: LyricsHit) = if (durationSec > 0 && h.durationSec > 0) abs(h.durationSec - durationSec) else 9999L
        all = all.sortedWith(compareBy<LyricsHit>({ if (off(it) <= 3) 0 else 1 }, { if (it.synced == false) 1 else 0 }, { off(it) }))
        if (romajiOnly) {
            // look inside the best few to see which have a romaji version
            all.take(10).map { h ->
                async {
                    val (lrc, roma) = runCatching { neteaseLyricFull(h.id) }.getOrDefault(null to null)
                    if (roma == null) null else h.copy(raw = lrc, romaji = roma, synced = lrc?.let { timeTag.containsMatchIn(it) })
                }
            }.mapNotNull { it.await() }
        } else all
    }

    /** The lyrics of a search result (fetching it for NetEase), with romaji when there is one. */
    suspend fun fetch(hit: LyricsHit): Lyrics? = withContext(Dispatchers.IO) {
        val (raw, roma) = resolve(hit) ?: return@withContext null
        if (raw == INSTRUMENTAL) Lyrics(emptyList(), false, hit.source, instrumental = true)
        else parse(raw, hit.source)?.let { merge(it, roma) }
    }

    /** Use a search result for this song from now on (its romaji too, if it has one). */
    suspend fun use(item: MediaItem, hit: LyricsHit): Boolean = withContext(Dispatchers.IO) {
        val (raw, roma) = resolve(hit) ?: return@withContext false
        store(item, hit.source, raw, roma)
        true
    }

    private fun resolve(hit: LyricsHit): Pair<String, String?>? {
        if (hit.raw != null) return hit.raw to hit.romaji
        val (lrc, roma) = runCatching { neteaseLyricFull(hit.id) }.getOrDefault(null to null)
        return lrc?.let { it to roma }
    }

    /** Use lyrics the user pasted (plain or LRC). */
    suspend fun paste(item: MediaItem, text: String): Boolean = withContext(Dispatchers.IO) {
        if (parse(text, "Pasted") == null) return@withContext false
        store(item, "Pasted", text, null)
        true
    }

    /** Forget this song's lyrics, so the next look-up searches afresh. */
    suspend fun clear(item: MediaItem) = withContext(Dispatchers.IO) {
        cacheFile(item).delete()
        romajiFile(item).delete()
        _changes.value++
    }

    // ---- romaji ----

    var romajiMode: RomajiMode
        get() = runCatching { RomajiMode.valueOf(offsets.getString("_romaji_mode", null) ?: "Under") }.getOrDefault(RomajiMode.Under)
        set(v) { offsets.edit().putString("_romaji_mode", v.name).apply(); _changes.value++ }

    /** Whether immersion mode shows the lyrics as subtitles under the player. */
    var immersionSubtitles: Boolean
        get() = offsets.getBoolean("_immersion_subs", false)
        set(v) { offsets.edit().putBoolean("_immersion_subs", v).apply() }

    /**
     * Looks for a romaji version of this song (NetEase has them for many Japanese songs) and
     * keeps it alongside the lyrics already chosen. Only versions as long as the song count.
     */
    suspend fun findRomaji(item: MediaItem, durationMs: Long): Boolean = withContext(Dispatchers.IO) {
        val durationSec = durationMs / 1000
        for (q in suggestions(item).take(4)) {
            val hits = runCatching { neteaseSearch(q) }.getOrDefault(emptyList())
                .filter { durationSec <= 0 || abs(it.durationSec - durationSec) <= 4 }
                .take(5)
            for (h in hits) {
                val roma = runCatching { neteaseLyricFull(h.id).second }.getOrNull() ?: continue
                romajiFile(item).writeText(roma)
                _changes.value++
                return@withContext true
            }
        }
        false
    }

    /** Pair each line with the romaji line sung at the same moment. */
    private fun merge(l: Lyrics, roma: String?): Lyrics {
        if (roma.isNullOrBlank()) return l
        val r = parse(roma, "")?.lines?.filter { it.text.isNotBlank() } ?: return l
        if (!l.synced) {
            // plain lyrics: pair line by line when the counts agree
            val text = l.lines.filter { it.text.isNotBlank() }
            if (text.size != r.size) return l
            var k = 0
            return l.copy(lines = l.lines.map { if (it.text.isBlank()) it else it.copy(romaji = r[k++].text) })
        }
        return l.copy(lines = l.lines.map { line ->
            if (line.text.isBlank()) line
            else r.minByOrNull { abs(it.timeMs - line.timeMs) }
                ?.takeIf { abs(it.timeMs - line.timeMs) <= 1500 }
                ?.let { line.copy(romaji = it.text) } ?: line
        })
    }

    // ---- save as a file ----

    /**
     * Saves the song's lyrics as an .lrc file in Download/Phoenix Vinyl/Lyrics (plus a
     * "(romaji).lrc" when there is one), named after the song. Returns the folder shown to the user.
     */
    suspend fun export(item: MediaItem): String? = withContext(Dispatchers.IO) {
        val stored = cacheFile(item).takeIf { it.exists() }?.readText() ?: return@withContext null
        if (stored.startsWith(NONE)) return@withContext null
        val raw = stored.substringAfter('\n').takeIf { it != INSTRUMENTAL } ?: return@withContext null
        val md = item.mediaMetadata
        val name = listOfNotNull(md.artist?.toString()?.takeIf { it.isNotBlank() }, md.title?.toString())
            .joinToString(" - ").replace(Regex("""[\\/:*?"<>|]"""), "_").take(120).ifBlank { "lyrics" }
        val header = buildString {
            md.title?.let { append("[ti:$it]\n") }
            md.artist?.let { append("[ar:$it]\n") }
            md.albumTitle?.let { append("[al:$it]\n") }
            val off = offset(item)
            if (off != 0L) append("[offset:${-off}]\n") // LRC offset: positive = earlier
        }
        writeDownload("$name.lrc", header + raw)
        romajiFile(item).takeIf { it.exists() }?.let { writeDownload("$name (romaji).lrc", header + it.readText()) }
        "Download/Phoenix Vinyl/Lyrics"
    }

    private fun writeDownload(fileName: String, text: String) {
        val resolver = context.contentResolver
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(android.provider.MediaStore.Downloads.RELATIVE_PATH, "Download/Phoenix Vinyl/Lyrics")
        }
        val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw java.io.IOException("Couldn't create $fileName")
        resolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
    }

    /** How far synced lyrics are shifted for this song, in ms (positive = lyrics later). */
    fun offset(item: MediaItem): Long = offsets.getLong(item.mediaId, 0L)

    fun nudge(item: MediaItem, deltaMs: Long) {
        offsets.edit().putLong(item.mediaId, offset(item) + deltaMs).apply()
        _changes.value++
    }

    private fun store(item: MediaItem, source: String, raw: String, romaji: String?) {
        cacheFile(item).writeText(source + "\n" + raw)
        if (romaji != null) romajiFile(item).writeText(romaji) else romajiFile(item).delete()
        offsets.edit().remove(item.mediaId).apply()
        _changes.value++
    }

    private fun cacheFile(item: MediaItem) = File(dir, md5(item.mediaId) + ".txt")
    private fun romajiFile(item: MediaItem) = File(dir, md5(item.mediaId) + ".roma.lrc")

    /** Adds the stored romaji, if any, to lyrics read from the cache. */
    private fun withRomaji(item: MediaItem, l: Lyrics?): Lyrics? {
        if (l == null) return null
        val f = romajiFile(item)
        return if (f.exists()) merge(l, f.readText()) else l
    }

    suspend fun load(item: MediaItem): Lyrics? = withContext(Dispatchers.IO) {
        val f = cacheFile(item)
        if (f.exists()) {
            val text = f.readText()
            if (text.startsWith(NONE)) {
                if (System.currentTimeMillis() - f.lastModified() < RETRY_NONE_MS) return@withContext null
            } else {
                return@withContext withRomaji(item, decode(text))
            }
        }
        val found = runCatching { find(item) }.onFailure { Log.w(TAG, "lyrics lookup failed", it) }
        val result = found.getOrNull()
        when {
            result != null -> f.writeText(result.first + "\n" + result.second)
            found.isSuccess -> f.writeText(NONE) // looked everywhere: remember for a few days
        }
        withRomaji(item, result?.let { decode(it.first + "\n" + it.second) })
    }

    /** (source, raw text) where raw text is LRC or plain lyrics. */
    private fun find(item: MediaItem): Pair<String, String>? {
        val md = item.mediaMetadata
        var title = md.title?.toString() ?: return null
        var artist = md.artist?.toString() ?: ""
        val album = md.albumTitle?.toString()
        val durationSec = (md.durationMs ?: 0L) / 1000

        if (item.mediaId.startsWith("drive:")) {
            val track = library.tracks.value.find { it.id == item.mediaId.removePrefix("drive:") }
            if (track != null) {
                sidecar(track)?.let { return "Lyrics file" to it }
                if (track.format == "FLAC") flacLyrics(track.id)?.let { return "Embedded tags" to it }
            }
        } else if (item.mediaId.startsWith("yt:")) {
            // "残響散歌 - Zankyosanka" (title - romanized title) and "Artist - Title" both occur,
            // so try each reading until LRCLIB knows one.
            val clean = cleanYouTubeTitle(title)
            val candidates = LinkedHashSet<Pair<String, String>>()
            candidates += clean to artist
            val dash = clean.indexOf(" - ")
            if (dash > 0) {
                val left = clean.substring(0, dash).trim()
                val right = clean.substring(dash + 3).trim()
                candidates += left to artist
                candidates += right to artist
                candidates += right to left
            }
            for ((t, a) in candidates) {
                lrclib(t, a, null, durationSec)?.let { return "LRCLIB" to it }
            }
            for ((t, a) in candidates) {
                neteaseBest("$a $t".trim(), durationSec)?.let { return "NetEase" to it }
            }
            return null
        }
        lrclib(title, artist, album, durationSec)?.let { return "LRCLIB" to it }
        return neteaseBest("$artist $title".trim(), durationSec)?.let { "NetEase" to it }
    }

    // ---- LRCLIB keyword search ----

    private fun lrclibSearch(query: String): List<LyricsHit> {
        val body = httpGet("$LRCLIB/search?q=${enc(query)}") ?: return emptyList()
        val arr = JSONArray(body)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val raw = pick(o) ?: return@mapNotNull null
            LyricsHit(
                source = "LRCLIB", id = o.optString("id"),
                title = o.optString("trackName"), artist = o.optString("artistName"),
                album = o.optString("albumName").takeIf { it.isNotBlank() && it != "null" },
                durationSec = o.optDouble("duration", 0.0).toInt(),
                synced = raw != INSTRUMENTAL && timeTag.containsMatchIn(raw), raw = raw,
            )
        }
    }

    // ---- NetEase Cloud Music (unofficial web interface) ----

    private fun neteaseSearch(query: String): List<LyricsHit> {
        val form = "s=${enc(query)}&type=1&limit=15&offset=0"
        val body = httpPost("$NETEASE/cloudsearch/pc", form) ?: return emptyList()
        val songs = JSONObject(body).optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()
        return (0 until songs.length()).map { i ->
            val s = songs.getJSONObject(i)
            val artists = s.optJSONArray("ar")
            LyricsHit(
                source = "NetEase", id = s.optLong("id").toString(), title = s.optString("name"),
                artist = (0 until (artists?.length() ?: 0)).joinToString(", ") { artists!!.getJSONObject(it).optString("name") },
                album = s.optJSONObject("al")?.optString("name"),
                durationSec = (s.optLong("dt") / 1000).toInt(), synced = null, raw = null,
            )
        }
    }

    private fun neteaseLyric(id: String): String? = neteaseLyricFull(id).first

    /** (lyrics, romaji) for a NetEase song; either may be missing. */
    private fun neteaseLyricFull(id: String): Pair<String?, String?> {
        val body = httpGet("$NETEASE/song/lyric?id=$id&lv=1&tv=-1&rv=-1", netease = true) ?: return null to null
        val o = JSONObject(body)
        if (o.optBoolean("pureMusic")) return INSTRUMENTAL to null
        // drop the credit lines NetEase puts first ("作词 : …", "作曲 : …") and "[by:…]" tags
        fun clean(s: String?) = s.orEmpty().lineSequence()
            .filterNot { creditLine.containsMatchIn(it) || metaTag.matches(it.trim()) }
            .joinToString("\n").takeIf { it.isNotBlank() && parse(it, "NetEase") != null }
        val lrc = clean(o.optJSONObject("lrc")?.optString("lyric"))
        val roma = clean(o.optJSONObject("romalrc")?.optString("lyric"))?.let(::joinRomaji)
        return lrc to roma
    }

    /**
     * NetEase spaces romaji by syllable ("ta da so de ni sa ku"). Join each syllable run into
     * words where a particle or the next word clearly starts, keeping it readable while singing.
     * (Kept simple: only obvious single-letter/vowel fragments are glued to the previous one.)
     */
    private fun joinRomaji(lrc: String): String = lrc.lineSequence().joinToString("\n") { line ->
        val m = Regex("""^((?:\[[\d:.]+])+)(.*)$""").find(line) ?: return@joinToString line
        val (stamps, words) = m.destructured
        val parts = words.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val out = StringBuilder()
        for (p in parts) {
            // "n" and doubled consonants ("tt") belong to the syllable before them
            if (out.isNotEmpty() && (p == "n" || p.matches(Regex("[kstpc]")))) out.append(p) else {
                if (out.isNotEmpty()) out.append(' ')
                out.append(p)
            }
        }
        stamps + out.toString()
    }

    /** NetEase result for automatic look-ups: only one whose length matches the song. */
    private fun neteaseBest(query: String, durationSec: Long): String? {
        if (durationSec <= 0) return null
        val hit = runCatching { neteaseSearch(query) }.getOrDefault(emptyList())
            .firstOrNull { abs(it.durationSec - durationSec) <= 3 } ?: return null
        return runCatching { neteaseLyric(hit.id) }.getOrNull()
    }

    private fun sidecar(t: Track): String? {
        val id = library.lrcFileFor(t) ?: return null
        return runCatching { String(drive.download(id, 512 * 1024), Charsets.UTF_8).removePrefix("﻿") }.getOrNull()
    }

    // ---- FLAC: walk metadata blocks to the VORBIS_COMMENT block and read LYRICS ----

    private fun flacLyrics(fileId: String): String? {
        var bufStart = 0L
        var buf = drive.downloadRange(fileId, 0, 64 * 1024)
        fun read(pos: Long, len: Int): ByteArray {
            if (pos >= bufStart && pos + len <= bufStart + buf.size) {
                val off = (pos - bufStart).toInt()
                return buf.copyOfRange(off, off + len)
            }
            bufStart = pos
            buf = drive.downloadRange(fileId, pos, maxOf(len, 16 * 1024))
            if (buf.size < len) throw IllegalStateException("short read")
            return buf.copyOfRange(0, len)
        }
        if (buf.size < 4 || String(buf, 0, 4, Charsets.US_ASCII) != "fLaC") return null
        var pos = 4L
        repeat(128) {
            val h = read(pos, 4)
            val last = (h[0].toInt() and 0x80) != 0
            val type = h[0].toInt() and 0x7f
            val len = ((h[1].toInt() and 0xff) shl 16) or ((h[2].toInt() and 0xff) shl 8) or (h[3].toInt() and 0xff)
            if (type == 4) return vorbisLyrics(read(pos + 4, len))
            pos += 4 + len
            if (last) return null
        }
        return null
    }

    private fun vorbisLyrics(b: ByteArray): String? {
        var p = 0
        fun u32(): Int = (b[p].toInt() and 0xff or ((b[p + 1].toInt() and 0xff) shl 8) or
            ((b[p + 2].toInt() and 0xff) shl 16) or ((b[p + 3].toInt() and 0xff) shl 24)).also { p += 4 }
        p += u32() // vendor string
        val n = u32()
        val found = HashMap<String, String>()
        repeat(n) {
            if (p + 4 > b.size) return@repeat
            val len = u32()
            if (len < 0 || p + len > b.size) return@repeat
            val s = String(b, p, len, Charsets.UTF_8)
            p += len
            val eq = s.indexOf('=')
            if (eq > 0) {
                val k = s.substring(0, eq).uppercase()
                if (k == "LYRICS" || k == "UNSYNCEDLYRICS" || k == "SYNCEDLYRICS") found[k] = s.substring(eq + 1)
            }
        }
        return found.values.firstOrNull { timeTag.containsMatchIn(it) } ?: found.values.firstOrNull { it.isNotBlank() }
    }

    // ---- LRCLIB ----

    private fun lrclib(title: String, artist: String, album: String?, durationSec: Long): String? {
        val exact = buildString {
            append("$LRCLIB/get?track_name=").append(enc(title)).append("&artist_name=").append(enc(artist))
            if (!album.isNullOrBlank()) append("&album_name=").append(enc(album))
            if (durationSec > 0) append("&duration=").append(durationSec)
        }
        httpGet(exact)?.let { pick(JSONObject(it))?.let { l -> return l } }

        val search = httpGet("$LRCLIB/search?track_name=${enc(title)}&artist_name=${enc(artist)}") ?: return null
        val arr = JSONArray(search)
        val candidates = (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { durationSec <= 0 || it.optDouble("duration", 0.0) <= 0 || abs(it.optDouble("duration") - durationSec) <= 4 }
        val best = candidates.firstOrNull { !it.isNull("syncedLyrics") } ?: candidates.firstOrNull()
        return best?.let(::pick)
    }

    private fun pick(o: JSONObject): String? = when {
        o.optBoolean("instrumental") -> INSTRUMENTAL
        !o.isNull("syncedLyrics") && o.optString("syncedLyrics").isNotBlank() -> o.getString("syncedLyrics")
        !o.isNull("plainLyrics") && o.optString("plainLyrics").isNotBlank() -> o.getString("plainLyrics")
        else -> null
    }

    private fun httpGet(url: String, netease: Boolean = false): String? = http(url, null, netease)

    private fun httpPost(url: String, form: String): String? = http(url, form, netease = true)

    private fun http(url: String, form: String?, netease: Boolean): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        if (netease) {
            // NetEase's web interface answers browser-like requests from its own site
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36")
            c.setRequestProperty("Referer", "https://music.163.com/")
            c.setRequestProperty("Cookie", "appver=2.0.2")
        } else {
            c.setRequestProperty("User-Agent", "PhoenixVinyl/0.1 (personal music player)")
        }
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        try {
            if (form != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                c.outputStream.use { it.write(form.toByteArray()) }
            }
            val code = c.responseCode
            if (code == 404) return null
            if (code !in 200..299) throw java.io.IOException("HTTP $code from ${URL(url).host}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    // ---- parsing ----

    private fun decode(stored: String): Lyrics? {
        val source = stored.substringBefore('\n')
        val raw = stored.substringAfter('\n')
        if (raw == INSTRUMENTAL) return Lyrics(emptyList(), false, source, instrumental = true)
        return parse(raw, source)
    }

    fun parse(raw: String, source: String): Lyrics? {
        val timed = ArrayList<LyricLine>()
        val plain = ArrayList<String>()
        raw.lineSequence().forEach { line ->
            val stamps = timeTag.findAll(line).toList()
            if (stamps.isEmpty()) {
                if (!metaTag.matches(line.trim())) plain += line.trimEnd()
                return@forEach
            }
            val text = line.substring(stamps.last().range.last + 1).replace(wordTag, "").trim()
            stamps.forEach { m ->
                val (mm, ss, frac) = m.destructured
                val ms = mm.toLong() * 60_000 + ss.toLong() * 1000 +
                    (frac.padEnd(3, '0').take(3).toLongOrNull() ?: 0)
                timed += LyricLine(ms, text)
            }
        }
        if (timed.isNotEmpty()) return Lyrics(timed.sortedBy { it.timeMs }, true, source)
        val lines = plain.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
        return if (lines.isEmpty()) null else Lyrics(lines.map { LyricLine(-1, it) }, false, source)
    }

    private fun cleanYouTubeTitle(t: String): String =
        t.replace(Regex("[(\\[][^)\\]]*(official|video|audio|lyric|visuali[sz]er|mv|m/v|hd|4k|remaster)[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ").trim()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun md5(s: String) = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        private const val TAG = "Lyrics"
        private const val LRCLIB = "https://lrclib.net/api"
        private const val NETEASE = "https://music.163.com/api"
        private val creditLine = Regex("""^\s*\[[\d:.]+]\s*(作词|作曲|编曲|制作人|混音|母带|和声|吉他|贝斯|鼓|弦乐|录音|监制|出品|发行|词|曲|Lyrics|Composer|Arranger|Producer)\s*[:：]""")
        private const val NONE = "\u0000none"
        private const val INSTRUMENTAL = "\u0000instrumental"
        private const val RETRY_NONE_MS = 3L * 24 * 3600 * 1000
        private val timeTag = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
        private val wordTag = Regex("<\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?>")
        private val metaTag = Regex("^\\[[a-zA-Z#]+:.*]$")
    }
}

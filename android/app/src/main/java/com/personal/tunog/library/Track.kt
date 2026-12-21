package com.personal.tunog.library

import android.net.Uri
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.personal.tunog.drive.DriveFile
import org.json.JSONObject
import java.io.File
import java.util.Locale

const val EXTRA_HLS = "hls"
const val EXTRA_RATE = "sr"
const val EXTRA_BITS = "bits"
const val EXTRA_FORMAT = "fmt"

data class Track(
    val id: String,
    val fileName: String,
    val size: Long,
    val modified: String,
    val folder: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String?,
    val trackNo: Int,
    val discNo: Int,
    val year: Int,
    val durationMs: Long,
    val sampleRate: Int,
    val bits: Int,
    val artPath: String?,
    val enriched: Boolean,
    /** Set by a tag edit to join songs from different folders into one album. */
    val group: String? = null,
) {
    /** Album folder, with a trailing "CD 1" / "Disc2" folder folded into its parent. */
    val albumFolder: String
        get() {
            val parts = folder.split('/').filter { it.isNotBlank() }
            return if (parts.size > 1 && discFolder.matches(parts.last())) parts.dropLast(1).joinToString("/") else folder
        }

    /**
     * One album = same album title in the same folder. Soundtracks often have no album-artist
     * tag and a different performer per track, so grouping by artist would split them apart.
     */
    val albumKey: String get() = group?.let { "group\u0000$it" } ?: "$albumFolder\u0000${album.lowercase()}"
    val format: String get() = fileName.substringAfterLast('.', "").uppercase(Locale.ROOT)
    val quality: String get() = qualityLabel(format, bits, sampleRate)

    fun toMediaItem(): MediaItem {
        val uri = if (LocalLibrary.isLocal(id)) LocalLibrary.uriOf(id) else Uri.parse("gdrive:$id")
        return MediaItem.Builder()
            .setMediaId("drive:$id")
            .setUri(uri)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setAlbumArtist(albumArtist)
                    .setTrackNumber(trackNo.takeIf { it > 0 })
                    .setDiscNumber(discNo.takeIf { it > 0 })
                    .setDurationMs(durationMs.takeIf { it > 0 })
                    .setArtworkUri(artPath?.let { Uri.fromFile(File(it)) })
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .setExtras(bundleOf(EXTRA_RATE to sampleRate, EXTRA_BITS to bits, EXTRA_FORMAT to format))
                    .build()
            )
            .build()
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("fn", fileName); put("sz", size); put("mod", modified); put("dir", folder)
        put("t", title); put("ar", artist); put("al", album); putOpt("aa", albumArtist)
        put("tn", trackNo); put("dn", discNo); put("y", year); put("d", durationMs)
        put("sr", sampleRate); put("b", bits); putOpt("art", artPath); put("e", enriched)
    }

    companion object {
        private val leadingNumber = Regex("^(\\d{1,3})[\\s._-]+(.+)$")
        private val discFolder = Regex("^(cd|disc|disk)\\s*\\d+.*$", RegexOption.IGNORE_CASE)

        fun fromJson(o: JSONObject) = Track(
            id = o.getString("id"),
            fileName = o.optString("fn"),
            size = o.optLong("sz"),
            modified = o.optString("mod"),
            folder = o.optString("dir"),
            title = o.optString("t"),
            artist = o.optString("ar"),
            album = o.optString("al"),
            albumArtist = o.optString("aa").ifEmpty { null },
            trackNo = o.optInt("tn"),
            discNo = o.optInt("dn"),
            year = o.optInt("y"),
            durationMs = o.optLong("d"),
            sampleRate = o.optInt("sr"),
            bits = o.optInt("b"),
            artPath = o.optString("art").ifEmpty { null },
            enriched = o.optBoolean("e"),
        )

        /** First guess from the Drive path (Artist/Album/01 Title.flac) until tags are read. */
        fun fromFile(f: DriveFile, folder: String): Track {
            val parts = folder.split('/').filter { it.isNotBlank() }
            val base = f.name.substringBeforeLast('.')
            val m = leadingNumber.find(base)
            return Track(
                id = f.id,
                fileName = f.name,
                size = f.size,
                modified = f.modified,
                folder = folder,
                title = m?.groupValues?.get(2) ?: base,
                artist = if (parts.size >= 2) parts[parts.size - 2] else "Unknown artist",
                album = parts.lastOrNull() ?: "Unknown album",
                albumArtist = null,
                trackNo = m?.groupValues?.get(1)?.toIntOrNull() ?: 0,
                discNo = 0,
                year = 0,
                durationMs = 0,
                sampleRate = 0,
                bits = 0,
                artPath = null,
                enriched = false,
            )
        }
    }
}

data class Album(
    val key: String,
    val title: String,
    val artist: String,
    val year: Int,
    val artPath: String?,
    val tracks: List<Track>,
)

fun List<Track>.albums(): List<Album> =
    groupBy { it.albumKey }.map { (key, ts) ->
        val sorted = ts.sortedWith(compareBy<Track>({ it.discNo }, { it.trackNo }, { it.title.lowercase() }))
        val first = sorted.first()
        val folderParts = first.albumFolder.split('/').filter { it.isNotBlank() }
        val title = if (isPlaceholder(first.album)) folderParts.lastOrNull() ?: first.album else first.album
        Album(key, title, albumArtistOf(ts, folderParts), ts.maxOf { it.year }, ts.firstNotNullOfOrNull { it.artPath }, sorted)
    }.sortedBy { it.title.lowercase() }

/** Tag values that mean "nobody filled this in". */
private fun isPlaceholder(s: String?): Boolean {
    val v = s?.trim()?.lowercase() ?: return true
    return v.isEmpty() || v == "va" || "various" in v || "unknown" in v || "ヴァリアス" in v || "オムニバス" in v
}

/**
 * Who an album is "by": its album-artist tag if it's a real name, else the one artist on every
 * track, else the series folder it sits in ("Last Exile/[2003] OST 1" -> "Last Exile").
 */
private fun albumArtistOf(tracks: List<Track>, folderParts: List<String>): String {
    tracks.mapNotNull { it.albumArtist }.filterNot(::isPlaceholder)
        .groupingBy { it }.eachCount().maxByOrNull { it.value }?.let { return it.key }
    val artists = tracks.map { it.artist }.filterNot(::isPlaceholder).distinct()
    if (artists.size == 1) return artists.single()
    return if (folderParts.size >= 2) folderParts.first() else "Various Artists"
}

fun qualityLabel(format: String, bits: Int, sampleRate: Int): String = buildString {
    append(format.ifEmpty { "?" })
    if (bits > 0) append(" · ").append(bits).append("-bit")
    if (sampleRate > 0) append(" · ").append(rateLabel(sampleRate))
}

fun rateLabel(sampleRate: Int): String {
    val k = sampleRate / 1000.0
    return if (k % 1.0 == 0.0) "${k.toInt()} kHz" else String.format(Locale.ROOT, "%.1f kHz", k)
}

fun durationLabel(ms: Long): String {
    if (ms <= 0) return "–:––"
    val s = ms / 1000
    val h = s / 3600
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, (s / 60) % 60, s % 60)
    else String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
}

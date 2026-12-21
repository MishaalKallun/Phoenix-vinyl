package com.personal.tunog.library

import kotlin.math.abs
import kotlin.random.Random

/**
 * Playlists made on the fly from the library and your listening history.
 * [lastPlayed] maps "drive:<id>" to when it was last heard; [plays] to how often.
 */
object Mixes {
    private const val DAY = 24L * 3600 * 1000

    /** Newest files in Drive first. */
    fun recentlyAdded(tracks: List<Track>, n: Int = 100): List<Track> =
        tracks.sortedByDescending { it.modified }.take(n)

    /** Songs you haven't heard in a month (or ever), shuffled. */
    fun notPlayedInAWhile(tracks: List<Track>, lastPlayed: Map<String, Long>, n: Int = 60): List<Track> {
        val cutoff = System.currentTimeMillis() - 30 * DAY
        return tracks.filter { (lastPlayed["drive:${it.id}"] ?: 0L) < cutoff }.shuffled().take(n)
    }

    /** Your most played songs. */
    fun mostPlayed(tracks: Map<String, Track>, plays: Map<String, Int>, n: Int = 50): List<Track> =
        plays.entries.sortedByDescending { it.value }.mapNotNull { tracks[it.key.removePrefix("drive:")] }.take(n)

    fun randomAlbum(albums: List<Album>): Album? = albums.filter { it.tracks.size >= 3 }.randomOrNull() ?: albums.randomOrNull()

    /**
     * "Song radio": the seed, then a flowing mix of songs like it from your library: the same
     * artist, the same album artist or artist folder, and music from around the same years,
     * leaning towards what you play often and away from what you just heard.
     */
    fun songRadio(seed: Track, tracks: List<Track>, lastPlayed: Map<String, Long>, plays: Map<String, Int>, n: Int = 40): List<Track> {
        val now = System.currentTimeMillis()
        val seedArtist = seed.artist.lowercase()
        val seedAlbumArtist = (seed.albumArtist ?: seed.artist).lowercase()
        val seedTop = seed.folder.substringBefore('/').lowercase()
        fun score(t: Track): Double {
            if (t.id == seed.id) return Double.NEGATIVE_INFINITY
            var s = 0.0
            val artist = t.artist.lowercase()
            if (artist == seedArtist) s += 4
            else if (artist.contains(seedArtist) || seedArtist.contains(artist)) s += 2.5 // features, "A & B"
            if ((t.albumArtist ?: t.artist).lowercase() == seedAlbumArtist) s += 2
            if (t.folder.substringBefore('/').lowercase() == seedTop) s += 2
            if (seed.year > 0 && t.year > 0) s += (3 - abs(seed.year - t.year) / 2.0).coerceAtLeast(0.0)
            s += minOf(plays["drive:${t.id}"] ?: 0, 10) * 0.15 // favourites a little more often
            val last = lastPlayed["drive:${t.id}"]
            if (last != null && now - last < 2 * DAY) s -= 3 // just heard it
            return s + Random.nextDouble(0.0, 1.5) // keep each radio different
        }
        val picked = tracks.map { it to score(it) }.filter { it.second > 1.5 }.sortedByDescending { it.second }.map { it.first }.take(n)
        // don't let one album run on: interleave by album
        val byAlbum = picked.groupBy { it.albumKey }.values.map { it.toMutableList() }.toMutableList()
        val mixed = ArrayList<Track>()
        while (byAlbum.isNotEmpty()) {
            val it = byAlbum.iterator()
            while (it.hasNext()) { val l = it.next(); mixed += l.removeAt(0); if (l.isEmpty()) it.remove() }
        }
        // top up with random songs when the library has little like it
        val fill = if (mixed.size < 15) tracks.filter { it.id != seed.id && it !in mixed }.shuffled().take(15 - mixed.size) else emptyList()
        return listOf(seed) + mixed + fill
    }

    /** Folders as stored on Drive: a tree from the songs' folder paths. */
    data class Folder(val path: String, val name: String, val folders: List<String>, val songs: List<Track>, val total: Int)

    fun folder(tracks: List<Track>, path: String): Folder {
        val prefix = if (path.isEmpty()) "" else "$path/"
        val inside = tracks.filter { path.isEmpty() || it.folder == path || it.folder.startsWith(prefix) }
        val subs = inside.mapNotNull { t ->
            val rest = if (path.isEmpty()) t.folder else t.folder.removePrefix(prefix)
            if (t.folder == path || rest.isEmpty()) null else prefix + rest.substringBefore('/')
        }.distinct().sortedBy { it.lowercase() }
        val songs = inside.filter { it.folder == path }.sortedWith(compareBy({ it.discNo }, { it.trackNo }, { it.fileName.lowercase() }))
        return Folder(path, path.substringAfterLast('/').ifEmpty { "Music" }, subs, songs, inside.size)
    }
}

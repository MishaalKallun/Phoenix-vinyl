package com.personal.tunog.library

/** How the Albums, Artists and Songs tabs are ordered. "Alphabetical" ones get the A–Z scroller. */
enum class AlbumSort(val label: String, val alphabetical: Boolean) {
    Title("Title A–Z", true),
    Artist("Artist A–Z", true),
    Year("Year, newest first", false),
    Added("Recently added", false),
    Played("Most played", false),
}

enum class SongSort(val label: String, val alphabetical: Boolean) {
    Title("Title A–Z", true),
    Artist("Artist A–Z", true),
    Album("Album A–Z", true),
    Added("Recently added", false),
    Played("Most played", false),
    Longest("Longest first", false),
}

enum class ArtistSort(val label: String, val alphabetical: Boolean) {
    Name("Name A–Z", true),
    Songs("Most songs", false),
    Played("Most played", false),
}

private fun lc(s: String) = s.trim().lowercase()

/** [plays] maps "drive:<id>" to how often the song was heard. */
fun List<Album>.sortedAs(sort: AlbumSort, plays: Map<String, Int>): List<Album> = when (sort) {
    AlbumSort.Title -> sortedBy { lc(it.title) }
    AlbumSort.Artist -> sortedWith(compareBy({ lc(it.artist) }, { it.year }, { lc(it.title) }))
    AlbumSort.Year -> sortedWith(compareByDescending<Album> { it.year }.thenBy { lc(it.title) })
    AlbumSort.Added -> sortedByDescending { a -> a.tracks.maxOf { it.modified } }
    AlbumSort.Played -> sortedByDescending { a -> a.tracks.sumOf { plays["drive:${it.id}"] ?: 0 } }
}

/** The text the A–Z scroller files an album under. */
fun Album.letterKey(sort: AlbumSort) = if (sort == AlbumSort.Artist) artist else title

fun List<Track>.sortedAs(sort: SongSort, plays: Map<String, Int>): List<Track> = when (sort) {
    SongSort.Title -> sortedBy { lc(it.title) }
    SongSort.Artist -> sortedWith(compareBy({ lc(it.artist) }, { lc(it.album) }, { it.discNo }, { it.trackNo }))
    SongSort.Album -> sortedWith(compareBy({ lc(it.album) }, { it.discNo }, { it.trackNo }))
    SongSort.Added -> sortedByDescending { it.modified }
    SongSort.Played -> sortedWith(compareByDescending<Track> { plays["drive:${it.id}"] ?: 0 }.thenBy { lc(it.title) })
    SongSort.Longest -> sortedByDescending { it.durationMs }
}

fun Track.letterKey(sort: SongSort) = when (sort) {
    SongSort.Artist -> artist
    SongSort.Album -> album
    else -> title
}

/**
 * The A–Z scroller's section for a name: "#" for digits and symbols, A–Z, and "あ" for
 * Japanese and other scripts (which sort after Z).
 */
fun letterOf(s: String): Char {
    val c = s.trimStart().firstOrNull()?.uppercaseChar() ?: return '#'
    return when {
        c in 'A'..'Z' -> c
        c.code < 'A'.code || (c.code < 0x80 && !c.isLetter()) -> '#'
        c.isLetter() && c.code < 0x250 -> java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFD)
            .first().uppercaseChar().takeIf { it in 'A'..'Z' } ?: '#'
        else -> 'あ'
    }
}

val LETTERS: List<Char> = listOf('#') + ('A'..'Z') + listOf('あ')

/** Whole albums in random order, each album's songs in disc and track order. */
fun List<Track>.albumShuffled(): List<Track> =
    groupBy { it.albumKey }.values.shuffled()
        .flatMap { a -> a.sortedWith(compareBy<Track>({ it.discNo }, { it.trackNo }, { it.title.lowercase() })) }

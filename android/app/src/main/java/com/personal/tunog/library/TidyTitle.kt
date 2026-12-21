package com.personal.tunog.library

/**
 * Tidies song titles for display (part of the "Cleaner look"): drops upload noise such as
 * "(Lyrics)" or "[Official Video]", and for YouTube videos titled "Artist - Song" shows
 * the song as the title and the artist instead of the channel that uploaded it.
 * Only what's shown changes; the stored titles stay as they are.
 */
object TidyTitle {
    @Volatile var enabled = false

    private val NOISE = Regex(
        "\\s*[(\\[【]\\s*(" +
            "official\\s+(music\\s+)?(video|audio|lyric\\s+video|visualizer|mv)|" +
            "(lyric|lyrics)(\\s+video)?|with\\s+lyrics|audio|video|visualizer|" +
            "hd|hq|4k|mv|m/v|full\\s+(song|version)" +
            ")\\s*[)\\]】]",
        RegexOption.IGNORE_CASE,
    )
    private val CHANNEL = Regex("\\s*-\\s*topic$|vevo$", RegexOption.IGNORE_CASE)

    /** Title and artist to show. */
    fun of(title: String, artist: String, youtube: Boolean): Pair<String, String> {
        if (!enabled) return title to artist
        var t = NOISE.replace(title, "").trim()
        var a = CHANNEL.replace(artist, "").trim()
        // Split "Artist - Song" for YouTube videos, and for files ripped from them (their
        // titles carried noise like "(Lyrics)"); a real " - " in a song title stays.
        if (youtube || t != title.trim()) {
            val dash = t.indexOf(" - ").takeIf { it > 0 } ?: t.indexOf(" – ").takeIf { it > 0 }
            if (dash != null) {
                val who = t.substring(0, dash).trim()
                val song = t.substring(dash + 3).trim()
                if (who.isNotEmpty() && song.isNotEmpty()) { t = song; a = who }
            }
        }
        return t.ifEmpty { title } to a.ifEmpty { artist }
    }
}

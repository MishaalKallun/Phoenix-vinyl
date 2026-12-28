package com.personal.tunog.riding

import androidx.media3.common.MediaItem
import com.personal.tunog.TunogApp
import com.personal.tunog.library.RomajiIndex
import com.personal.tunog.library.Track
import com.personal.tunog.library.albums
import com.personal.tunog.playlist.PlaylistRepository
import java.text.Normalizer

/** Something said in driving mode. */
sealed interface RideCommand {
    data object Pause : RideCommand
    data object Resume : RideCommand
    data object Next : RideCommand
    data object Previous : RideCommand
    data object Louder : RideCommand
    data object Quieter : RideCommand
    data object WhatsPlaying : RideCommand
    data object StopRoute : RideCommand
    /** Start noting down the way. */
    data object Record : RideCommand
    /** Stop, and keep it; null when no name was said. */
    data class SaveRoute(val name: String?) : RideCommand
    data class FollowRoute(val name: String) : RideCommand
    data class Navigate(val place: String) : RideCommand
    /** "play X" / "shuffle X"; [kind] when the words said which sort of thing X is, [youtube] when they said to look there. */
    data class Play(val what: String, val shuffle: Boolean, val kind: Kind?, val youtube: Boolean = false) : RideCommand
    data class Unknown(val heard: String) : RideCommand

    enum class Kind { Playlist, Album, Artist, Song }
}

object RideCommands {

    fun norm(s: String) = RideMatch.norm(s)

    val LIKED = setOf("liked", "liked songs", "my likes", "likes", "favorites", "favourites", "my favorites", "my favourites", "my liked songs", "liked videos", "my liked videos")

    private val navWords = listOf("navigate to", "take me to", "directions to", "drive to", "ride to", "route to", "go to", "navigate")
    private val stopRoute = listOf("stop navigation", "cancel navigation", "end navigation", "stop the route", "cancel route", "cancel the route", "end route", "stop route", "stop navigating")

    private val routeWords = listOf("navigation", "navigating", "route", "directions", "guidance", "gps")
    private val endWords = listOf("stop", "cancel", "end", "finish", "quit", "exit", "clear", "close", "done", "turn off", "remove", "forget")

    /** "finish the navigation", "I'm done with the route", "turn off directions"... */
    private fun isStopRoute(s: String): Boolean {
        val words = " $s "
        return routeWords.any { words.contains(" $it ") } &&
            endWords.any { words.contains(" $it ") }
    }

    private val record = Regex("(?:(?:start|begin) )?record(?:ing)?(?: (?:this|the|a|my|new|route|ride|trip|way))*")
    private val save = Regex("(?:stop|end|finish|save)(?: (?:the|this|my|it|recording|route|ride|trip|and|save))*(?: (?:as|called|named|call it)(?: (.+))?)?")
    private val follow = Regex("(?:(?:follow|take|ride|use|load|trace|retrace|start)(?: on| along| me on)? (?:my |the |saved )*|my (?:saved )?)(.+)")

    /** "record this route", "save it as office", "follow my office route". */
    private fun ownRoute(s: String): RideCommand? {
        if (record.matches(s)) return RideCommand.Record
        val words = s.split(' ')
        if ("recording" in words || "save" in words) save.matchEntire(s)?.let { return RideCommand.SaveRoute(it.groupValues[1].ifBlank { null }) }
        if ("route" !in words || navWords.any { s.startsWith("$it ") }) return null
        val name = follow.matchEntire(s)?.groupValues?.get(1)?.split(' ')?.filter { it != "route" }?.joinToString(" ") ?: return null
        return name.replace(Regex("^(?:(?:to|for|called|named|the|my) )+"), "").takeIf { it.isNotBlank() && it !in setOf("to", "the", "my") }?.let { RideCommand.FollowRoute(it) }
    }

    /** Works out the command from what was heard (the recogniser's best guess first). */
    fun parse(heard: List<String>): RideCommand =
        heard.asSequence().map { parse(it) }.firstOrNull { it !is RideCommand.Unknown } ?: RideCommand.Unknown(heard.firstOrNull() ?: "")

    private val onYouTube = Regex("(?<![^ ])(?:(?:on|from|in|off|using) )?you ?tube(?: music)?(?![^ ])")
    private val playWords = listOf("can you play", "i want to listen to", "i want to hear", "shuffle", "play", "put on", "listen to", "start", "search for", "look for", "search")

    private fun parse(said: String): RideCommand {
        val first = norm(said)
        val s = first.removePrefix("hey ").removePrefix("ok ").removePrefix("please ").trim()
        ownRoute(s)?.let { return it }
        when {
            stopRoute.any { s.startsWith(it) } || isStopRoute(s) ||
                s in setOf("end", "finish", "finished", "arrived", "i m here", "im here", "we re here", "i ve arrived", "i have arrived", "we ve arrived") -> return RideCommand.StopRoute
            s in setOf("pause", "stop", "stop the music", "stop music", "pause music", "pause the music", "be quiet", "silence") -> return RideCommand.Pause
            s in setOf("play", "resume", "continue", "keep playing", "unpause", "play music", "resume music") -> return RideCommand.Resume
            s in setOf("next", "skip", "next song", "skip song", "skip this", "skip this song", "next track") -> return RideCommand.Next
            s in setOf("previous", "back", "go back", "previous song", "last song", "previous track", "play that again", "again") -> return RideCommand.Previous
            s.startsWith("louder") || s.startsWith("volume up") || s.startsWith("turn it up") || s == "turn up" -> return RideCommand.Louder
            s.startsWith("quieter") || s.startsWith("volume down") || s.startsWith("turn it down") || s == "turn down" || s == "softer" -> return RideCommand.Quieter
            s.startsWith("what s playing") || s.startsWith("whats playing") || s.startsWith("what is playing") ||
                s.startsWith("what song") || s.startsWith("who is this") || s.startsWith("who s this") -> return RideCommand.WhatsPlaying
        }
        navWords.firstOrNull { s.startsWith("$it ") }?.let { w ->
            return RideCommand.Navigate(s.removePrefix(w).trim().removePrefix("the ").trim())
        }
        val youtube = onYouTube.containsMatchIn(s)
        val said2 = if (youtube) s.replace(onYouTube, " ").replace(Regex(" +"), " ").trim() else s
        val shuffle = said2.startsWith("shuffle") || said2.contains(" shuffled") || said2.endsWith(" on shuffle") || said2.endsWith(" shuffle")
        var rest = said2
        for (w in playWords) if (rest.startsWith("$w ")) { rest = rest.removePrefix(w).trim(); break }
        if (rest == said2 && !shuffle && !youtube) return RideCommand.Unknown(said)
        // "search YouTube for X"
        if (youtube) rest = rest.removePrefix("for ")
        rest = rest.removeSuffix(" on shuffle").removeSuffix(" shuffled").removeSuffix(" shuffle").removePrefix("me ").removePrefix("some ").trim()
        var kind: RideCommand.Kind? = null
        fun strip(vararg words: String, k: RideCommand.Kind) {
            for (w in words) {
                if (rest.startsWith("$w ")) { rest = rest.removePrefix(w).trim(); kind = k; return }
                if (rest.endsWith(" $w")) { rest = rest.removeSuffix(w).trim(); kind = k; return }
            }
        }
        strip("my playlist", "the playlist", "playlist", k = RideCommand.Kind.Playlist)
        if (kind == null) strip("the album", "album", k = RideCommand.Kind.Album)
        if (kind == null) strip("songs by", "music by", "anything by", "something by", "the artist", "artist", k = RideCommand.Kind.Artist)
        if (kind == null) strip("the song", "song", k = RideCommand.Kind.Song)
        if (kind != null) rest = rest.removePrefix("the ").removePrefix("my ").removePrefix("called ").removePrefix("named ").trim()
        if (rest.isBlank()) return if (shuffle) RideCommand.Play("", true, null, youtube) else RideCommand.Resume
        return RideCommand.Play(rest, shuffle, kind, youtube)
    }

    /** What to play for a "play" command, and how to say it back. */
    class Choice(val items: List<MediaItem>, val start: Int, val shuffle: Boolean, val reply: String)

    /** Something that can be asked for by name: [rank] settles ties, [make] puts it together. */
    private class Entry(val kind: RideCommand.Kind, val rank: Int, val name: RideMatch.Name, val make: (shuffle: Boolean) -> Choice?)

    /**
     * Everything in the library that has a name: playlists (smart ones too), albums, artists and
     * songs. Japanese names can also be asked for in romaji. Made once for each command, as it
     * goes through every song.
     */
    class Index(private val app: TunogApp) {
        private val tracks = app.library.tracks.value
        private val byId = tracks.associateBy { it.id }
        private val lists = app.playlists.playlists.value
        private val romaji = app.library.romaji.map.value
        private val entries = ArrayList<Entry>()

        private fun name(name: String, by: String? = null) = RideMatch.Name(name, by, romaji[name], by?.let { romaji[it] })
        private fun start(size: Int, shuffle: Boolean) = if (shuffle) (0 until size).random() else 0
        private fun verb(shuffle: Boolean) = if (shuffle) "Shuffling" else "Playing"

        init {
            lists.forEach { pl ->
                entries += Entry(RideCommand.Kind.Playlist, 0, name(pl.name)) { sh ->
                    val items = pl.entries.map { it.toMediaItem(byId) }
                    if (items.isEmpty()) null else Choice(items, start(items.size, sh), sh, "${verb(sh)} playlist ${pl.name}")
                }
            }
            app.smartLists.lists.value.forEach { sl ->
                entries += Entry(RideCommand.Kind.Playlist, 0, name(sl.name)) { sh ->
                    val liked = lists.firstOrNull { it.id == PlaylistRepository.LIKED }?.entries?.map { it.mediaId }?.toSet() ?: emptySet()
                    val songs = sl.evaluate(tracks, liked, app.history.playCounts(), app.history.lastPlayed())
                    if (songs.isEmpty()) null else Choice(songs.map(Track::toMediaItem), start(songs.size, sh), sh, "${verb(sh)} ${sl.name}")
                }
            }
            val albums = tracks.albums()
            albums.forEach { al ->
                entries += Entry(RideCommand.Kind.Album, 1, name(al.title, al.artist)) { sh ->
                    Choice(al.tracks.map(Track::toMediaItem), start(al.tracks.size, sh), sh, "${verb(sh)} ${al.title} by ${al.artist}")
                }
            }
            albums.groupBy { it.artist }.forEach { (artist, als) ->
                entries += Entry(RideCommand.Kind.Artist, 2, name(artist)) {
                    val songs = tracks.filter { t -> t.artist.equals(artist, true) || t.albumArtist.equals(artist, true) }
                        .ifEmpty { als.flatMap { it.tracks } }
                    // an artist on its own plays shuffled, like a radio of them
                    Choice(songs.map(Track::toMediaItem), songs.indices.random(), true, "Shuffling $artist")
                }
            }
            tracks.forEach { t ->
                entries += Entry(RideCommand.Kind.Song, 3, name(t.title, t.artist)) { sh ->
                    // the song, then the rest of its album
                    val album = tracks.filter { it.albumKey == t.albumKey }.sortedWith(compareBy({ it.discNo }, { it.trackNo }))
                    Choice(album.map(Track::toMediaItem), album.indexOfFirst { it.id == t.id }.coerceAtLeast(0), sh, "Playing ${t.title} by ${t.artist}")
                }
            }
        }

        /** The best fit for [cmd] and how good it is, or null when nothing is close enough. */
        fun search(cmd: RideCommand.Play): Pair<Double, () -> Choice?>? {
            // "shuffle" on its own, or "shuffle everything"
            if (cmd.what.isEmpty() || cmd.what in EVERYTHING) {
                if (tracks.isEmpty()) return null
                return 2.0 to { Choice(tracks.map { it.toMediaItem() }, tracks.indices.random(), true, "Shuffling all songs") }
            }
            if (cmd.what in LIKED) {
                val items = lists.firstOrNull { it.id == PlaylistRepository.LIKED }?.entries?.map { it.toMediaItem(byId) }.orEmpty()
                if (items.isEmpty()) return null
                return 2.0 to { Choice(items, start(items.size, cmd.shuffle), cmd.shuffle, "${verb(cmd.shuffle)} liked songs") }
            }
            val q = RideMatch.Query(cmd.what)
            // on a tie, a playlist before an album before an artist before a song
            return entries.filter { cmd.kind == null || cmd.kind == it.kind }
                .map { RideMatch.score(q, it.name) to it }.filter { it.first >= RideMatch.ENOUGH }
                .sortedWith(compareByDescending<Pair<Double, Entry>> { it.first }.thenBy { it.second.rank })
                .firstOrNull()?.let { (s, e) -> s to { e.make(cmd.shuffle) } }
        }
    }

    private val EVERYTHING = setOf("everything", "all", "all songs", "my music", "all my music", "anything", "something", "music", "my library", "library")
}

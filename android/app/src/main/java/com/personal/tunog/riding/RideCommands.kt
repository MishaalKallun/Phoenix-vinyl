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
    data class Navigate(val place: String) : RideCommand
    /** "play X" / "shuffle X"; [kind] when the words said which sort of thing X is. */
    data class Play(val what: String, val shuffle: Boolean, val kind: Kind?) : RideCommand
    data class Unknown(val heard: String) : RideCommand

    enum class Kind { Playlist, Album, Artist, Song }
}

object RideCommands {

    private val marks = Regex("\\p{Mn}+")
    fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(marks, "")
        .lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()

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

    /** Works out the command from what was heard (the recogniser's best guess first). */
    fun parse(heard: List<String>): RideCommand {
        val first = norm(heard.firstOrNull() ?: return RideCommand.Unknown(""))
        val s = first.removePrefix("hey ").removePrefix("ok ").removePrefix("please ").trim()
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
        val shuffle = s.startsWith("shuffle") || s.contains(" shuffled") || s.endsWith(" on shuffle") || s.endsWith(" shuffle")
        var rest = s
        for (w in listOf("shuffle", "play", "put on", "listen to", "start")) if (rest.startsWith("$w ")) { rest = rest.removePrefix(w).trim(); break }
        if (rest == s && !shuffle) return RideCommand.Unknown(heard.first())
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
        rest = rest.removePrefix("the ").trim()
        if (rest.isBlank()) return if (shuffle) RideCommand.Play("", true, null) else RideCommand.Resume
        return RideCommand.Play(rest, shuffle, kind)
    }

    /** What to play for a "play" command, and how to say it back. */
    class Choice(val items: List<MediaItem>, val start: Int, val shuffle: Boolean, val reply: String)

    /**
     * Finds the best match in the library: playlists (Liked songs and smart playlists too),
     * albums, artists and songs. Japanese names also match their romaji.
     */
    fun resolve(app: TunogApp, cmd: RideCommand.Play): Choice? {
        val tracks = app.library.tracks.value
        val byId = tracks.associateBy { it.id }
        val lists = app.playlists.playlists.value
        val romaji = app.library.romaji.map.value
        val verb = if (cmd.shuffle) "Shuffling" else "Playing"

        // "shuffle" on its own, or "shuffle everything"
        val q = norm(cmd.what)
        if (q.isEmpty() || q in setOf("everything", "all", "all songs", "my music", "all my music", "anything", "something", "music", "my library", "library")) {
            if (tracks.isEmpty()) return null
            return Choice(tracks.map { it.toMediaItem() }, (tracks.indices).random(), true, "Shuffling all songs")
        }
        if (q in setOf("liked", "liked songs", "my likes", "likes", "favorites", "favourites", "my favorites", "my favourites", "my liked songs")) {
            val liked = lists.firstOrNull { it.id == PlaylistRepository.LIKED } ?: return null
            val items = liked.entries.map { it.toMediaItem(byId) }
            if (items.isEmpty()) return null
            return Choice(items, if (cmd.shuffle) items.indices.random() else 0, cmd.shuffle, "$verb liked songs")
        }

        val words = q.split(' ')
        val folded = words.map { RomajiIndex.fold(it) }
        fun hay(vararg fields: String?): Pair<String, String> {
            val all = fields.filterNotNull()
            val h = norm((all + all.mapNotNull { romaji[it] }).joinToString(" "))
            return h to RomajiIndex.fold(h)
        }
        /** 0..1: how well the words fit, with a bonus for a near-exact name. */
        fun score(name: String, h: Pair<String, String>): Double {
            val hit = words.indices.count { i -> words[i] in h.first || folded[i] in h.second }
            if (hit == 0) return 0.0
            var sc = hit.toDouble() / words.size
            val n = norm(name)
            if (n == q || RomajiIndex.fold(n) == RomajiIndex.fold(q) || romaji[name]?.let { norm(it) == q } == true) sc += 1.0
            else if (n.startsWith(q)) sc += 0.4
            return sc
        }

        data class Hit(val score: Double, val rank: Int, val make: () -> Choice?)
        val hits = ArrayList<Hit>()
        fun allowed(k: RideCommand.Kind) = cmd.kind == null || cmd.kind == k

        if (allowed(RideCommand.Kind.Playlist)) {
            lists.forEach { pl ->
                val sc = score(pl.name, hay(pl.name))
                if (sc > 0) hits += Hit(sc, 0) {
                    val items = pl.entries.map { it.toMediaItem(byId) }
                    if (items.isEmpty()) null else Choice(items, if (cmd.shuffle) items.indices.random() else 0, cmd.shuffle, "$verb playlist ${pl.name}")
                }
            }
            val liked = lists.firstOrNull { it.id == PlaylistRepository.LIKED }?.entries?.map { it.mediaId }?.toSet() ?: emptySet()
            app.smartLists.lists.value.forEach { sl ->
                val sc = score(sl.name, hay(sl.name))
                if (sc > 0) hits += Hit(sc, 0) {
                    val songs = sl.evaluate(tracks, liked, app.history.playCounts(), app.history.lastPlayed())
                    if (songs.isEmpty()) null else Choice(songs.map(Track::toMediaItem), if (cmd.shuffle) songs.indices.random() else 0, cmd.shuffle, "$verb ${sl.name}")
                }
            }
        }
        val albums = if (allowed(RideCommand.Kind.Album) || allowed(RideCommand.Kind.Artist)) tracks.albums() else emptyList()
        if (allowed(RideCommand.Kind.Album)) albums.forEach { al ->
            val sc = score(al.title, hay(al.title))
            if (sc > 0) hits += Hit(sc, 1) {
                Choice(al.tracks.map(Track::toMediaItem), if (cmd.shuffle) al.tracks.indices.random() else 0, cmd.shuffle, "$verb ${al.title} by ${al.artist}")
            }
        }
        if (allowed(RideCommand.Kind.Artist)) albums.groupBy { it.artist }.forEach { (artist, als) ->
            val sc = score(artist, hay(artist))
            if (sc > 0) hits += Hit(sc, 2) {
                val songs = tracks.filter { t -> t.artist.equals(artist, true) || t.albumArtist.equals(artist, true) }
                    .ifEmpty { als.flatMap { it.tracks } }
                // an artist on its own plays shuffled, like a radio of them
                Choice(songs.map(Track::toMediaItem), songs.indices.random(), true, "Shuffling $artist")
            }
        }
        if (allowed(RideCommand.Kind.Song)) tracks.forEach { t ->
            val sc = score(t.title, hay(t.title, t.artist))
            if (sc > 0) hits += Hit(sc, 3) {
                // the song, then the rest of its album
                val album = tracks.filter { it.albumKey == t.albumKey }.sortedWith(compareBy({ it.discNo }, { it.trackNo }))
                Choice(album.map(Track::toMediaItem), album.indexOfFirst { it.id == t.id }.coerceAtLeast(0), cmd.shuffle, "Playing ${t.title} by ${t.artist}")
            }
        }
        // the best fit; on a tie, a playlist before an album before an artist before a song
        return hits.filter { it.score >= 0.99 }
            .sortedWith(compareByDescending<Hit> { it.score }.thenBy { it.rank })
            .firstNotNullOfOrNull { it.make() }
    }
}

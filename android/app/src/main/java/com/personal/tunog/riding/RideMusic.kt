package com.personal.tunog.riding

import android.util.Log
import com.personal.tunog.TunogApp
import com.personal.tunog.youtube.YtItem
import com.personal.tunog.youtube.YtPlaylist
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Finds the music asked for by voice: first in the library and its playlists, then among the
 * YouTube account's playlists, and last by searching YouTube for the song.
 */
class RideMusic(private val app: TunogApp, private val scope: CoroutineScope) {

    sealed interface Result {
        /** [more] is the YouTube video to carry on from, when only one song was found. */
        class Found(val choice: RideCommands.Choice, val more: String? = null) : Result
        class Nothing(val why: String) : Result
    }

    private var lists: List<YtPlaylist>? = null
    private var loading: Deferred<List<YtPlaylist>>? = null

    /** Gets the names of the YouTube playlists ready, so the first command needn't wait for them. */
    fun prepare() {
        if (lists != null || loading?.isActive == true || !app.ytAuth.connected.value) return
        loading = online { app.ytAccount.playlists() }
    }

    private suspend fun playlists(): List<YtPlaylist> {
        lists?.let { return it }
        prepare()
        return withTimeoutOrNull(6_000) { attempt { loading?.await() } }?.also { lists = it } ?: emptyList()
    }

    /** [heard]: the recogniser's guesses, best first. [onYouTube] is called when it has to look there. */
    suspend fun find(heard: List<String>, onYouTube: () -> Unit): Result {
        val wanted = heard.map { RideCommands.parse(listOf(it)) }.filterIsInstance<RideCommand.Play>().distinct()
        val first = wanted.firstOrNull() ?: return Result.Nothing("Sorry, I didn't understand that")

        // every guess is tried; a later one has to fit clearly better to win
        val own = withContext(Dispatchers.Default) {
            if (wanted.all { it.youtube }) return@withContext null
            val index = RideCommands.Index(app)
            wanted.withIndex().filter { !it.value.youtube }
                .mapNotNull { (i, w) -> index.search(w)?.let { (s, make) -> (s - i * GUESS) to make } }
                .maxByOrNull { it.first }
        }
        val playlist = if (own != null && own.first >= 1.2) null else {
            val names = if (wanted.any { it.kind == null || it.kind == RideCommand.Kind.Playlist }) playlists() else emptyList()
            wanted.withIndex().filter { it.value.kind == null || it.value.kind == RideCommand.Kind.Playlist }
                .flatMap { (i, w) ->
                    val what = if (w.youtube && w.what in RideCommands.LIKED) "liked videos" else w.what
                    val q = RideMatch.Query(what)
                    names.map { Triple(RideMatch.score(q, RideMatch.Name(it.title)) - i * GUESS, it, w.shuffle) }
                }
                .filter { it.first >= RideMatch.ENOUGH }.maxByOrNull { it.first }
        }
        if (own != null && (playlist == null || own.first >= playlist.first)) own.second()?.let { return Result.Found(it) }

        if (playlist != null) {
            val (_, pl, shuffle) = playlist
            onYouTube()
            val items = withTimeoutOrNull(20_000) { attempt { online { app.ytAccount.items(pl.id, limit = MAX_SONGS) }.await() } }
                ?: return Result.Nothing("I couldn't load ${pl.title} from YouTube")
            if (items.isEmpty()) return Result.Nothing("${pl.title} is empty")
            return Result.Found(
                RideCommands.Choice(
                    items.map { it.toMediaItem() }, if (shuffle) items.indices.random() else 0, shuffle,
                    "${if (shuffle) "Shuffling" else "Playing"} ${pl.title} from YouTube",
                )
            )
        }

        when (first.kind) {
            RideCommand.Kind.Playlist -> return Result.Nothing("I couldn't find a playlist called ${first.what}")
            RideCommand.Kind.Album -> return Result.Nothing("I couldn't find the album ${first.what} in your library")
            else -> {}
        }
        if (first.what.isBlank()) return Result.Nothing("I couldn't find that in your music")
        onYouTube()
        val found = withTimeoutOrNull(15_000) { attempt { online { app.youtube.searchSongs(first.what) }.await() } }
            ?: return Result.Nothing("${first.what} isn't in your library, and I couldn't reach YouTube")
        if (found.isEmpty()) return Result.Nothing("I couldn't find ${first.what}")

        // just an artist: a shuffle of theirs
        val q = RideMatch.Query(first.what)
        val theirs = found.filter { RideMatch.score(q, RideMatch.Name(it.channel)) >= 1.0 }
        if (theirs.size >= 3 || (first.kind == RideCommand.Kind.Artist && theirs.isNotEmpty())) return Result.Found(
            RideCommands.Choice(theirs.map { it.toMediaItem() }, theirs.indices.random(), true, "Shuffling ${theirs.first().channel} from YouTube")
        )
        val song = pick(first.what, found)
        return Result.Found(
            RideCommands.Choice(listOf(song.toMediaItem()), 0, first.shuffle, "Playing ${song.title} by ${song.channel} from YouTube"),
            more = song.id,
        )
    }

    /** Songs to carry on with after [id], so the music doesn't stop after one. */
    suspend fun after(id: String): List<YtItem> =
        (withTimeoutOrNull(30_000) { attempt { online { app.youtube.related(id) }.await() } } ?: emptyList())
            .filter { it.id != id && it.durationSec in 60..720 }.distinctBy { it.id }.take(20)

    /** The network calls can't be interrupted, so they run apart and are left behind when they take too long. */
    private fun <T> online(what: () -> T): Deferred<T> =
        CoroutineScope(scope.coroutineContext + kotlinx.coroutines.SupervisorJob(scope.coroutineContext[kotlinx.coroutines.Job])).async(Dispatchers.IO) { what() }

    private suspend fun <T> attempt(what: suspend () -> T): T? = try {
        what()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("RideMusic", "YouTube failed", e)
        null
    }

    companion object {
        private const val GUESS = 0.03
        private const val MAX_SONGS = 300
        private val versions = listOf("live", "cover", "karaoke", "remix", "instrumental", "sped up", "slowed", "nightcore", "tribute")

        /** YouTube's own order is mostly right; this only avoids versions nobody asked for. */
        fun pick(asked: String, found: List<YtItem>): YtItem {
            val a = " ${RideMatch.norm(asked)} "
            val q = RideMatch.Query(asked)
            return found.take(6).withIndex().maxByOrNull { (i, it) ->
                val t = " ${RideMatch.norm(it.title)} "
                val odd = versions.any { v -> " $v " in t && " $v " !in a }
                RideMatch.score(q, RideMatch.Name(it.title, it.channel)) - i * 0.05 - if (odd) 0.6 else 0.0
            }!!.value
        }
    }
}

package com.personal.tunog.youtube

import android.util.Log
import com.personal.tunog.history.HistoryStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One row of the For you page: a reason ("Because you played …") and the songs it brings. */
data class YtShelf(val title: String, val subtitle: String?, val items: List<YtItem>)

/**
 * The YouTube tab's For you page, built from what you've been listening to:
 *  - for the last few YouTube songs you played, what YouTube itself suggests next;
 *  - for the artists you've played most lately (from Drive or YouTube), their songs on YouTube Music;
 *  - "Your mix" on top: a shuffle of all of that, leaving out what you've just heard.
 */
class YtForYou(
    private val history: HistoryStore,
    private val yt: YouTubeRepository,
    private val scope: CoroutineScope,
) {
    private val _shelves = MutableStateFlow<List<YtShelf>>(emptyList())
    val shelves: StateFlow<List<YtShelf>> = _shelves.asStateFlow()
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var job: Job? = null
    private var builtAt = 0L
    /** The listens the page was last built from, so it only rebuilds when they've changed. */
    private var builtFrom: List<String> = emptyList()

    /** Builds the page if it's missing or stale; [force] rebuilds it now (the refresh button). */
    fun refresh(force: Boolean = false) {
        if (job?.isActive == true) return
        val seeds = history.plays.value.take(40).map { it.entry.mediaId }
        val fresh = System.currentTimeMillis() - builtAt < STALE_MS && seeds.take(5) == builtFrom.take(5)
        if (!force && _shelves.value.isNotEmpty() && fresh) return
        job = scope.launch(Dispatchers.IO) {
            _loading.value = true
            _error.value = null
            try {
                val built = build()
                _shelves.value = built
                builtAt = System.currentTimeMillis()
                builtFrom = seeds
            } catch (e: Exception) {
                Log.w(TAG, "for you failed", e)
                _error.value = "Couldn't load recommendations: ${e.message ?: e}"
            } finally {
                _loading.value = false
            }
        }
    }

    private suspend fun build(): List<YtShelf> = coroutineScope {
        val plays = history.plays.value // newest first
        val monthAgo = System.currentTimeMillis() - 30L * DAY_MS
        val recent = plays.filter { it.at >= monthAgo }.ifEmpty { plays.take(200) }

        // the last few different YouTube songs
        val ytSeeds = recent.map { it.entry }.filter { it.kind == "yt" }.distinctBy { it.id }.take(3)
        // the artists played most lately, YouTube or Drive
        val artists = recent.groupingBy { cleanArtist(it.entry.artist) }.eachCount()
            .filterKeys { it.isNotBlank() && it.lowercase() !in NOT_ARTISTS }
            .entries.sortedByDescending { it.value }.map { it.key }.take(3)

        val related = ytSeeds.map { e -> async { runCatching { YtShelf("Because you played", e.title, yt.related(e.id).take(MAX_PER_SHELF)) }.getOrNull() } }
        val byArtist = artists.map { a -> async { runCatching { YtShelf("More from", a, yt.searchSongs(a).take(MAX_PER_SHELF)) }.getOrNull() } }
        val shelves = (related + byArtist).awaitAll().filterNotNull().filter { it.items.isNotEmpty() }
        if (shelves.isEmpty()) return@coroutineScope emptyList()

        // Your mix: a few from each shelf in turn, minus what was played in the last week
        val weekAgo = System.currentTimeMillis() - 7L * DAY_MS
        val justHeard = plays.filter { it.at >= weekAgo && it.entry.kind == "yt" }.mapTo(HashSet()) { it.entry.id }
        val mix = ArrayList<YtItem>()
        val seen = HashSet<String>()
        for (round in 0 until MAX_PER_SHELF) {
            for (s in shelves) {
                val item = s.items.getOrNull(round) ?: continue
                if (item.id !in justHeard && seen.add(item.id)) mix += item
            }
            if (mix.size >= MIX_SIZE) break
        }
        listOfNotNull(mix.takeIf { it.size >= 4 }?.let { YtShelf("Your mix", "From what you've been playing", it.take(MIX_SIZE)) }) + shelves
    }

    companion object {
        private const val TAG = "YtForYou"
        private const val DAY_MS = 24L * 3600 * 1000
        private const val STALE_MS = 45L * 60 * 1000
        private const val MAX_PER_SHELF = 15
        private const val MIX_SIZE = 25
        private val NOT_ARTISTS = setOf("various artists", "unknown artist", "unknown", "va")

        /**
         * The main artist out of a tag: "A feat. B", "A, B", "A、B (CV. …)" and " - Topic"
         * channel names become just "A", which searches far better.
         */
        fun cleanArtist(raw: String): String {
            var a = raw.removeSuffix(" - Topic").trim()
            a = a.split("、", ",", ";", " / ", " feat.", " feat ", " ft.", " x ", " × ", " & ").first().trim()
            a = a.replace(Regex("\\s*[(（][^)）]*[)）]\\s*"), " ").trim()
            return a.take(40)
        }
    }
}

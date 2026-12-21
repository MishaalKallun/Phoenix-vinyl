package com.personal.tunog.ui

import androidx.compose.material3.DropdownMenuItem

import androidx.compose.material.icons.rounded.Edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import com.personal.tunog.app
import com.personal.tunog.library.Album
import com.personal.tunog.library.LibraryRepository
import com.personal.tunog.library.Track
import com.personal.tunog.library.albums
import com.personal.tunog.library.durationLabel
import com.personal.tunog.playlist.Playlist
import com.personal.tunog.library.AlbumSort
import com.personal.tunog.library.ArtistSort
import com.personal.tunog.library.SongSort
import com.personal.tunog.library.letterKey
import com.personal.tunog.library.sortedAs
import com.personal.tunog.library.albumShuffled
import kotlinx.coroutines.async
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.automirrored.rounded.Sort
import kotlinx.coroutines.launch
import java.text.Normalizer
private sealed interface LibDest {
    data class AlbumD(val key: String) : LibDest
    data class ArtistD(val name: String) : LibDest
    data class PlaylistD(val id: String) : LibDest
    data class SmartD(val id: String) : LibDest
    data object Downloaded : LibDest
    data class FolderD(val path: String) : LibDest
    data object Stats : LibDest
}

@Composable
fun LibraryScreen(player: PlayerUi?, onOpenSettings: () -> Unit) {
    val app = LocalContext.current.app
    val tracks by app.library.tracks.collectAsStateWithLifecycle()
    val status by app.library.status.collectAsStateWithLifecycle()
    val connected by app.driveAuth.connected.collectAsStateWithLifecycle()
    val playlists by app.playlists.playlists.collectAsStateWithLifecycle()
    val pins by app.offline.pins.collectAsStateWithLifecycle()
    val smart by app.smartLists.lists.collectAsStateWithLifecycle()
    val stack = remember { mutableStateListOf<LibDest>() }
    val albums = remember(tracks) { tracks.albums() }
    val byId = remember(tracks) { tracks.associateBy { it.id } }
    val back = { stack.removeAt(stack.lastIndex); Unit }

    BackHandler(enabled = stack.isNotEmpty()) { back() }

    if (tracks.isEmpty() && playlists.isEmpty() && pins.isEmpty()) {
        EmptyLibrary(connected, status, onOpenSettings)
        return
    }

    Column(Modifier.fillMaxSize()) {
        StatusBanner(status)
        when (val d = stack.lastOrNull()) {
            null -> LibraryHome(
                albums, tracks, playlists, player, connected, status, onOpenSettings,
                onAlbum = { stack.add(LibDest.AlbumD(it.key)) },
                onArtist = { stack.add(LibDest.ArtistD(it)) },
                onPlaylist = { stack.add(LibDest.PlaylistD(it)) },
                onSmart = { stack.add(LibDest.SmartD(it)) },
                onDownloaded = { stack.add(LibDest.Downloaded) },
                onFolders = { stack.add(LibDest.FolderD("")) },
                onStats = { stack.add(LibDest.Stats) },
            )
            is LibDest.FolderD -> FolderScreen(d.path, tracks, player, onOpen = { stack.add(LibDest.FolderD(it)) }, onBack = back)
            LibDest.Stats -> StatsScreen(tracks, player, onBack = back)
            is LibDest.AlbumD -> albums.find { it.key == d.key }?.let { AlbumScreen(it, player, onBack = back) } ?: back()
            is LibDest.ArtistD -> ArtistScreen(
                d.name,
                albums.filter { it.artist == d.name },
                onBack = back,
                onAlbum = { stack.add(LibDest.AlbumD(it.key)) },
            )
            is LibDest.PlaylistD -> playlists.find { it.id == d.id }?.let { PlaylistScreen(it, byId, player, onBack = back) } ?: back()
            LibDest.Downloaded -> DownloadedScreen(byId, player, onBack = back)
            is LibDest.SmartD -> smart.find { it.id == d.id }?.let { SmartListScreen(it, tracks, player, onBack = back) } ?: back()
        }
    }
}

@Composable
private fun EmptyLibrary(connected: Boolean, status: LibraryRepository.Status, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SpinningMedium(null, status.scanning, 160.dp)
        Spacer(Modifier.height(28.dp))
        if (status.scanning) {
            Text("Scanning Google Drive…", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text("${status.foldersScanned} folders · ${status.filesFound} songs found")
        } else {
            Text("Your library is empty", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                if (connected) "Choose your music folder in Settings to scan it." else "Connect Google Drive in Settings to load your music.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            status.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(16.dp))
            Button(onClick = onOpenSettings) { Text("Open Settings") }
        }
    }
}

@Composable
private fun StatusBanner(s: LibraryRepository.Status) {
    if (!s.scanning && !s.enriching) return
    Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                if (s.scanning) "Scanning Drive… ${s.foldersScanned} folders, ${s.filesFound} songs"
                else "Reading tags and covers… ${s.enriched} / ${s.toEnrich}",
                style = MaterialTheme.typography.labelMedium,
            )
            Spacer(Modifier.height(4.dp))
            if (s.enriching && s.toEnrich > 0) LinearProgressIndicator(progress = { s.enriched.toFloat() / s.toEnrich }, modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LibraryHome(
    albums: List<Album>,
    tracks: List<Track>,
    playlists: List<Playlist>,
    player: PlayerUi?,
    connected: Boolean,
    status: LibraryRepository.Status,
    onOpenSettings: () -> Unit,
    onAlbum: (Album) -> Unit,
    onArtist: (String) -> Unit,
    onPlaylist: (String) -> Unit,
    onSmart: (String) -> Unit,
    onDownloaded: () -> Unit,
    onFolders: () -> Unit,
    onStats: () -> Unit,
) {
    val app = LocalContext.current.app
    PrewarmSearch(albums, tracks, playlists)
    // 0 For you · 1 Albums · 2 Artists · 3 Songs · 4 Playlists (Albums opens first)
    var tab by rememberSaveable { mutableIntStateOf(1) }
    var query by rememberSaveable { mutableStateOf("") }
    var crate by rememberSaveable { mutableStateOf(app.prefs.albumsAsCrate) }

    // sort orders, remembered between visits
    var albumSort by remember { mutableStateOf(runCatching { AlbumSort.valueOf(app.prefs.albumSort) }.getOrDefault(AlbumSort.Title)) }
    var songSort by remember { mutableStateOf(runCatching { SongSort.valueOf(app.prefs.songSort) }.getOrDefault(SongSort.Title)) }
    var artistSort by remember { mutableStateOf(runCatching { ArtistSort.valueOf(app.prefs.artistSort) }.getOrDefault(ArtistSort.Name)) }
    val history by app.history.plays.collectAsStateWithLifecycle()
    val plays = remember(history) { app.history.playCounts() }
    val sortedAlbums = remember(albums, albumSort, plays) { albums.sortedAs(albumSort, plays) }
    val sortedSongs = remember(tracks, songSort, plays) { tracks.sortedAs(songSort, plays) }
    val sortMenu: @Composable (anchor: @Composable (open: () -> Unit) -> Unit) -> Unit = { anchor ->
        SortMenu(
            tab, albumSort, songSort, artistSort,
            onAlbum = { albumSort = it; app.prefs.albumSort = it.name },
            onSong = { songSort = it; app.prefs.songSort = it.name },
            onArtist = { artistSort = it; app.prefs.artistSort = it.name },
            anchor = anchor,
        )
    }
    val albumsView: @Composable () -> Unit = {
        if (crate) AlbumRack(
            sortedAlbums, onOpen = onAlbum,
            onPlay = { a -> player?.playList(a.tracks.map { it.toMediaItem() }, 0) },
            modifier = Modifier.fillMaxSize().padding(top = 8.dp),
            rewind = false,
        ) else AlbumGrid(sortedAlbums, onAlbum, letters = if (albumSort.alphabetical) { a -> a.letterKey(albumSort) } else null)
    }

    // The desktop player gets its own media-library window: LCD search box, beveled tabs, song tables.
    if (com.personal.tunog.ui.theme.LocalLook.current.style == com.personal.tunog.ui.theme.PlayerStyle.Retro) {
        RetroLibraryHome(
            albums, tracks, playlists, player, query, { query = it }, tab, { tab = it }, crate,
            onToggleCrate = { crate = !crate; app.prefs.albumsAsCrate = crate },
            sortedSongs = sortedSongs,
            songLetters = if (songSort.alphabetical) { t -> t.letterKey(songSort) } else null,
            sortMenu = sortMenu,
            emptyLibrary = { EmptyLibrary(connected, status, onOpenSettings) },
            forYou = { ForYouTab(tracks, albums, player, onPlaylist, onFolders, onStats) },
            albumsView = albumsView,
            artistsView = { ArtistList(albums, onArtist, artistSort, plays) },
            playlistsView = { PlaylistList(playlists, tracks, onPlaylist, onSmart, onDownloaded) },
            onAlbum = onAlbum, onArtist = onArtist, onPlaylist = onPlaylist,
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
                placeholder = { Text("Search ${tracks.size} songs", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            if (query.isBlank() && tab in 1..3) sortMenu { open ->
                IconButton(onClick = open) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort") }
            }
            if (query.isBlank() && tab == 1) {
                IconButton(onClick = { crate = !crate; app.prefs.albumsAsCrate = crate }) {
                    Icon(if (crate) Icons.Rounded.GridView else Icons.Rounded.Album, if (crate) "Show as grid" else "Show as rack")
                }
            }
        }
        if (query.isNotBlank()) {
            SearchResults(query, albums, tracks, playlists, player, onAlbum, onArtist, onPlaylist)
            return@Column
        }
        val clean = com.personal.tunog.ui.theme.LocalLook.current.clean
        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
            listOf("For you", "Albums", "Artists", "Songs", "Playlists").forEachIndexed { i, label ->
                // Cleaner look: the open tab in full text colour, the rest muted; only the
                // underline carries the accent.
                if (clean) Tab(
                    selected = tab == i, onClick = { tab = i }, text = { Text(label) },
                    selectedContentColor = MaterialTheme.colorScheme.onSurface,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ) else Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) })
            }
        }
        if (tab < 4 && tracks.isEmpty()) {
            EmptyLibrary(connected, status, onOpenSettings)
            return@Column
        }
        when (tab) {
            0 -> ForYouTab(tracks, albums, player, onPlaylist, onFolders, onStats)
            1 -> albumsView()
            2 -> ArtistList(albums, onArtist, artistSort, plays)
            3 -> SongList(sortedSongs, player, if (songSort.alphabetical) { t -> t.letterKey(songSort) } else null)
            else -> PlaylistList(playlists, tracks, onPlaylist, onSmart, onDownloaded)
        }
    }
}
// ---------- search ----------

private val marks = Regex("\\p{Mn}+")
private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(marks, "").lowercase()

/** What a search found, in every part of the library. [ready] is false until the first search finishes. */
internal class SearchHits(
    val songs: List<Track>,
    val albums: List<Album>,
    val artists: List<String>,
    val playlists: List<Playlist>,
    val ready: Boolean = true,
) {
    val isEmpty get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()
}

private val PENDING = SearchHits(emptyList(), emptyList(), emptyList(), emptyList(), ready = false)

/** One searchable thing with its text already normalized (plain and romaji-folded). */
private class SearchEntry<T>(val item: T, val hay: String, val folded: String, val sortKey: String = "")

/**
 * The library prepared for searching: every song, album, artist and playlist with its text
 * normalized once (accents stripped, romaji added for Japanese names). Building it takes a
 * moment, so it's done off the main thread and kept until the library changes.
 */
private class SearchIndex(
    val songs: List<SearchEntry<Track>>,
    val albums: List<SearchEntry<Album>>,
    val artists: List<SearchEntry<String>>,
    val playlists: List<SearchEntry<Playlist>>,
) {
    fun search(query: String): SearchHits {
        val words = norm(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return SearchHits(emptyList(), emptyList(), emptyList(), emptyList())
        // Japanese names also match their romaji, typed any common way ("zankyosanka", "zankyou sanka")
        val folded = words.map { com.personal.tunog.library.RomajiIndex.fold(it) }
        fun hit(e: SearchEntry<*>) = words.indices.all { i -> words[i] in e.hay || folded[i] in e.folded }
        val first = words.first()
        val songs = songs.filter(::hit)
            .sortedWith(compareBy({ !it.sortKey.startsWith(first) }, { it.sortKey }))
            .map { it.item }
        val direct = albums.filter(::hit).map { it.item }
        val viaSongs = songs.mapTo(HashSet()) { it.albumKey }
        val directKeys = direct.mapTo(HashSet()) { it.key }
        val crate = direct + albums.map { it.item }.filter { it.key in viaSongs && it.key !in directKeys }
        return SearchHits(songs, crate, artists.filter(::hit).map { it.item }, playlists.filter(::hit).map { it.item })
    }

    companion object {
        fun build(albums: List<Album>, tracks: List<Track>, playlists: List<Playlist>, romaji: Map<String, String>): SearchIndex {
            fun <T> entry(item: T, vararg fields: String?, sortKey: String = ""): SearchEntry<T> {
                val all = fields.filterNotNull()
                val hay = norm((all + all.mapNotNull { romaji[it] }).joinToString(" "))
                return SearchEntry(item, hay, com.personal.tunog.library.RomajiIndex.fold(hay), sortKey)
            }
            return SearchIndex(
                songs = tracks.map { entry(it, it.title, it.artist, it.album, it.albumArtist, sortKey = norm(it.title)) },
                albums = albums.map { entry(it, it.title, it.artist) },
                artists = albums.map { it.artist }.distinct().sortedBy { it.lowercase() }.map { entry(it, it) },
                playlists = playlists.map { entry(it, it.name) },
            )
        }

        // the last index built, reused while the library stays the same
        private var cached: SearchIndex? = null
        private var cachedFor: List<Any?> = emptyList()

        @Synchronized
        fun get(albums: List<Album>, tracks: List<Track>, playlists: List<Playlist>, romaji: Map<String, String>): SearchIndex {
            val key = listOf(albums, tracks, playlists, romaji)
            val c = cached
            if (c != null && cachedFor.size == 4 && cachedFor.indices.all { cachedFor[it] === key[it] }) return c
            return build(albums, tracks, playlists, romaji).also { cached = it; cachedFor = key }
        }
    }
}

/** Prepares the search index in the background, so the first letter typed is answered at once. */
@Composable
internal fun PrewarmSearch(albums: List<Album>, tracks: List<Track>, playlists: List<Playlist>) {
    val romaji by LocalContext.current.app.library.romaji.map.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(albums, tracks, playlists, romaji) {
        if (tracks.isEmpty()) return@LaunchedEffect
        kotlinx.coroutines.delay(800) // let the screen settle first
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { SearchIndex.get(albums, tracks, playlists, romaji) }
    }
}

/**
 * Searches as you type without holding up the keyboard: the work runs in the background, a
 * moment after the last key, and the previous results stay up until the new ones are ready.
 */
@Composable
internal fun rememberSearchHits(query: String, albums: List<Album>, tracks: List<Track>, playlists: List<Playlist>): SearchHits {
    val context = LocalContext.current
    val romaji by context.app.library.romaji.map.collectAsStateWithLifecycle()
    val hits by androidx.compose.runtime.produceState(PENDING, query, albums, tracks, playlists, romaji) {
        // Wait for a pause in typing: new results rebuild the rack (and replay its rewind), which
        // is too much to do between two key presses on the M500.
        if (value.ready) kotlinx.coroutines.delay(300)
        val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            SearchIndex.get(albums, tracks, playlists, romaji).search(query)
        }
        preloadCovers(context, found.albums)
        value = found
    }
    return hits
}

/**
 * Decodes the covers the new results open on before they're shown, so the rack appears with
 * its pictures ready instead of decoding them on the main thread mid-animation. Gives up after
 * a moment so a slow disk never holds the results back.
 */
private suspend fun preloadCovers(context: android.content.Context, albums: List<Album>) {
    val loader = coil.Coil.imageLoader(context)
    val paths = albums.take(12).mapNotNull { it.artPath }
    if (paths.isEmpty()) return
    kotlinx.coroutines.withTimeoutOrNull(600) {
        kotlinx.coroutines.coroutineScope {
            paths.mapIndexed { i, path ->
                this.async(kotlinx.coroutines.Dispatchers.IO) {
                    // the front albums are shown large (pulled-out case, front record); the rest as spines
                    loader.execute(coil.request.ImageRequest.Builder(context).data(path).size(if (i < 3) 600 else 160).build())
                }
            }.forEach { it.await() }
        }
    }
}

@Composable
private fun SearchResults(
    query: String,
    albums: List<Album>,
    tracks: List<Track>,
    playlists: List<Playlist>,
    player: PlayerUi?,
    onAlbum: (Album) -> Unit,
    onArtist: (String) -> Unit,
    onPlaylist: (String) -> Unit,
) {
    val hits = rememberSearchHits(query, albums, tracks, playlists)
    val songs = hits.songs
    val crateAlbums = hits.albums
    val artists = hits.artists
    val lists = hits.playlists

    if (!hits.ready) return
    if (hits.isEmpty) {
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            RecordPlaceholder(Modifier.size(96.dp))
            Spacer(Modifier.height(12.dp))
            Text("Nothing in the crates for “$query”", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize()) {
        if (crateAlbums.isNotEmpty()) item(key = "crate") {
            AlbumRack(
                crateAlbums, onOpen = onAlbum,
                onPlay = { a -> player?.playList(a.tracks.map { it.toMediaItem() }, 0) },
                modifier = Modifier.fillMaxWidth().height(400.dp),
            )
        }
        if (artists.isNotEmpty() || lists.isNotEmpty()) item(key = "chips") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(artists) { a -> AssistChip(onClick = { onArtist(a) }, label = { Text(a) }) }
                items(lists, key = { it.id }) { p -> AssistChip(onClick = { onPlaylist(p.id) }, label = { Text("♫ ${p.name}") }) }
            }
        }
        if (songs.isNotEmpty()) item(key = "songs-h") {
            Text(
                "${songs.size} song${if (songs.size == 1) "" else "s"}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
            )
        }
        itemsIndexed(songs.take(300), key = { _, t -> "s-" + t.id }) { i, t ->
            TrackRow(t, showArt = true, playing = player?.item?.mediaId == "drive:${t.id}") {
                player?.playList(songs.map { it.toMediaItem() }, i)
            }
        }
    }
}

// ---------- albums / artists / songs ----------

/** First album of the Albums grid when it was last shown, to tell a re-sort from a return visit. */
private var gridFirstKey: String? = null

@Composable
private fun AlbumGrid(
    albums: List<Album>,
    onAlbum: (Album) -> Unit,
    header: (@Composable () -> Unit)? = null,
    letters: ((Album) -> String)? = null,
) {
    // The Albums tab's grid (no header) comes back where it was left after opening an album;
    // it only goes back to the top when the list itself changes (a new sort order).
    val remembers = header == null
    val firstKey = albums.firstOrNull()?.key
    val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState(
        if (remembers && firstKey == gridFirstKey) RackMemory.gridIndex else 0,
        if (remembers && firstKey == gridFirstKey) RackMemory.gridOffset else 0,
    )
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(firstKey) {
        if (!remembers || (gridFirstKey != null && gridFirstKey != firstKey)) state.scrollToItem(0)
        if (remembers) gridFirstKey = firstKey
    }
    if (remembers) androidx.compose.runtime.LaunchedEffect(state) {
        androidx.compose.runtime.snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { (i, o) -> RackMemory.gridIndex = i; RackMemory.gridOffset = o }
    }
    Box(Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        state = state,
        contentPadding = PaddingValues(start = 12.dp, top = 12.dp, bottom = 12.dp, end = if (letters != null) 28.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        items(albums, key = { it.key }) { a ->
            Column(Modifier.clickable { onAlbum(a) }) {
                Artwork(
                    a.artPath,
                    Modifier.fillMaxWidth().aspectRatio(1f).shadow(8.dp, RoundedCornerShape(3.dp)),
                    corner = 3,
                )
                Spacer(Modifier.height(6.dp))
                Text(a.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(a.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (letters != null) {
        val keys = remember(albums) { albums.map(letters) }
        val skip = if (header != null) 1 else 0
        AlphabetScroller(keys, { i -> scope.launch { state.scrollToItem(i + skip) } }, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 8.dp))
    }
    }
}

@Composable
private fun ArtistList(albums: List<Album>, onArtist: (String) -> Unit, sort: ArtistSort = ArtistSort.Name, plays: Map<String, Int> = emptyMap()) {
    data class ArtistRow(val name: String, val albums: Int, val songs: Int, val plays: Int, val art: String?)
    val artists = remember(albums, sort, plays) {
        val rows = albums.groupBy { it.artist }.map { (name, list) ->
            ArtistRow(
                name, list.size, list.sumOf { it.tracks.size },
                list.sumOf { a -> a.tracks.sumOf { plays["drive:${it.id}"] ?: 0 } },
                list.firstNotNullOfOrNull { it.artPath },
            )
        }
        when (sort) {
            ArtistSort.Name -> rows.sortedBy { it.name.lowercase() }
            ArtistSort.Songs -> rows.sortedWith(compareByDescending<ArtistRow> { it.songs }.thenBy { it.name.lowercase() })
            ArtistSort.Played -> rows.sortedWith(compareByDescending<ArtistRow> { it.plays }.thenBy { it.name.lowercase() })
        }
    }
    val state = rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(sort) { state.scrollToItem(0) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().padding(end = if (sort.alphabetical) 20.dp else 0.dp), state = state) {
            items(artists, key = { it.name }) { r ->
                ListItem(
                    headlineContent = { Text(r.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text("${r.albums} albums · ${r.songs} songs" + if (sort == ArtistSort.Played && r.plays > 0) " · ${r.plays} plays" else "")
                    },
                    leadingContent = { Artwork(r.art, Modifier.size(48.dp), corner = 24) },
                    modifier = Modifier.clickable { onArtist(r.name) },
                )
            }
        }
        if (sort.alphabetical) {
            val keys = remember(artists) { artists.map { it.name } }
            AlphabetScroller(keys, { i -> scope.launch { state.scrollToItem(i) } }, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 8.dp))
        }
    }
}

/** All songs, in the order given; [letters] (for A–Z orders) adds the letter scroller. */
@Composable
private fun SongList(sorted: List<Track>, player: PlayerUi?, letters: ((Track) -> String)? = null) {
    val state = rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(sorted.firstOrNull()?.id, letters != null) { state.scrollToItem(0) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().padding(end = if (letters != null) 20.dp else 0.dp), state = state) {
            item {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { player?.playList(sorted.map { it.toMediaItem() }, sorted.indices.random(), shuffled = true) }) {
                        Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Shuffle all ${sorted.size}")
                    }
                    OutlinedButton(onClick = { player?.playList(sorted.albumShuffled().map { it.toMediaItem() }, 0) }) {
                        Icon(Icons.Rounded.Album, null); Spacer(Modifier.width(6.dp)); Text("Shuffle albums")
                    }
                }
            }
            itemsIndexed(sorted, key = { _, t -> t.id }) { i, t ->
                TrackRow(t, showArt = true, playing = player?.item?.mediaId == "drive:${t.id}") {
                    player?.playList(sorted.map { it.toMediaItem() }, i)
                }
            }
        }
        if (letters != null) {
            val keys = remember(sorted) { sorted.map(letters) }
            AlphabetScroller(keys, { i -> scope.launch { state.scrollToItem(i + 1) } }, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 8.dp))
        }
    }
}
@Composable
private fun ArtistScreen(name: String, albums: List<Album>, onBack: () -> Unit, onAlbum: (Album) -> Unit) {
    AlbumGrid(albums, onAlbum, header = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text(name, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    })
}

@Composable
private fun AlbumScreen(album: Album, player: PlayerUi?, onBack: () -> Unit) {
    val items = remember(album) { album.tracks.map { it.toMediaItem() } }
    var editAlbum by remember { mutableStateOf(false) }
    if (editAlbum) EditAlbumDialog(album) { editAlbum = false }
    val albumPlaying = player?.isPlaying == true &&
        album.tracks.any { player.item?.mediaId == "drive:${it.id}" }
    val total = album.tracks.sumOf { it.durationMs }
    val qualities = album.tracks.map { it.quality }.distinct()
    HeroPage(
        onBack,
        cover = { m -> AlbumHero(album.artPath, albumPlaying, album.title, album.artist, m) },
        title = album.title,
        subtitle = album.artist,
        info = listOfNotNull(
            album.year.takeIf { it > 0 }?.toString(),
            "${songs(album.tracks.size)}",
            durationLabel(total).takeIf { total > 0 },
            qualities.singleOrNull(),
        ).joinToString(" · "),
        buttons = {
            PlayRow(items, player) { dismiss ->
                DropdownMenuItem(
                    text = { Text("Edit album…") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                    onClick = { dismiss(); editAlbum = true },
                )
            }
        },
    ) { header ->
        LazyColumn(Modifier.fillMaxSize()) {
            if (header != null) item { header() }
            itemsIndexed(album.tracks, key = { _, t -> t.id }) { i, t ->
                TrackRow(t, showArt = false, playing = player?.item?.mediaId == "drive:${t.id}") {
                    player?.playList(items, i)
                }
            }
        }
    }
}

/**
 * Album and playlist pages. In portrait the header (cover, title, Play) scrolls away above
 * the songs; in landscape a phone-sized header would fill the whole screen, so it sits in a
 * column on the left with a smaller cover, and the songs scroll on the right.
 *
 * [header] gets the widest the cover may be; [songs] gets the header to put at the top of
 * its list, or null when the header is already beside it.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun HeroPage(
    onBack: () -> Unit,
    cover: @Composable (Modifier) -> Unit,
    title: String,
    subtitle: String?,
    info: String,
    buttons: @Composable () -> Unit,
    extra: @Composable () -> Unit = {},
    songs: @Composable (header: (@Composable () -> Unit)?) -> Unit,
) {
    val back: @Composable (Modifier) -> Unit = { m ->
        IconButton(onClick = onBack, modifier = m) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
    }
    // one line each; a long title or artist list scrolls sideways instead of wrapping
    val texts: @Composable () -> Unit = {
        val marquee = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000)
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, modifier = marquee)
        if (subtitle != null) Text(
            subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, modifier = marquee,
        )
        Text(info, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        extra()
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight * 1.15f) {
            val side = minOf(maxWidth * 0.43f, 440.dp)
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(side).fillMaxHeight()) {
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // the cover takes all the height the text and buttons don't need
                        androidx.compose.foundation.layout.BoxWithConstraints(
                            Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center,
                        ) {
                            // the desktop player's cover has an LCD strip under it, so it is taller than wide;
                            // keep clear of the back button in the corner
                            val strip = if (com.personal.tunog.ui.theme.LocalLook.current.style == com.personal.tunog.ui.theme.PlayerStyle.Retro) 48.dp else 0.dp
                            cover(Modifier.widthIn(max = minOf(maxWidth - 96.dp, maxHeight - strip)))
                        }
                        Spacer(Modifier.height(10.dp))
                        texts()
                        Spacer(Modifier.height(10.dp))
                        buttons()
                    }
                    back(Modifier.align(Alignment.TopStart).padding(4.dp))
                }
                Box(Modifier.weight(1f).fillMaxHeight()) { songs(null) }
            }
        } else {
            songs {
                Column {
                    back(Modifier.padding(start = 16.dp, top = 16.dp))
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        cover(Modifier.widthIn(max = 420.dp).padding(horizontal = 16.dp))
                        Spacer(Modifier.height(16.dp))
                        texts()
                        Spacer(Modifier.height(12.dp))
                        buttons()
                    }
                }
            }
        }
    }
}

/** Play · Shuffle · save offline · ⋮ — shared by albums and playlists. */
@Composable
internal fun PlayRow(items: List<MediaItem>, player: PlayerUi?, extra: @Composable (dismiss: () -> Unit) -> Unit = {}) {
    // in a narrow space (the landscape side column) Shuffle drops its label so the row fits
    androidx.compose.foundation.layout.BoxWithConstraints(contentAlignment = Alignment.Center) {
    val narrow = maxWidth < 340.dp
    Row(horizontalArrangement = Arrangement.spacedBy(if (narrow) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = { player?.playList(items, 0) }, enabled = items.isNotEmpty(),
            contentPadding = if (narrow) PaddingValues(start = 12.dp, end = 16.dp) else androidx.compose.material3.ButtonDefaults.ContentPadding,
        ) {
            Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Play")
        }
        val shuffle = { player?.playList(items, items.indices.random(), shuffled = true); Unit }
        if (narrow) androidx.compose.material3.FilledTonalIconButton(onClick = shuffle, enabled = items.isNotEmpty()) {
            Icon(Icons.Rounded.Shuffle, "Shuffle")
        } else FilledTonalButton(onClick = shuffle, enabled = items.isNotEmpty()) {
            Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Shuffle")
        }
        PinButton(items)
        MoreMenu(items = { items }, extra = extra)
    }
    }
}

@Composable
internal fun TrackRow(t: Track, showArt: Boolean, playing: Boolean, onClick: () -> Unit) {
    val accent = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val romaji = rememberRomaji(t.title)
    ListItem(
        headlineContent = {
            Column {
                Text(t.title, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (romaji != null) Text(romaji, style = MaterialTheme.typography.bodySmall, color = accent.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PinnedMark("drive:${t.id}")
                Text(
                    if (showArt) "${t.artist} · ${t.album}" else t.quality,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        leadingContent = {
            if (showArt) Artwork(t.artPath, Modifier.size(48.dp))
            else Text(if (t.trackNo > 0) t.trackNo.toString() else "–", color = accent, modifier = Modifier.width(28.dp))
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(durationLabel(t.durationMs), style = MaterialTheme.typography.labelMedium)
                MoreMenu(items = { listOf(t.toMediaItem()) })
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

// ---------- playlists ----------

@Composable
private fun PlaylistList(
    playlists: List<Playlist>,
    tracks: List<Track>,
    onPlaylist: (String) -> Unit,
    onSmart: (String) -> Unit,
    onDownloaded: () -> Unit,
) {
    val app = LocalContext.current.app
    val pins by app.offline.pins.collectAsStateWithLifecycle()
    val smart by app.smartLists.lists.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var creatingSmart by remember { mutableStateOf(false) }
    if (creatingSmart) SmartListEditor(null, tracks, onDismiss = { creatingSmart = false }) { s ->
        app.smartLists.save(s); creatingSmart = false; onSmart(s.id)
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            ListItem(
                headlineContent = { Text("New playlist") },
                leadingContent = { Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, null) } },
                modifier = Modifier.clickable { creating = true },
            )
        }
        item {
            val done = pins.values.count { it.done }
            ListItem(
                headlineContent = { Text("Saved offline") },
                supportingContent = {
                    val busy = pins.size - done
                    Text("${songs(done)} on this player" + if (busy > 0) " · $busy downloading" else "")
                },
                leadingContent = {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.DownloadDone, null, tint = MaterialTheme.colorScheme.primary)
                    }
                },
                modifier = Modifier.clickable(onClick = onDownloaded),
            )
        }
        item {
            ListItem(
                headlineContent = { Text("New smart playlist") },
                supportingContent = { Text("Fills itself from rules: liked, hi-res, not heard lately…") },
                leadingContent = { Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.AutoAwesome, null) } },
                modifier = Modifier.clickable { creatingSmart = true },
            )
        }
        if (smart.isEmpty() && tracks.isNotEmpty()) item {
            // a few ready-made ones to start from
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(com.personal.tunog.library.SmartList.starters, key = { it.name }) { s ->
                    AssistChip(onClick = { app.smartLists.save(s) }, label = { Text("+ ${s.name}") })
                }
            }
        }
        items(smart, key = { "smart-" + it.id }) { s ->
            ListItem(
                headlineContent = { Text(s.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text("Smart · ${s.summary()}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingContent = {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                    }
                },
                modifier = Modifier.clickable { onSmart(s.id) },
            )
        }
        items(playlists, key = { it.id }) { p ->
            ListItem(
                headlineContent = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text("${songs(p.entries.size)}" + if (p.youtubeId != null) " · from YouTube" else "") },
                leadingContent = { Artwork(p.art, Modifier.size(48.dp).shadow(4.dp, RoundedCornerShape(3.dp)), corner = 3) },
                modifier = Modifier.clickable { onPlaylist(p.id) },
            )
        }
        if (playlists.isEmpty()) item {
            Text(
                "Make a playlist here, or use ⋮ › Add to playlist on any song, album or YouTube result. " +
                    "Playlists can mix your Drive music and YouTube.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
    if (creating) NameDialog("New playlist", "", "Create", onDismiss = { creating = false }) { name ->
        app.playlists.create(name); creating = false
    }
}

@Composable
private fun PlaylistScreen(p: Playlist, library: Map<String, Track>, player: PlayerUi?, onBack: () -> Unit) {
    val app = LocalContext.current.app
    val items = remember(p.entries, library) { p.entries.map { it.toMediaItem(library) } }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val ytRefresh = rememberYouTubeImport()

    val playing = player?.isPlaying == true && items.any { it.mediaId == player.item?.mediaId }
    val total = p.entries.sumOf { it.durationMs }
    HeroPage(
        onBack,
        cover = { m -> AlbumHero(p.art, playing, p.name, "${songs(p.entries.size)}", m) },
        title = p.name,
        subtitle = null,
        info = listOfNotNull("${songs(p.entries.size)}", durationLabel(total).takeIf { total > 0 }, "from YouTube".takeIf { p.youtubeId != null })
            .joinToString(" · "),
        extra = { if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 6.dp)) },
        buttons = {
                PlayRow(items, player) { dismiss ->
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Rename") }, onClick = { dismiss(); renaming = true })
                    if (p.youtubeId != null) androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Refresh from YouTube") },
                        onClick = {
                            dismiss(); refreshing = true
                            ytRefresh(p.youtubeId, p.name) { refreshing = false }
                        },
                    )
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Delete playlist") }, onClick = { dismiss(); deleting = true })
                }
        },
    ) { header ->
        EditableSongList(
            rows = items,
            player = player,
            onMove = { from, to -> app.playlists.move(p.id, from, to) },
            onRemove = { app.playlists.removeAt(p.id, it) },
            header = { header?.invoke() },
        )
    }

    if (renaming) NameDialog("Rename playlist", p.name, "Save", onDismiss = { renaming = false }) {
        app.playlists.rename(p.id, it); renaming = false
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete “${p.name}”?") },
        text = { Text("The playlist is removed. The songs themselves stay in your library, and offline copies are kept.") },
        confirmButton = { TextButton(onClick = { deleting = false; app.playlists.delete(p.id); onBack() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
    )
}

@Composable
private fun DownloadedScreen(library: Map<String, Track>, player: PlayerUi?, onBack: () -> Unit) {
    val app = LocalContext.current.app
    val pins by app.offline.pins.collectAsStateWithLifecycle()
    val sorted = remember(pins) { pins.entries.filter { it.value.entry != null }.sortedBy { it.value.entry!!.title.lowercase() } }
    val items = remember(sorted, library) { sorted.map { it.value.entry!!.toMediaItem(library) } }
    var clearing by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.fillMaxWidth().padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    Text("Saved offline", style = MaterialTheme.typography.headlineSmall)
                }
                Text(
                    "These play with no internet and are never cleared by the cache limit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { player?.playList(items, 0) }, enabled = items.isNotEmpty()) { Text("Play all") }
                    FilledTonalButton(onClick = { player?.playList(items, items.indices.random(), shuffled = true) }, enabled = items.isNotEmpty()) { Text("Shuffle") }
                    if (pins.values.any { it.failed }) TextButton(onClick = { app.offline.retryFailed() }) { Text("Retry failed") }
                    if (pins.isNotEmpty()) TextButton(onClick = { clearing = true }) { Text("Remove all") }
                }
            }
        }
        itemsIndexed(sorted, key = { _, e -> e.key }) { i, (id, pin) ->
            val e = pin.entry!!
            ListItem(
                headlineContent = { Text(e.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (player?.item?.mediaId == id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                supportingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        PinnedMark(id)
                        Text(
                            when {
                                pin.failed -> "Download failed"
                                !pin.done -> "Downloading ${pin.percent.toInt()}%"
                                else -> e.artist
                            },
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                leadingContent = { Artwork(e.art, Modifier.size(48.dp)) },
                trailingContent = {
                    IconButton(onClick = { app.offline.unpin(listOf(id)) }) { Icon(Icons.Rounded.Close, "Remove offline copy") }
                },
                modifier = Modifier.clickable { player?.playList(items, i) },
            )
        }
    }
    if (clearing) AlertDialog(
        onDismissRequest = { clearing = false },
        title = { Text("Remove all offline songs?") },
        text = { Text("All ${pins.size} saved songs are deleted from the player. They stay on Drive / YouTube and still stream.") },
        confirmButton = { TextButton(onClick = { clearing = false; app.offline.unpinAll() }) { Text("Remove all") } },
        dismissButton = { TextButton(onClick = { clearing = false }) { Text("Cancel") } },
    )
}

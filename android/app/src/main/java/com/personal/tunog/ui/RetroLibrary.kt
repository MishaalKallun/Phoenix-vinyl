package com.personal.tunog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.tunog.library.Album
import com.personal.tunog.library.Track
import com.personal.tunog.library.durationLabel
import com.personal.tunog.library.albumShuffled
import com.personal.tunog.playlist.Playlist
import androidx.compose.foundation.layout.fillMaxHeight
import kotlinx.coroutines.launch

// The desktop player's media library: a beveled window with an LCD search box, a row of
// tab keys, and songs (and search results) listed as green text on black, like the
// library windows of late-90s computer players.

private val Amber = Color(0xFFFFC14D)
private val NowRow = Color(0xFF203A86)
private val Stripe = Color(0xFF0B140A)
private val Caption = TextStyle(fontSize = 10.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6ECF7))

@Composable
internal fun RetroLibraryHome(
    albums: List<Album>,
    tracks: List<Track>,
    playlists: List<Playlist>,
    player: PlayerUi?,
    query: String,
    onQuery: (String) -> Unit,
    tab: Int,
    onTab: (Int) -> Unit,
    crate: Boolean,
    onToggleCrate: () -> Unit,
    sortedSongs: List<Track>,
    songLetters: ((Track) -> String)?,
    sortMenu: @Composable (anchor: @Composable (open: () -> Unit) -> Unit) -> Unit,
    emptyLibrary: @Composable () -> Unit,
    forYou: @Composable () -> Unit,
    albumsView: @Composable () -> Unit,
    artistsView: @Composable () -> Unit,
    playlistsView: @Composable () -> Unit,
    onAlbum: (Album) -> Unit,
    onArtist: (String) -> Unit,
    onPlaylist: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        RetroSearchBox(query, onQuery, tracks.size, Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp)) {
            if (query.isBlank() && tab in 1..3) sortMenu { open -> RetroTextKey("SORT", open) }
            if (query.isBlank() && tab == 1) RetroTextKey(if (crate) "GRID" else "RACK", onToggleCrate)
        }
        if (query.isNotBlank()) {
            RetroSearchResults(query, albums, tracks, playlists, player, onAlbum, onArtist, onPlaylist, Modifier.padding(8.dp))
            return@Column
        }
        RetroTabs(tab, onTab, Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        if (tab < 4 && tracks.isEmpty()) {
            emptyLibrary()
            return@Column
        }
        when (tab) {
            0 -> forYou()
            1 -> albumsView()
            2 -> artistsView()
            3 -> RetroSongTable(sortedSongs, songLetters, player, Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp))
            else -> playlistsView()
        }
    }
}

// ------------------------------------------------------------------ pieces

/** Window chrome: title bar (with optional right-hand bits) over brushed metal. */
@Composable
private fun RetroPane(title: String, modifier: Modifier = Modifier, right: @Composable RowScope.() -> Unit = {}, content: @Composable () -> Unit) {
    Column(modifier.background(Metal).bevel()) {
        Row(
            Modifier.fillMaxWidth().height(22.dp).background(TitleBar).padding(start = 6.dp, end = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = Caption, maxLines = 1, modifier = Modifier.weight(1f))
            right()
        }
        content()
    }
}

/** A beveled key with a word on it, sized to the word. */
@Composable
private fun RetroTextKey(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val down = pressed || selected
    Box(
        modifier
            .height(30.dp)
            .background(Brush.verticalGradient(if (down) listOf(MetalDark, Metal) else listOf(MetalLight, Metal)))
            .bevel(sunken = down)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, maxLines = 1,
            style = if (selected) lcdText(11.sp) else TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Color(0xFFDCE2EC)),
        )
    }
}

/** The search box: an LCD you type into, with a blinking green cursor. */
@Composable
private fun RetroSearchBox(query: String, onQuery: (String) -> Unit, count: Int, modifier: Modifier, extra: @Composable RowScope.() -> Unit) {
    val focus = LocalFocusManager.current
    RetroPane("MEDIA LIBRARY", modifier, right = {
        Text("$count SONGS", style = TextStyle(fontSize = 9.sp, color = Color(0xFFB8C2D6)), modifier = Modifier.padding(end = 4.dp))
    }) {
        Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = lcdText(15.sp),
                cursorBrush = SolidColor(LcdGreen),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.weight(1f),
                decorationBox = { field ->
                    Row(
                        Modifier.fillMaxWidth().background(Lcd).bevel(sunken = true).padding(horizontal = 8.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("FIND>", style = lcdText(15.sp, glow = false, color = LcdGreen.copy(alpha = 0.55f)))
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) Text("artist, song, album…", style = lcdText(15.sp, glow = false, color = LcdGreen.copy(alpha = 0.3f)), maxLines = 1)
                            field()
                        }
                    }
                },
            )
            if (query.isNotEmpty()) RetroKey("✕", { onQuery("") })
            extra()
        }
    }
}

private val tabs = listOf("FOR YOU", "ALBUMS", "ARTISTS", "SONGS", "LISTS")

@Composable
private fun RetroTabs(tab: Int, onTab: (Int) -> Unit, modifier: Modifier) {
    Row(modifier.fillMaxWidth().background(Metal).bevel().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        tabs.forEachIndexed { i, label -> RetroTextKey(label, { onTab(i) }, Modifier.weight(1f), selected = tab == i) }
    }
}

/** Column headings, as beveled header cells. */
@Composable
private fun TableHeader(first: String) {
    Row(Modifier.fillMaxWidth().background(Metal)) {
        listOf(first to 1f, "TIME" to 0f).forEach { (label, w) ->
            Box(
                (if (w > 0f) Modifier.weight(w) else Modifier.width(56.dp)).bevel(width = 1.dp).padding(horizontal = 6.dp, vertical = 3.dp),
            ) { Text(label, style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Color(0xFFDCE2EC))) }
        }
    }
}

/** One song line: "  12. Artist - Title        4:05", highlighted when it's the one playing. */
@Composable
private fun SongLine(n: Int, t: Track, now: Boolean, onClick: () -> Unit) {
    val ink = if (now) Color.White else LcdGreen
    Row(
        Modifier.fillMaxWidth()
            .background(if (now) NowRow else if (n % 2 == 0) Stripe else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${n}.".padStart(5), style = lcdText(12.sp, glow = false, color = ink.copy(alpha = 0.6f)))
        Spacer(Modifier.width(6.dp))
        Text(
            "${t.artist} - ${t.title}",
            style = lcdText(12.sp, glow = now, color = ink),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Text(durationLabel(t.durationMs).padStart(6), style = lcdText(12.sp, glow = false, color = ink))
    }
}

private fun LazyListScope.section(key: String, label: String) = item(key = key) {
    Text(
        "── $label ──",
        style = lcdText(12.sp, glow = true, color = Amber),
        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun ArrowLine(text: String, right: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("▸ $text", style = lcdText(12.sp, glow = false), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(right, style = lcdText(11.sp, glow = false, color = LcdGreen.copy(alpha = 0.6f)))
    }
}

// ------------------------------------------------------------------ songs and search

/** Songs tab: every song in a table, in the chosen order; A–Z orders get the letter strip. */
@Composable
private fun RetroSongTable(sorted: List<Track>, letters: ((Track) -> String)?, player: PlayerUi?, modifier: Modifier) {
    val playing = player?.item?.mediaId
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // a new order starts from the top
    androidx.compose.runtime.LaunchedEffect(sorted.firstOrNull()?.id, letters != null) { state.scrollToItem(0) }
    RetroPane("ALL SONGS", modifier.fillMaxSize(), right = {
        RetroTextKey("ALBUM SHUF", { player?.playList(sorted.albumShuffled().map { it.toMediaItem() }, 0) }, Modifier.height(18.dp))
        Spacer(Modifier.width(3.dp))
        RetroTextKey("SHUFFLE", { player?.playList(sorted.map { it.toMediaItem() }, sorted.indices.random(), shuffled = true) }, Modifier.height(18.dp))
    }) {
        Column(Modifier.fillMaxSize().padding(6.dp).background(Lcd).bevel(sunken = true).padding(2.dp)) {
            TableHeader("#   ARTIST - TITLE")
            Box(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize().padding(end = if (letters != null) 22.dp else 0.dp), state = state) {
                    itemsIndexed(sorted, key = { _, t -> t.id }) { i, t ->
                        SongLine(i + 1, t, playing == "drive:${t.id}") { player?.playList(sorted.map { it.toMediaItem() }, i) }
                    }
                }
                if (letters != null) {
                    val keys = remember(sorted) { sorted.map(letters) }
                    AlphabetScroller(
                        keys, { i -> scope.launch { state.scrollToItem(i) } },
                        Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RetroSearchResults(
    query: String,
    albums: List<Album>,
    tracks: List<Track>,
    playlists: List<Playlist>,
    player: PlayerUi?,
    onAlbum: (Album) -> Unit,
    onArtist: (String) -> Unit,
    onPlaylist: (String) -> Unit,
    modifier: Modifier,
) {
    val hits = rememberSearchHits(query, albums, tracks, playlists)
    val playing = player?.item?.mediaId
    val found = hits.songs.size + hits.albums.size + hits.artists.size + hits.playlists.size
    RetroPane("SEARCH RESULTS", modifier.fillMaxSize(), right = {
        Text("$found FOUND", style = TextStyle(fontSize = 9.sp, color = Color(0xFFB8C2D6)), modifier = Modifier.padding(end = 4.dp))
    }) {
        LazyColumn(Modifier.fillMaxSize().padding(6.dp).background(Lcd).bevel(sunken = true).padding(2.dp)) {
            if (hits.isEmpty && hits.ready) item(key = "none") {
                Text(
                    "NO MATCH FOR \"${query.uppercase()}\"",
                    style = lcdText(13.sp, color = Amber),
                    modifier = Modifier.padding(12.dp),
                )
            }
            if (hits.albums.isNotEmpty()) {
                section("h-al", "ALBUMS (${hits.albums.size})")
                items(hits.albums.take(60), key = { "al-" + it.key }) { a ->
                    ArrowLine("${a.artist} - ${a.title}", "${a.tracks.size} TRK") { onAlbum(a) }
                }
            }
            if (hits.artists.isNotEmpty()) {
                section("h-ar", "ARTISTS (${hits.artists.size})")
                items(hits.artists.take(60), key = { "ar-$it" }) { a -> ArrowLine(a, "ARTIST") { onArtist(a) } }
            }
            if (hits.playlists.isNotEmpty()) {
                section("h-pl", "PLAYLISTS (${hits.playlists.size})")
                items(hits.playlists, key = { "pl-" + it.id }) { p -> ArrowLine(p.name, "LIST") { onPlaylist(p.id) } }
            }
            if (hits.songs.isNotEmpty()) {
                section("h-s", "SONGS (${hits.songs.size})")
                item(key = "th") { TableHeader("#   ARTIST - TITLE") }
                val shown = hits.songs.take(300)
                itemsIndexed(shown, key = { _, t -> "s-" + t.id }) { i, t ->
                    SongLine(i + 1, t, playing == "drive:${t.id}") { player?.playList(hits.songs.map { it.toMediaItem() }, i) }
                }
            }
        }
    }
}

package com.personal.tunog.ui

import com.personal.tunog.playback.withVideo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.tunog.app
import com.personal.tunog.drive.DriveAuth
import com.personal.tunog.library.durationLabel
import com.personal.tunog.youtube.YtItem
import com.personal.tunog.youtube.YtPlaylist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class YtMode { ForYou, Songs, Videos, Mine }

@Composable
fun YouTubeScreen(player: PlayerUi?) {
    val yt = LocalContext.current.app.youtube
    val results by yt.results.collectAsStateWithLifecycle()
    val loading by yt.loading.collectAsStateWithLifecycle()
    val error by yt.error.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current

    var query by rememberSaveable { mutableStateOf("") }
    // opens on For you until you've searched for something
    var mode by rememberSaveable { mutableStateOf(if (results.isEmpty()) YtMode.ForYou else YtMode.Songs) }

    fun search() {
        keyboard?.hide()
        if (query.isBlank()) return
        if (mode == YtMode.Mine || mode == YtMode.ForYou) mode = YtMode.Songs
        yt.search(query, mode == YtMode.Songs)
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            placeholder = { Text("Search YouTube") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = mode == YtMode.ForYou, onClick = { mode = YtMode.ForYou }, label = { Text("For you") })
            FilterChip(selected = mode == YtMode.Songs, onClick = { mode = YtMode.Songs; search() }, label = { Text("Songs") })
            FilterChip(selected = mode == YtMode.Videos, onClick = { mode = YtMode.Videos; search() }, label = { Text("Videos") })
            FilterChip(selected = mode == YtMode.Mine, onClick = { mode = YtMode.Mine }, label = { Text("My playlists") })
        }
        if (mode == YtMode.Mine) {
            MyPlaylists(player)
            return@Column
        }
        if (mode == YtMode.ForYou) {
            YtForYouPage(player)
            return@Column
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp)) }
        if (!loading && results.isEmpty() && error == null) {
            Text(
                "Search for a song, artist or album. Audio only; songs you play are cached for offline replay.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(results, key = { i, item -> "${item.id}-$i" }) { i, item ->
                // from Videos, the music video plays too; from Songs, audio only (switchable in Now Playing)
                YtRow(item, player) {
                    val video = mode == YtMode.Videos
                    player?.playList(results.map { it.toMediaItem().let { m -> if (video) m.withVideo(true) else m } }, i)
                }
            }
        }
    }
}

/** Recommendations from what you've been listening to: a shelf per reason, swiped sideways. */
@Composable
private fun YtForYouPage(player: PlayerUi?) {
    val app = LocalContext.current.app
    val forYou = app.ytForYou
    val shelves by forYou.shelves.collectAsStateWithLifecycle()
    val loading by forYou.loading.collectAsStateWithLifecycle()
    val error by forYou.error.collectAsStateWithLifecycle()
    val plays by app.history.plays.collectAsStateWithLifecycle()
    // built on first visit, and again when you've played something new since
    LaunchedEffect(plays.firstOrNull()?.at) { forYou.refresh() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Picked from what you've been playing",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { forYou.refresh(force = true) }, enabled = !loading) {
                    Icon(Icons.Rounded.Refresh, "Refresh recommendations")
                }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp)) }
            if (!loading && shelves.isEmpty() && error == null) {
                Text(
                    if (plays.isEmpty()) "Play a few songs, from your library or YouTube, and recommendations will show up here."
                    else "Nothing to recommend yet. Try refreshing in a moment.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        items(shelves, key = { it.title + it.subtitle }) { shelf -> YtShelfRow(shelf, player) }
    }
}

@Composable
private fun YtShelfRow(shelf: com.personal.tunog.youtube.YtShelf, player: PlayerUi?) {
    val media = remember(shelf) { shelf.items.map { it.toMediaItem() } }
    Column(Modifier.padding(top = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(shelf.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                shelf.subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = { player?.playList(media, media.indices.random(), shuffled = true) }) {
                Icon(Icons.Rounded.Shuffle, "Shuffle ${shelf.title}")
            }
            IconButton(onClick = { player?.playList(media, 0) }) {
                Icon(Icons.Rounded.PlayArrow, "Play ${shelf.title}")
            }
        }
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 8.dp),
        ) {
            itemsIndexed(shelf.items, key = { i, it -> "${it.id}-$i" }) { i, item ->
                YtCard(item, playing = player?.item?.mediaId == "yt:${item.id}") { player?.playList(media, i) }
            }
        }
    }
}

@Composable
private fun YtCard(item: YtItem, playing: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(150.dp).clickable(onClick = onClick)) {
        Box(Modifier.size(150.dp)) {
            Artwork(item.thumbnail, Modifier.fillMaxSize(), corner = 12)
            if (item.durationSec > 0) Text(
                durationLabel(item.durationSec * 1000),
                style = MaterialTheme.typography.labelSmall,
                color = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f), androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        Text(
            item.title,
            style = MaterialTheme.typography.bodyMedium,
            color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            item.channel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun YtRow(item: YtItem, player: PlayerUi?, onClick: () -> Unit) {
    val playing = player?.item?.mediaId == "yt:${item.id}"
    ListItem(
        headlineContent = {
            Text(
                item.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        },
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PinnedMark("yt:${item.id}")
                Text(
                    item.channel + if (item.durationSec > 0) " · " + durationLabel(item.durationSec * 1000) else "",
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        },
        leadingContent = { Artwork(item.thumbnail, Modifier.size(56.dp)) },
        trailingContent = { MoreMenu(items = { listOf(item.toMediaItem()) }) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun MyPlaylists(player: PlayerUi?) {
    val app = LocalContext.current.app
    val connected by app.ytAuth.connected.collectAsStateWithLifecycle()
    val signIn by app.ytAuth.signIn.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var lists by remember { mutableStateOf<List<YtPlaylist>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<YtPlaylist?>(null) }

    fun load() = scope.launch {
        error = null
        lists = null
        try {
            lists = withContext(Dispatchers.IO) { app.ytAccount.playlists() }
        } catch (e: Exception) {
            error = e.message ?: e.toString()
            lists = emptyList()
        }
    }

    if (!connected) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(24.dp))
            Text("Play your own YouTube playlists", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                "Sign in with the Google account you use on YouTube. Phoenix Vinyl only gets read access to your playlists and likes.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = { app.ytAuth.startSignIn() }) {
                Text(if (signIn is DriveAuth.SignIn.Waiting) "Open sign-in again" else "Sign in to YouTube")
            }
            if (signIn is DriveAuth.SignIn.Waiting) {
                Text("Finish signing in in the browser, then come back here.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            }
            (signIn as? DriveAuth.SignIn.Failed)?.let { Text(it.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
        return
    }

    LaunchedEffect(connected) { if (lists == null) load() }

    open?.let { pl ->
        BackHandler { open = null }
        YtPlaylistScreen(pl, player, onBack = { open = null })
        return
    }

    val l = lists
    if (l == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        error?.let { e ->
            item {
                Column(Modifier.padding(16.dp)) {
                    Text(e, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { load() }) { Text("Try again") }
                }
            }
        }
        items(l, key = { it.id }) { p ->
            ListItem(
                headlineContent = { Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { if (p.count >= 0) Text("${p.count} videos") },
                leadingContent = {
                    if (p.thumbnail == null) Icon(Icons.Rounded.Favorite, null, Modifier.size(56.dp).padding(14.dp), tint = MaterialTheme.colorScheme.primary)
                    else Artwork(p.thumbnail, Modifier.size(56.dp))
                },
                modifier = Modifier.clickable { open = p },
            )
        }
        if (l.isEmpty() && error == null) item {
            Text("No playlists on this YouTube account.", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            TextButton(onClick = { app.ytAuth.disconnect() }, modifier = Modifier.padding(8.dp)) { Text("Sign out of YouTube") }
        }
    }
}

@Composable
private fun YtPlaylistScreen(pl: YtPlaylist, player: PlayerUi?, onBack: () -> Unit) {
    val app = LocalContext.current.app
    val playlists by app.playlists.playlists.collectAsStateWithLifecycle()
    var items by remember(pl.id) { mutableStateOf<List<YtItem>?>(null) }
    var error by remember(pl.id) { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    val import = rememberYouTubeImport()
    val saved = playlists.any { it.youtubeId == pl.id }

    LaunchedEffect(pl.id) {
        try {
            items = withContext(Dispatchers.IO) { app.ytAccount.items(pl.id) }
        } catch (e: Exception) {
            error = e.message ?: e.toString()
            items = emptyList()
        }
    }
    val list = items
    val media = remember(list) { list.orEmpty().map { it.toMediaItem() } }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    Text(pl.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (list == null || importing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 6.dp))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp)) }
                if (!list.isNullOrEmpty()) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { player?.playList(media, 0) }) {
                            Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("Play")
                        }
                        FilledTonalButton(onClick = { player?.playList(media, media.indices.random(), shuffled = true) }) {
                            Icon(Icons.Rounded.Shuffle, null)
                        }
                        IconButton(onClick = { importing = true; import(pl.id, pl.title) { importing = false } }, enabled = !importing) {
                            Icon(
                                Icons.AutoMirrored.Rounded.PlaylistAdd,
                                if (saved) "Update the copy in your Library" else "Save to your Library",
                                tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        PinButton(media)
                    }
                    Text(
                        "${songs(list.size)}" + if (saved) " · saved in your Library" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        }
        itemsIndexed(list.orEmpty(), key = { i, it -> "${it.id}-$i" }) { i, item ->
            YtRow(item, player) { player?.playList(media, i) }
        }
    }
}

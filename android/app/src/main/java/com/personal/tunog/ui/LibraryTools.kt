package com.personal.tunog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.tunog.app
import com.personal.tunog.library.AlbumSort
import com.personal.tunog.library.ArtistSort
import com.personal.tunog.library.LETTERS
import com.personal.tunog.library.SmartList
import com.personal.tunog.library.SongSort
import com.personal.tunog.library.Track
import com.personal.tunog.library.durationLabel
import com.personal.tunog.library.letterOf
import com.personal.tunog.library.rateLabel
import com.personal.tunog.playlist.PlaylistRepository

// ------------------------------------------------------------------ A–Z scroller

/**
 * The letter strip down the right edge of a long list: tap or drag to jump. [keys] is the
 * name each list item is filed under, in list order; [onJump] gets the item index.
 */
@Composable
fun AlphabetScroller(keys: List<String>, onJump: (Int) -> Unit, modifier: Modifier = Modifier) {
    val first = remember(keys) {
        val m = HashMap<Char, Int>()
        keys.forEachIndexed { i, k -> m.putIfAbsent(letterOf(k), i) }
        m
    }
    val haptics = LocalHapticFeedback.current
    var active by remember { mutableStateOf<Char?>(null) }
    var height by remember { mutableIntStateOf(1) }

    fun pick(y: Float) {
        val i = (y / height * LETTERS.size).toInt().coerceIn(0, LETTERS.lastIndex)
        val c = LETTERS[i]
        if (c == active) return
        active = c
        // a letter with no names jumps to the next one that has some
        val target = LETTERS.drop(i).firstNotNullOfOrNull { first[it] } ?: keys.lastIndex
        if (target >= 0) onJump(target)
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    Box(modifier) {
        BoxWithConstraints(
            Modifier.fillMaxHeight().width(22.dp)
                .onSizeChanged { height = it.height.coerceAtLeast(1) }
                .pointerInputDrag(keys, ::pick) { active = null },
        ) {
            // In a short list (landscape) show every 2nd or 3rd letter; dragging still reaches them all.
            val step = kotlin.math.ceil(LETTERS.size * 11f / maxHeight.value).toInt().coerceAtLeast(1)
            val shown = LETTERS.filterIndexed { i, _ -> i % step == 0 || i == LETTERS.lastIndex }
            val size = (maxHeight.value / shown.size * 0.72f).coerceIn(7f, 11f).sp
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
                shown.forEach { c ->
                    Text(
                        c.toString(), fontSize = size, lineHeight = size,
                        color = if (c in first) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    )
                }
            }
        }
        active?.let { c ->
            Box(
                Modifier.align(Alignment.Center).offset(x = (-56).dp).size(60.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text(c.toString(), fontSize = 28.sp, color = MaterialTheme.colorScheme.onPrimary) }
        }
    }
}

private fun Modifier.pointerInputDrag(key: Any, pick: (Float) -> Unit, release: () -> Unit) = this
    .pointerInput(key) {
        detectVerticalDragGestures(
            onDragStart = { pick(it.y) },
            onDragEnd = release,
            onDragCancel = release,
        ) { change, _ -> pick(change.position.y) }
    }
    .pointerInput("tap" to key) {
        detectTapGestures(onPress = { pick(it.y); tryAwaitRelease(); release() })
    }

// ------------------------------------------------------------------ sort menu

/** The sort choices for the current tab (1 Albums, 2 Artists, 3 Songs), around any button. */
@Composable
fun SortMenu(
    tab: Int,
    albumSort: AlbumSort, songSort: SongSort, artistSort: ArtistSort,
    onAlbum: (AlbumSort) -> Unit, onSong: (SongSort) -> Unit, onArtist: (ArtistSort) -> Unit,
    anchor: @Composable (open: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        anchor { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun option(label: String, chosen: Boolean, pick: () -> Unit) = DropdownMenuItem(
                text = { Text(label) },
                leadingIcon = { if (chosen) Icon(Icons.Rounded.Check, null) else Spacer(Modifier.size(24.dp)) },
                onClick = { pick(); open = false },
            )
            when (tab) {
                1 -> AlbumSort.entries.forEach { s -> option(s.label, s == albumSort) { onAlbum(s) } }
                2 -> ArtistSort.entries.forEach { s -> option(s.label, s == artistSort) { onArtist(s) } }
                3 -> SongSort.entries.forEach { s -> option(s.label, s == songSort) { onSong(s) } }
            }
        }
    }
}

// ------------------------------------------------------------------ smart playlists

/** The live result of a smart playlist (likes, plays and history included). */
@Composable
fun rememberSmartSongs(list: SmartList, tracks: List<Track>): List<Track> {
    val app = LocalContext.current.app
    val lists by app.playlists.playlists.collectAsStateWithLifecycle()
    val hist by app.history.plays.collectAsStateWithLifecycle()
    val liked = remember(lists) { lists.firstOrNull { it.id == PlaylistRepository.LIKED }?.entries?.map { it.mediaId }?.toSet() ?: emptySet() }
    return remember(list, tracks, liked, hist) { list.evaluate(tracks, liked, app.history.playCounts(), app.history.lastPlayed()) }
}

@Composable
fun SmartListScreen(list: SmartList, tracks: List<Track>, player: PlayerUi?, onBack: () -> Unit) {
    val app = LocalContext.current.app
    val found = rememberSmartSongs(list, tracks)
    val items = remember(found) { found.map { it.toMediaItem() } }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    val playing = player?.isPlaying == true && items.any { it.mediaId == player.item?.mediaId }
    val total = found.sumOf { it.durationMs }
    HeroPage(
        onBack,
        cover = { m -> AlbumHero(found.firstNotNullOfOrNull { it.artPath }, playing, list.name, list.summary(), m) },
        title = list.name,
        subtitle = "Smart · ${list.summary()}",
        info = listOfNotNull(songs(found.size), durationLabel(total).takeIf { total > 0 }).joinToString(" · "),
        buttons = {
            PlayRow(items, player) { dismiss ->
                DropdownMenuItem(text = { Text("Edit rules") }, onClick = { dismiss(); editing = true })
                DropdownMenuItem(text = { Text("Delete smart playlist") }, onClick = { dismiss(); deleting = true })
            }
        },
    ) { header ->
        LazyColumn(Modifier.fillMaxSize()) {
            if (header != null) item { header() }
            if (found.isEmpty()) item {
                Text("No songs match these rules right now.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
            }
            itemsIndexed(found, key = { _, t -> t.id }) { i, t ->
                TrackRow(t, showArt = true, playing = player?.item?.mediaId == "drive:${t.id}") { player?.playList(items, i) }
            }
        }
    }
    if (editing) SmartListEditor(list, tracks, onDismiss = { editing = false }) { app.smartLists.save(it); editing = false }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete “${list.name}”?") },
        text = { Text("Only the rules are removed; no songs are touched.") },
        confirmButton = { TextButton(onClick = { deleting = false; app.smartLists.delete(list.id); onBack() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choices(title: String, options: List<Pair<String, T>>, value: T, onPick: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (label, v) -> FilterChip(selected = v == value, onClick = { onPick(v) }, label = { Text(label) }) }
    }
}

/** Create or edit a smart playlist, with a live count of matching songs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartListEditor(initial: SmartList?, tracks: List<Track>, onDismiss: () -> Unit, onSave: (SmartList) -> Unit) {
    var s by remember { mutableStateOf(initial ?: SmartList(name = "")) }
    var from by remember { mutableStateOf(s.yearFrom.takeIf { it > 0 }?.toString() ?: "") }
    var to by remember { mutableStateOf(s.yearTo.takeIf { it > 0 }?.toString() ?: "") }
    val formats = remember(tracks) { tracks.map { it.format }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    val result = rememberSmartSongs(s, tracks)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New smart playlist" else "Edit smart playlist") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(s.name, { s = s.copy(name = it) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { s = s.copy(likedOnly = !s.likedOnly) }.padding(top = 8.dp)) {
                    Text("Liked songs only", modifier = Modifier.weight(1f))
                    Switch(s.likedOnly, { s = s.copy(likedOnly = it) })
                }
                Text("File type", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = s.formats.isEmpty(), onClick = { s = s.copy(formats = emptySet()) }, label = { Text("Any") })
                    formats.forEach { f ->
                        FilterChip(
                            selected = f in s.formats,
                            onClick = { s = s.copy(formats = if (f in s.formats) s.formats - f else s.formats + f) },
                            label = { Text(f) },
                        )
                    }
                }
                Choices("Bit depth", listOf("Any" to 0, "16-bit+" to 16, "24-bit+" to 24), s.minBits) { s = s.copy(minBits = it) }
                Choices("Sample rate", listOf("Any" to 0) + listOf(48_000, 88_200, 96_000, 192_000).map { "${rateLabel(it)}+" to it }, s.minRate) { s = s.copy(minRate = it) }
                Choices("Added to Drive", listOf("Any time" to 0, "7 days" to 7, "30 days" to 30, "90 days" to 90, "A year" to 365), s.addedDays) { s = s.copy(addedDays = it) }
                Choices("Not played for", listOf("No rule" to 0, "7 days" to 7, "30 days" to 30, "90 days" to 90, "A year" to 365), s.notPlayedDays) { s = s.copy(notPlayedDays = it) }
                Choices("Played at least", listOf("Any" to 0, "3 times" to 3, "10 times" to 10, "25 times" to 25), s.minPlays) { s = s.copy(minPlays = it) }
                Text("Year", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(from, { v -> from = v.filter(Char::isDigit).take(4); s = s.copy(yearFrom = from.toIntOrNull() ?: 0) },
                        label = { Text("From") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(to, { v -> to = v.filter(Char::isDigit).take(4); s = s.copy(yearTo = to.toIntOrNull() ?: 0) },
                        label = { Text("To") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    s.text, { s = s.copy(text = it) }, label = { Text("Artist, album or folder contains") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                Choices("Order", SmartList.Order.entries.map { it.label to it }, s.order) { s = s.copy(order = it) }
                Choices("Size", listOf("All" to 0, "25" to 25, "50" to 50, "100" to 100, "250" to 250), s.limit) { s = s.copy(limit = it) }
                Text(
                    "${songs(result.size)} match right now",
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(s.copy(name = s.name.trim().ifEmpty { s.summary() })) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

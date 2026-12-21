package com.personal.tunog.ui

import androidx.compose.material.icons.rounded.Edit

import androidx.compose.foundation.gestures.detectHorizontalDragGestures

import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

import androidx.compose.material.icons.rounded.Radio

import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.ui.graphics.graphicsLayer

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import com.personal.tunog.app
import com.personal.tunog.offline.OfflineStore
import com.personal.tunog.playlist.Entry
import com.personal.tunog.playlist.toEntry

/** The connected player, for any screen that wants to queue things. */
val LocalPlayer = compositionLocalOf<PlayerUi?> { null }

/** Offline state of a group of songs. */
enum class PinGroup { None, Partial, Downloading, Done, Failed }

fun pinGroup(mediaIds: List<String>, pins: Map<String, OfflineStore.Pin>): PinGroup {
    if (mediaIds.isEmpty()) return PinGroup.None
    val states = mediaIds.map { pins[it] }
    return when {
        states.all { it?.done == true } -> PinGroup.Done
        states.any { it != null && !it.done && !it.failed } -> PinGroup.Downloading
        states.any { it?.failed == true } -> PinGroup.Failed
        states.any { it != null } -> PinGroup.Partial
        else -> PinGroup.None
    }
}

/**
 * Swipe left for the next song, right for the previous one. The content follows the finger
 * a little, so the gesture feels physical.
 */
fun Modifier.swipeToSkip(onNext: () -> Unit, onPrevious: () -> Unit): Modifier = composed {
    val next by androidx.compose.runtime.rememberUpdatedState(onNext)
    val prev by androidx.compose.runtime.rememberUpdatedState(onPrevious)
    var dx by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val shown by androidx.compose.animation.core.animateFloatAsState(dx, label = "swipe")
    this
        .pointerInput(Unit) {
            val threshold = 72.dp.toPx()
            detectHorizontalDragGestures(
                onDragEnd = {
                    when {
                        dx < -threshold -> next()
                        dx > threshold -> prev()
                    }
                    dx = 0f
                },
                onDragCancel = { dx = 0f },
                onHorizontalDrag = { change, amount -> change.consume(); dx += amount },
            )
        }
        .graphicsLayer { translationX = shown * 0.35f }
}

/** Romaji for a Japanese name, when known and when the "show romaji" setting is on. */
@Composable
fun rememberRomaji(text: String?): String? {
    val app = LocalContext.current.app
    val map by app.library.romaji.map.collectAsStateWithLifecycle()
    val show by app.showRomaji.collectAsStateWithLifecycle()
    return if (show && text != null) map[text] else null
}

/** "1 song", "2 songs". */
fun songs(n: Int) = "$n song${if (n == 1) "" else "s"}"

/** Heart for the song playing: tap to like (adds it to Liked songs) or unlike. */
@Composable
fun LikeButton(item: MediaItem?, modifier: Modifier = Modifier) {
    val app = LocalContext.current.app
    val lists by app.playlists.playlists.collectAsStateWithLifecycle()
    val e = item?.toEntry() ?: return
    val liked = lists.firstOrNull { it.id == com.personal.tunog.playlist.PlaylistRepository.LIKED }?.entries?.any { it.mediaId == e.mediaId } == true
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (liked) 1f else 0.9f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 500f), label = "heart",
    )
    IconButton(onClick = { app.toggleLike(e) }, modifier = modifier) {
        Icon(
            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            if (liked) "Unlike" else "Like",
            tint = if (liked) androidx.compose.material3.MaterialTheme.colorScheme.primary else androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.graphicsLayerScale(scale),
        )
    }
}

private fun Modifier.graphicsLayerScale(s: Float) = this.then(androidx.compose.ui.Modifier.graphicsLayer { scaleX = s; scaleY = s })

/**
 * "⋮" menu for a song, album, playlist or YouTube result.
 * [items] is evaluated on tap so long lists aren't converted until needed.
 */
@Composable
fun MoreMenu(
    items: () -> List<MediaItem>,
    modifier: Modifier = Modifier,
    extra: @Composable (dismiss: () -> Unit) -> Unit = {},
) {
    val ctx = LocalContext.current
    val app = ctx.app
    val player = LocalPlayer.current
    var open by remember { mutableStateOf(false) }
    var addTo by remember { mutableStateOf<List<Entry>?>(null) }
    var editing by remember { mutableStateOf<com.personal.tunog.library.Track?>(null) }
    val pins by app.offline.pins.collectAsStateWithLifecycle()

    Box(modifier) {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, "More") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Play next") },
                leadingIcon = { Icon(Icons.Rounded.PlaylistPlay, null) },
                onClick = {
                    open = false
                    player?.playNext(items())
                    Toast.makeText(ctx, "Playing next", Toast.LENGTH_SHORT).show()
                },
            )
            DropdownMenuItem(
                text = { Text("Add to queue") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                onClick = {
                    open = false
                    player?.addToQueue(items())
                    Toast.makeText(ctx, "Added to queue", Toast.LENGTH_SHORT).show()
                },
            )
            DropdownMenuItem(
                text = { Text("Add to playlist…") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                onClick = { open = false; addTo = items().mapNotNull { it.toEntry() } },
            )
            val list = if (open) items() else emptyList()
            val ids = list.filter { it.toEntry() != null }.map { it.mediaId }
            // one song: like / unlike
            list.singleOrNull()?.toEntry()?.let { e ->
                val liked = app.playlists.isLiked(e.mediaId)
                DropdownMenuItem(
                    text = { Text(if (liked) "Remove from Liked songs" else "Like") },
                    leadingIcon = { Icon(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null) },
                    onClick = { open = false; app.toggleLike(e) },
                )
                // song radio: library songs like this one
                if (e.kind == "drive") app.library.tracks.value.firstOrNull { it.id == e.id }?.let { seed ->
                    DropdownMenuItem(
                        text = { Text("Start radio") },
                        leadingIcon = { Icon(Icons.Rounded.Radio, null) },
                        onClick = { open = false; startSongRadio(ctx, player, seed) },
                    )
                }
            }
            if (ids.isNotEmpty()) {
                if (pinGroup(ids, pins) == PinGroup.Done) {
                    DropdownMenuItem(
                        text = { Text("Remove offline copy") },
                        leadingIcon = { Icon(Icons.Rounded.RemoveCircleOutline, null) },
                        onClick = { open = false; app.offline.unpin(ids) },
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("Save offline") },
                        leadingIcon = { Icon(Icons.Rounded.Download, null) },
                        onClick = {
                            open = false
                            app.offline.pin(list)
                            Toast.makeText(ctx, "Saving ${ids.size} song${if (ids.size == 1) "" else "s"} for offline", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }
            // one library song: fix its tags
            list.singleOrNull()?.takeIf { it.mediaId.startsWith("drive:") }?.let { item ->
                app.library.tracks.value.firstOrNull { "drive:${it.id}" == item.mediaId }?.let { t ->
                    DropdownMenuItem(
                        text = { Text("Edit tags…") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = { open = false; editing = t },
                    )
                }
            }
            extra { open = false }
        }
    }
    addTo?.let { entries -> AddToPlaylistDialog(entries) { addTo = null } }
    editing?.let { t -> EditSongDialog(t) { editing = null } }
}

@Composable
fun AddToPlaylistDialog(entries: List<Entry>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.app.playlists
    val playlists by repo.playlists.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }

    if (creating) {
        NameDialog("New playlist", "", "Create", onDismiss = onDismiss) { name ->
            repo.create(name, entries)
            Toast.makeText(ctx, "Added to $name", Toast.LENGTH_SHORT).show()
            onDismiss()
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add ${entries.size} song${if (entries.size == 1) "" else "s"} to…") },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                item {
                    ListItem(
                        headlineContent = { Text("New playlist") },
                        leadingContent = { Icon(Icons.Rounded.Add, null) },
                        modifier = Modifier.clickable { creating = true },
                    )
                }
                items(playlists, key = { it.id }) { p ->
                    ListItem(
                        headlineContent = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("${songs(p.entries.size)}") },
                        leadingContent = { Artwork(p.art, Modifier.size(40.dp)) },
                        modifier = Modifier.clickable {
                            repo.add(p.id, entries)
                            Toast.makeText(ctx, "Added to ${p.name}", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text("Name") })
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Download button for an album / playlist: shows progress, tap again to remove. */
@Composable
fun PinButton(items: List<MediaItem>) {
    val app = LocalContext.current.app
    val pins by app.offline.pins.collectAsStateWithLifecycle()
    val ids = remember(items) { items.filter { it.toEntry() != null }.map { it.mediaId } }
    var confirmRemove by remember { mutableStateOf(false) }
    if (ids.isEmpty()) return
    val group = pinGroup(ids, pins)
    IconButton(onClick = {
        when (group) {
            PinGroup.Done -> confirmRemove = true
            PinGroup.Failed -> { app.offline.retryFailed(); app.offline.pin(items) }
            else -> app.offline.pin(items)
        }
    }) {
        when (group) {
            PinGroup.Done -> Icon(Icons.Rounded.DownloadDone, "Saved offline", tint = MaterialTheme.colorScheme.primary)
            PinGroup.Downloading -> {
                val done = ids.count { pins[it]?.done == true }
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { done.toFloat() / ids.size }, modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                }
            }
            PinGroup.Failed -> Icon(Icons.Rounded.ErrorOutline, "Some downloads failed — tap to retry", tint = MaterialTheme.colorScheme.error)
            else -> Icon(Icons.Rounded.Download, "Save offline")
        }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove offline copy?") },
            text = { Text("These ${ids.size} songs will be deleted from the player. They stay on Drive / YouTube and still stream.") },
            confirmButton = { TextButton(onClick = { app.offline.unpin(ids); confirmRemove = false }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
}

/** Small marker next to a song that's saved on the player. */
@Composable
fun PinnedMark(mediaId: String) {
    val pins by LocalContext.current.app.offline.pins.collectAsStateWithLifecycle()
    val p = pins[mediaId] ?: return
    when {
        p.done -> Icon(Icons.Rounded.DownloadDone, "Offline", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        p.failed -> Icon(Icons.Rounded.ErrorOutline, "Download failed", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
        else -> CircularProgressIndicator(progress = { p.percent / 100f }, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
    }
}

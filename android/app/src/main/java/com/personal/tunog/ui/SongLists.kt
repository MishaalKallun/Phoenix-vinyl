package com.personal.tunog.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import com.personal.tunog.app
import com.personal.tunog.library.durationLabel
import com.personal.tunog.playlist.toEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** A playlist's songs: tap to play, drag the handle to reorder, ✕ to remove. */
@Composable
fun EditableSongList(
    rows: List<MediaItem>,
    player: PlayerUi?,
    onMove: (from: Int, to: Int) -> Unit,
    onRemove: (index: Int) -> Unit,
    header: @Composable () -> Unit,
) {
    // Keys stay stable while dragging even if a song appears twice.
    fun keyed(list: List<MediaItem>): List<Pair<String, MediaItem>> {
        val seen = HashMap<String, Int>()
        return list.map { "${it.mediaId}#${seen.merge(it.mediaId, 1, Int::plus)}" to it }
    }
    val local = remember { mutableStateListOf<Pair<String, MediaItem>>() }
    LaunchedEffect(rows) { local.clear(); local.addAll(keyed(rows)) }

    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        // Index 0 is the header.
        val f = from.index - 1
        val t = to.index - 1
        if (f in local.indices && t in local.indices) {
            local.add(t, local.removeAt(f))
            onMove(f, t)
        }
    }

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        item(key = "header") { header() }
        itemsIndexed(local, key = { _, r -> r.first }) { i, (key, item) ->
            ReorderableItem(reorder, key = key) { dragging ->
                val md = item.mediaMetadata
                val playing = player?.item?.mediaId == item.mediaId
                Surface(
                    color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                    shadowElevation = if (dragging) 8.dp else 0.dp,
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = {
                            Text(
                                md.title?.toString() ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        supportingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                PinnedMark(item.mediaId)
                                val dur = md.durationMs ?: 0L
                                Text(
                                    listOfNotNull(
                                        md.artist?.toString(),
                                        if (item.mediaId.startsWith("yt:")) "YouTube" else null,
                                        durationLabel(dur).takeIf { dur > 0 },
                                    ).joinToString(" · "),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        leadingContent = { Artwork(md.artworkUri, Modifier.size(48.dp)) },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onRemove(i) }) { Icon(Icons.Rounded.Close, "Remove from playlist") }
                                IconButton(onClick = {}, modifier = Modifier.draggableHandle()) { Icon(Icons.Rounded.DragHandle, "Drag to reorder") }
                            }
                        },
                        modifier = Modifier.clickable { player?.playList(local.map { it.second }, i) },
                    )
                }
            }
        }
    }
}

/**
 * Returns a function that copies a YouTube account playlist into the app's playlists
 * (or refreshes the copy made earlier), then calls onDone.
 */
@Composable
fun rememberYouTubeImport(): (ytId: String, name: String, onDone: () -> Unit) -> Unit {
    val ctx = LocalContext.current
    val app = ctx.app
    val scope = rememberCoroutineScope()
    return remember {
        { ytId, name, onDone ->
            scope.launch {
                try {
                    val items = withContext(Dispatchers.IO) { app.ytAccount.items(ytId) }
                    val entries = items.mapNotNull { it.toMediaItem().toEntry() }
                    val existing = app.playlists.byYoutubeId(ytId)
                    if (existing != null) app.playlists.replace(existing.id, entries)
                    else app.playlists.create(name, entries, youtubeId = ytId)
                    Toast.makeText(ctx, "“$name” saved to Library › Playlists (${entries.size} songs)", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(ctx, e.message ?: "Couldn't load the playlist", Toast.LENGTH_LONG).show()
                } finally {
                    onDone()
                }
            }
        }
    }
}

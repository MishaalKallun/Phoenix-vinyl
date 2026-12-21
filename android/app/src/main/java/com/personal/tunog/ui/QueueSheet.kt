package com.personal.tunog.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import com.personal.tunog.app
import com.personal.tunog.library.durationLabel
import com.personal.tunog.playlist.toEntry
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private data class QRow(val key: String, val index: Int, val item: MediaItem)

/** Stable keys even when the same song is queued twice: "<mediaId>#<n-th copy>". */
private fun rowsOf(queue: List<MediaItem>, order: List<Int>): List<QRow> {
    val seen = HashMap<String, Int>()
    val keys = queue.map { item -> val n = seen.merge(item.mediaId, 1, Int::plus)!!; "${item.mediaId}#$n" }
    return order.filter { it in queue.indices }.map { QRow(keys[it], it, queue[it]) }
}

@Composable
fun QueueSheet(p: PlayerUi, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = p.controller
    val rows = remember { mutableStateListOf<QRow>() }
    var saving by remember { mutableStateOf(false) }
    val canReorder = !p.shuffle

    LaunchedEffect(p.queue, p.playOrder) {
        val fresh = rowsOf(p.queue, p.playOrder)
        if (fresh.map { it.key } != rows.map { it.key } || fresh.map { it.index } != rows.map { it.index }) {
            rows.clear(); rows.addAll(fresh)
        }
    }

    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        rows.add(to.index, rows.removeAt(from.index))
        c.moveMediaItem(from.index, to.index)
    }
    LaunchedEffect(Unit) {
        val pos = rowsOf(p.queue, p.playOrder).indexOfFirst { it.index == p.currentIndex }
        if (pos > 1) listState.scrollToItem(pos - 1)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        HideStatusBarHere()
        Column(Modifier.fillMaxHeight(0.85f)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Queue", style = MaterialTheme.typography.titleLarge)
                    val total = p.queue.sumOf { it.mediaMetadata.durationMs ?: 0L }
                    Text(
                        "${songs(p.queue.size)}" + (if (total > 0) " · ${durationLabel(total)}" else ""),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { saving = true }, enabled = p.queue.any { it.toEntry() != null }) { Text("Save") }
                TextButton(onClick = {
                    // Keep only the song that's playing.
                    val cur = c.currentMediaItemIndex
                    if (cur + 1 < c.mediaItemCount) c.removeMediaItems(cur + 1, c.mediaItemCount)
                    if (cur > 0) c.removeMediaItems(0, cur)
                }, enabled = p.queue.size > 1) { Text("Clear") }
            }
            if (!canReorder) {
                Text(
                    "Shuffle is on, so this is the mixed play order. Turn shuffle off to drag songs around.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
                items(rows, key = { it.key }) { row ->
                    ReorderableItem(reorder, key = row.key, enabled = canReorder) { dragging ->
                        val current = row.index == p.currentIndex
                        val md = row.item.mediaMetadata
                        Surface(
                            color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow,
                            shadowElevation = if (dragging) 8.dp else 0.dp,
                        ) {
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                                headlineContent = {
                                    Text(
                                        md.title?.toString() ?: "",
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                },
                                supportingContent = { Text(md.artist?.toString() ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingContent = {
                                    if (current) Icon(Icons.Rounded.GraphicEq, "Now playing", Modifier.size(44.dp).padding(8.dp), tint = MaterialTheme.colorScheme.primary)
                                    else Artwork(md.artworkUri, Modifier.size(44.dp))
                                },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (!current) IconButton(onClick = { c.removeMediaItem(row.index) }) {
                                            Icon(Icons.Rounded.Close, "Remove from queue")
                                        }
                                        if (canReorder) {
                                            IconButton(onClick = {}, modifier = Modifier.draggableHandle()) {
                                                Icon(Icons.Rounded.DragHandle, "Drag to reorder")
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.clickable {
                                    c.seekTo(row.index, 0)
                                    c.prepare()
                                    c.play()
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (saving) {
        NameDialog("Save queue as playlist", "", "Save", onDismiss = { saving = false }) { name ->
            ctx.app.playlists.create(name, p.queue.mapNotNull { it.toEntry() })
            Toast.makeText(ctx, "Saved as $name", Toast.LENGTH_SHORT).show()
            saving = false
        }
    }
}

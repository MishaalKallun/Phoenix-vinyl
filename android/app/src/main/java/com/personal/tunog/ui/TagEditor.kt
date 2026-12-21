package com.personal.tunog.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.personal.tunog.app
import com.personal.tunog.library.Album
import com.personal.tunog.library.TagEdit
import com.personal.tunog.library.Track

/**
 * Fix one song's tags. Changes are kept on the player (your Drive files aren't touched) and
 * show everywhere in the app; "Use file's tags" undoes them.
 */
@Composable
fun EditSongDialog(t: Track, onDismiss: () -> Unit) {
    val app = LocalContext.current.app
    val old = app.library.edits.get(t.id)
    // the file's own values, shown as hints
    var title by remember { mutableStateOf(t.title) }
    var artist by remember { mutableStateOf(t.artist) }
    var album by remember { mutableStateOf(t.album) }
    var albumArtist by remember { mutableStateOf(t.albumArtist.orEmpty()) }
    var year by remember { mutableStateOf(if (t.year > 0) t.year.toString() else "") }
    var trackNo by remember { mutableStateOf(if (t.trackNo > 0) t.trackNo.toString() else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit song") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Field("Title", title) { title = it }
                Field("Artist", artist) { artist = it }
                Field("Album", album) { album = it }
                Field("Album artist", albumArtist) { albumArtist = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Year", year, Modifier.weight(1f), number = true) { year = it }
                    Field("Track", trackNo, Modifier.weight(1f), number = true) { trackNo = it }
                }
                Text(
                    "Saved on this player only; your files on Drive stay as they are. File: ${t.fileName}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                app.library.edits.set(mapOf(t.id to old.copy(
                    title = title.trim().ifEmpty { null },
                    artist = artist.trim().ifEmpty { null },
                    album = album.trim().ifEmpty { null },
                    albumArtist = albumArtist.trim().ifEmpty { null },
                    year = year.toIntOrNull(),
                    trackNo = trackNo.toIntOrNull(),
                )))
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (!old.isEmpty) TextButton(onClick = { app.library.edits.set(mapOf(t.id to TagEdit())); onDismiss() }) { Text("Use file's tags") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/**
 * Fix a whole album at once: its title, album artist and year. "Combine" joins albums that
 * were split in two (different folders, or slightly different titles) into one.
 */
@Composable
fun EditAlbumDialog(a: Album, onDismiss: () -> Unit) {
    val app = LocalContext.current.app
    var title by remember { mutableStateOf(a.title) }
    var artist by remember { mutableStateOf(a.artist) }
    var year by remember { mutableStateOf(if (a.year > 0) a.year.toString() else "") }
    var combine by remember { mutableStateOf(a.tracks.any { it.group != null }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit album") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Field("Album", title) { title = it }
                Field("Album artist", artist) { artist = it }
                Field("Year", year, number = true) { year = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = combine, onCheckedChange = { combine = it })
                    Text("Combine with other albums that have this title and album artist", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    "Applies to all ${songs(a.tracks.size)}. To join an album that was split in two, give both parts the same title and album artist and tick Combine on each. Saved on this player only.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val t = title.trim()
                val ar = artist.trim()
                val group = if (combine && t.isNotEmpty()) "${t.lowercase()}|${ar.lowercase()}" else null
                app.library.edits.set(a.tracks.associate { tr ->
                    tr.id to app.library.edits.get(tr.id).copy(
                        album = t.ifEmpty { null },
                        albumArtist = ar.ifEmpty { null },
                        year = year.toIntOrNull(),
                        group = group,
                    )
                })
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Field(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), number: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, modifier = modifier,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
    )
}

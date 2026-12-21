package com.personal.tunog.ui

import androidx.compose.foundation.horizontalScroll

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.tunog.app
import com.personal.tunog.data.Backup
import com.personal.tunog.library.Track
import com.personal.tunog.library.albums
import com.personal.tunog.library.durationLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

/**
 * Library health: songs whose tags couldn't be read, albums without a cover, likely
 * duplicates, and songs you've hidden. Hiding keeps a song out of the library without
 * touching the file on Drive.
 */
@Composable
fun LibraryHealthSheet(onDismiss: () -> Unit) {
    val app = LocalContext.current.app
    val visible by app.library.tracks.collectAsStateWithLifecycle()
    val edits by app.library.edits.edits.collectAsStateWithLifecycle()
    val status by app.library.status.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Track?>(null) }

    val all = remember(visible, edits) { app.library.allTracks() }
    val unreadable = remember(all, edits) { all.filter { !it.enriched && edits[it.id]?.hidden != true && !app.library.damage.isDamaged(it) } }
    val noCover = remember(visible) { visible.albums().filter { it.artPath == null } }
    val dupes = remember(visible) { duplicateGroups(visible) }
    val hidden = remember(all, edits) { all.filter { edits[it.id]?.hidden == true } }

    fun hide(t: Track, on: Boolean) = app.library.edits.set(mapOf(t.id to app.library.edits.get(t.id).copy(hidden = on)))

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        HideStatusBarHere()
        Text("Library health", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
        Text(
            "${songs(visible.size)} · ${unreadable.size} unreadable · ${noCover.size} albums without cover · ${dupes.size} possible duplicates" +
                if (status.enriching) " · still reading tags" else "",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            listOf("Unreadable" to unreadable.size, "No cover" to noCover.size, "Duplicates" to dupes.size, "Hidden" to hidden.size)
                .forEachIndexed { i, (l, n) ->
                    FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text("$l $n") }, modifier = Modifier.padding(end = 6.dp))
                }
        }
        LazyColumn(Modifier.fillMaxWidth().height(520.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            when (tab) {
                0 -> {
                    item { Hint("The app couldn't read these files' tags (often a damaged file or an unusual format). They're retried on each start. Fix their tags by hand, or hide them.") }
                    items(unreadable, key = { it.id }) { t ->
                        HealthRow(t.fileName, t.folder) {
                            TextButton(onClick = { editing = t }) { Text("Edit") }
                            TextButton(onClick = { hide(t, true) }) { Text("Hide") }
                        }
                    }
                }
                1 -> {
                    item { Hint("Put a cover.jpg or folder.jpg in the album's Drive folder, then Rescan, or embed the art in the files.") }
                    items(noCover, key = { it.key }) { a -> HealthRow(a.title, "${a.artist} · ${a.tracks.firstOrNull()?.folder.orEmpty()}") {} }
                }
                2 -> {
                    item { Hint("Songs with the same title and artist (ignoring things like “(Remastered)” or “feat.”) and nearly the same length. Keep the best copy with one tap, or hide copies one by one.") }
                    dupes.forEach { group ->
                        item(key = "best" + group.first().id) {
                            val best = group.maxWith(bestCopy)
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                                TextButton(onClick = { group.filter { it.id != best.id }.forEach { hide(it, true) } }) {
                                    Text("Keep best: ${best.quality}")
                                }
                            }
                        }
                        items(group, key = { "d" + it.id }) { t ->
                            HealthRow("${t.title} · ${durationLabel(t.durationMs)}", "${t.quality} · ${t.folder}") {
                                TextButton(onClick = { hide(t, true) }) { Text("Hide") }
                            }
                        }
                        item(key = "sep" + group.first().id) { Spacer(Modifier.height(10.dp)) }
                    }
                }
                else -> {
                    item { Hint("Hidden songs are left out of the library, mixes and search. The files on Drive are untouched.") }
                    items(hidden, key = { "h" + it.id }) { t ->
                        HealthRow(t.title, t.folder) { TextButton(onClick = { hide(t, false) }) { Text("Unhide") } }
                    }
                }
            }
        }
    }
    editing?.let { t -> EditSongDialog(t) { editing = null } }
}

private val bracketed = Regex("""\s*[(\[【（].*?[)\]】）]""")
private val trailing = Regex("""\s+-\s+(.*remaster.*|.*version.*|.*mix.*|.*edit.*|.*live.*|.*mono.*|.*stereo.*)$""", RegexOption.IGNORE_CASE)
private val featuring = Regex("""\s+(feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
private val punct = Regex("""[^\p{L}\p{N}]+""")

/** A title or artist with the usual decorations stripped, for matching copies of one song. */
private fun core(s: String): String =
    s.replace(bracketed, "").replace(trailing, "").replace(featuring, "").replace(punct, " ").trim().lowercase()
        .ifEmpty { s.trim().lowercase() }

/** Likely duplicates: same core title and artist, lengths within 3 seconds of each other. */
private fun duplicateGroups(tracks: List<Track>): List<List<Track>> =
    tracks.filter { it.durationMs > 0 }
        .groupBy { core(it.title) to core(it.artist) }
        .values.filter { it.size > 1 }
        .flatMap { same ->
            // split by length, so a 3:30 single and a 9:00 extended mix stay apart
            val out = mutableListOf<MutableList<Track>>()
            for (t in same.sortedBy { it.durationMs }) {
                val last = out.lastOrNull()
                if (last != null && t.durationMs - last.last().durationMs <= 3000) last += t else out += mutableListOf(t)
            }
            out.filter { it.size > 1 }
        }

private val lossless = setOf("FLAC", "WAV", "AIFF", "AIF", "ALAC", "APE", "WV", "DSF", "DFF")

/** Which copy is better: lossless first, then bit depth, sample rate, then the bigger file. */
private val bestCopy = compareBy<Track>({ it.format in lossless }, { it.bits }, { it.sampleRate }, { it.size })

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
}

@Composable
private fun HealthRow(title: String, sub: String, actions: @Composable () -> Unit) {
    ListItem(
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Row { actions() } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

/**
 * Settings › Damaged files: check every music file on Drive for damage. Damaged files are
 * kept out of the library and listed here; replace them on Drive and Rescan to get them back.
 */
@Composable
fun DamagedFilesSection() {
    val app = LocalContext.current.app
    val damaged by app.library.damage.damaged.collectAsStateWithLifecycle()
    val progress by app.library.damage.progress.collectAsStateWithLifecycle()
    val tracks by app.library.tracks.collectAsStateWithLifecycle()
    var showAll by remember { mutableStateOf(false) }
    // only damage that still applies (a replaced file has a new version and is fine again)
    val current = remember(damaged, tracks) {
        val raw = app.library.rawTracks().associateBy { it.id }
        damaged.values.filter { d -> raw[d.id]?.modified == d.modified }.sortedBy { it.folder.lowercase() + "/" + it.name.lowercase() }
    }

    Column {
        Text(
            when {
                progress.running -> "Checking ${progress.done} of ${progress.total} files…"
                progress.lastRun > 0 -> "${current.size} damaged · last checked " +
                    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(progress.lastRun))
                current.isNotEmpty() -> "${current.size} damaged (found while playing)"
                else -> "Not checked yet"
            },
            style = MaterialTheme.typography.bodyLarge,
        )
        if (progress.running) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { if (progress.total > 0) progress.done.toFloat() / progress.total else 0f },
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            )
        }
        progress.error?.let { Text("Stopped: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Row(Modifier.padding(top = 6.dp)) {
            if (progress.running) {
                OutlinedButton(onClick = { app.library.damage.cancel() }) { Text("Stop") }
            } else {
                OutlinedButton(onClick = { app.library.damage.check(app.library.rawTracks()) }) { Text("Check all files for damage") }
                if (current.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { app.library.damage.check(app.library.rawTracks(), current.map { it.id }.toSet()) }) { Text("Re-check these") }
                }
            }
        }
        Text(
            "Reads the start and middle of every song on Drive (a few KB each) and sets aside files that are blank or don't start like real audio. " +
                "They're hidden from the library; to fix one, download it again, replace it in your Drive folder and Rescan.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (current.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            (if (showAll) current else current.take(5)).forEach { d ->
                ListItem(
                    headlineContent = { Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Column {
                            Text(d.folder, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(d.reason, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    trailingContent = { TextButton(onClick = { app.library.damage.release(d.id) }) { Text("Show anyway") } },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
            if (current.size > 5) TextButton(onClick = { showAll = !showAll }) {
                Text(if (showAll) "Show fewer" else "Show all ${current.size}")
            }
        }
    }
}

/** Settings rows: open the health check; back up or restore everything you've made. */
@Composable
fun MaintenanceSection() {
    val ctx = LocalContext.current
    val app = ctx.app
    val scope = rememberCoroutineScope()
    var health by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf<android.net.Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) confirmRestore = uri }

    Column {
        OutlinedButton(onClick = { health = true }, modifier = Modifier.fillMaxWidth()) { Text("Library health check") }
        Spacer(Modifier.height(8.dp))
        Row {
            OutlinedButton(onClick = {
                scope.launch {
                    val where = withContext(Dispatchers.IO) { runCatching { Backup.export(app) } }
                    Toast.makeText(ctx, where.fold({ "Saved to $it" }, { "Backup failed: ${it.message}" }), Toast.LENGTH_LONG).show()
                }
            }, modifier = Modifier.weight(1f)) { Text("Back up") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { picker.launch(arrayOf("application/json", "*/*")) }, modifier = Modifier.weight(1f)) { Text("Restore…") }
        }
        Text(
            "A backup holds your playlists and likes, EQ profiles, tag fixes, chosen lyrics, listening history and settings, " +
                "in Download/Phoenix Vinyl/Backup. Sign-ins and downloaded music aren't included.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    if (health) LibraryHealthSheet { health = false }
    confirmRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text("Restore this backup?") },
            text = { Text("Your current playlists, likes, EQ profiles, tag fixes, history and settings will be replaced by the backup's. The app restarts afterwards.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { Backup.restore(app, uri) } }
                        if (r.isFailure) { Toast.makeText(ctx, "Restore failed: ${r.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show(); return@launch }
                        // start fresh so everything is read from the restored files
                        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                        android.os.Process.killProcess(android.os.Process.myPid())
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("Cancel") } },
        )
    }
}


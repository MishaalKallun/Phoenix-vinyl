package com.personal.tunog.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import com.personal.tunog.app
import com.personal.tunog.library.durationLabel
import com.personal.tunog.lyrics.Lyrics
import com.personal.tunog.lyrics.LyricsHit
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Search the internet for this song's lyrics by any keywords, look before choosing, and
 * keep the right ones. A YouTube title like "The Fray - How To Save A Life (Official
 * Video)" often finds nothing, so the plainer readings of the title are offered as chips.
 */
@Composable
fun LyricsSearchSheet(item: MediaItem, durationMs: Long, onDismiss: () -> Unit) {
    val app = LocalContext.current.app
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val suggestions = remember(item.mediaId) { app.lyrics.suggestions(item) }
    var query by rememberSaveable(item.mediaId) { mutableStateOf(suggestions.firstOrNull().orEmpty()) }
    var searched by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<LyricsHit>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<LyricsHit?>(null) }
    var showPaste by remember { mutableStateOf(false) }
    var romajiOnly by rememberSaveable { mutableStateOf(false) }
    val durationSec = durationMs / 1000

    fun run(q: String) {
        val text = q.trim()
        if (text.isEmpty()) return
        query = text
        scope.launch {
            searching = true
            open = null
            results = app.lyrics.search(text, durationSec, romajiOnly)
            searched = text
            searching = false
        }
    }
    LaunchedEffect(item.mediaId) { run(query) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        HideStatusBarHere()
        LazyColumn(Modifier.fillMaxWidth().imePadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "head") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text("Search lyrics", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Searches LRCLIB and NetEase. Versions as long as this song are listed first.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = { Text("Song title or keywords") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { run(query) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "chips") {
                Text(
                    "Try",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 10.dp),
                )
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(suggestions) { s ->
                        SuggestionChip(onClick = { run(s) }, label = { Text(s, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 240.dp)) })
                    }
                }
            }
            item(key = "actions") {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.FilterChip(
                        selected = romajiOnly,
                        onClick = { romajiOnly = !romajiOnly; run(query) },
                        label = { Text("Romaji") },
                        modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                    )
                    TextButton(onClick = {
                        val uri = Uri.parse("https://www.google.com/search?q=" + Uri.encode("${query.ifBlank { suggestions.firstOrNull().orEmpty() }} lyrics"))
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Search the web")
                    }
                    TextButton(onClick = { showPaste = true }) {
                        Icon(Icons.Rounded.ContentPaste, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Paste lyrics")
                    }
                }
            }
            item(key = "status") {
                when {
                    searching -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                    results?.isEmpty() == true -> Text(
                        if (romajiOnly) "No romaji versions found for “$searched”. Try the Japanese title, or the title plus the artist."
                        else "Nothing found for “$searched”. Try fewer words — often just the song's title works best.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            items(results.orEmpty(), key = { it.source + ":" + it.id }) { hit ->
                HitRow(
                    hit, durationSec, expanded = open == hit,
                    onClick = { open = if (open == hit) null else hit },
                    onUse = {
                        scope.launch {
                            if (app.lyrics.use(item, hit)) onDismiss()
                            else Toast.makeText(context, "Couldn't download those lyrics", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }
    }

    if (showPaste) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPaste = false },
            icon = { Icon(Icons.Rounded.ContentPaste, null) },
            title = { Text("Paste lyrics") },
            text = {
                Column {
                    Text(
                        "Plain lyrics, or synced ones in LRC format ([01:23.45] line).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(text, { text = it }, minLines = 6, maxLines = 12, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = {
                    scope.launch {
                        if (app.lyrics.paste(item, text)) { showPaste = false; onDismiss() }
                        else Toast.makeText(context, "No lyrics found in that text", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Use") }
            },
            dismissButton = { TextButton(onClick = { showPaste = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun HitRow(hit: LyricsHit, durationSec: Long, expanded: Boolean, onClick: () -> Unit, onUse: () -> Unit) {
    val app = LocalContext.current.app
    val colors = MaterialTheme.colorScheme
    val lengthMatch = durationSec > 0 && hit.durationSec > 0 && abs(hit.durationSec - durationSec) <= 3
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (expanded) colors.surfaceContainerHigh else colors.surface.copy(alpha = 0f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(hit.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(hit.artist.ifBlank { null }, hit.album).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (hit.durationSec > 0) {
                Text(
                    durationLabel(hit.durationSec * 1000L),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (lengthMatch) colors.primary else colors.onSurfaceVariant,
                    fontWeight = if (lengthMatch) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tag(hit.source)
            when (hit.synced) {
                true -> Tag("Synced", strong = true)
                false -> Tag("Plain")
                null -> {}
            }
            if (lengthMatch) Tag("Same length", strong = true)
            if (hit.romaji != null) Tag("Romaji", strong = true)
        }
        AnimatedVisibility(expanded) {
            var state by remember(hit) { mutableStateOf<Lyrics?>(null) }
            var loading by remember(hit) { mutableStateOf(true) }
            LaunchedEffect(hit) { state = app.lyrics.fetch(hit); loading = false }
            Column(Modifier.padding(top = 10.dp)) {
                when {
                    loading -> CircularProgressIndicator(Modifier.size(24.dp))
                    state == null -> Text("These turned out empty.", style = MaterialTheme.typography.bodySmall, color = colors.error)
                    state!!.instrumental -> Text("♪ Instrumental", style = MaterialTheme.typography.bodyMedium)
                    else -> {
                        val l = state!!
                        Text(
                            (if (l.synced) "Synced · " else "Plain · ") + "${l.lines.size} lines" + (if (l.hasRomaji) " · with romaji" else ""),
                            style = MaterialTheme.typography.labelSmall, color = colors.primary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            l.lines.filter { it.text.isNotBlank() }.take(if (l.hasRomaji) 5 else 8)
                                .joinToString("\n") { if (it.romaji.isNullOrBlank()) it.text else it.text + "\n   " + it.romaji },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(colors.surfaceContainer).padding(10.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = onUse, enabled = !loading && state != null) { Text("Use these lyrics") }
            }
        }
    }
}

@Composable
private fun Tag(text: String, strong: Boolean = false) {
    val c = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = c,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(c.copy(alpha = 0.1f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

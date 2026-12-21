package com.personal.tunog.ui

import androidx.compose.foundation.horizontalScroll

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.tunog.app
import com.personal.tunog.history.SongStats
import com.personal.tunog.library.Album
import com.personal.tunog.library.Mixes
import com.personal.tunog.library.Track
import com.personal.tunog.playlist.PlaylistRepository
import java.util.Calendar

/** Starts "song radio" from a library song. */
fun startSongRadio(ctx: android.content.Context, player: PlayerUi?, seed: Track) {
    val app = ctx.app
    val list = Mixes.songRadio(seed, app.library.tracks.value, app.history.lastPlayed(), app.history.playCounts())
    player?.playList(list.map { it.toMediaItem() }, 0)
    Toast.makeText(ctx, "Radio from “${seed.title}” · ${list.size} songs", Toast.LENGTH_SHORT).show()
}

private data class Mix(val title: String, val subtitle: String, val art: Any?, val play: () -> Unit)

/** Library › For you: quick mixes, what you played lately, and a peek at your stats. */
@Composable
fun ForYouTab(
    tracks: List<Track>,
    albums: List<Album>,
    player: PlayerUi?,
    onPlaylist: (String) -> Unit,
    onFolders: () -> Unit,
    onStats: () -> Unit,
) {
    val ctx = LocalContext.current
    val app = ctx.app
    val plays by app.history.plays.collectAsStateWithLifecycle()
    val lists by app.playlists.playlists.collectAsStateWithLifecycle()
    val byId = remember(tracks) { tracks.associateBy { it.id } }
    val liked = lists.firstOrNull { it.id == PlaylistRepository.LIKED }
    val current = player?.item?.mediaId?.takeIf { it.startsWith("drive:") }?.let { byId[it.removePrefix("drive:")] }

    fun play(ts: List<Track>, shuffle: Boolean = false) {
        if (ts.isEmpty()) { Toast.makeText(ctx, "Nothing to play yet", Toast.LENGTH_SHORT).show(); return }
        player?.playList(ts.map { it.toMediaItem() }, if (shuffle) ts.indices.random() else 0, shuffled = shuffle)
    }

    val mixes = buildList {
        if (current != null) add(Mix("Radio: ${current.title}", "Songs like the one playing", current.artPath) { startSongRadio(ctx, player, current) })
        if (liked != null && liked.entries.isNotEmpty()) add(Mix("Liked songs", songs(liked.entries.size), liked.art) {
            player?.playList(liked.entries.map { it.toMediaItem(byId) }, 0)
        })
        val counts = app.history.playCounts()
        if (counts.isNotEmpty()) add(Mix("Most played", "Your favourites by plays", Mixes.mostPlayed(byId, counts, 1).firstOrNull()?.artPath) {
            play(Mixes.mostPlayed(byId, app.history.playCounts()))
        })
        add(Mix("Recently added", "Newest in your Drive", Mixes.recentlyAdded(tracks, 1).firstOrNull()?.artPath) { play(Mixes.recentlyAdded(tracks)) })
        add(Mix("Not played in a while", "Rediscover forgotten songs", null) { play(Mixes.notPlayedInAWhile(tracks, app.history.lastPlayed())) })
        add(Mix("Random album", "Let the crate decide", null) {
            Mixes.randomAlbum(albums)?.let { a ->
                player?.playList(a.tracks.map { it.toMediaItem() }, 0)
                Toast.makeText(ctx, "Playing ${a.title}", Toast.LENGTH_SHORT).show()
            }
        })
        add(Mix("Shuffle everything", songs(tracks.size), null) { play(tracks, shuffle = true) })
    }

    // last songs heard, each once
    val recent = remember(plays) { plays.distinctBy { it.entry.mediaId }.take(15) }
    val week = remember(plays) { app.history.songStats(startOfWeek()) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { SectionTitle("Mixes") }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(mixes) { m -> MixCard(m) }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onFolders) { Icon(Icons.Rounded.Folder, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Folders") }
                OutlinedButton(onClick = onStats) { Text("Your stats") }
            }
        }
        item {
            SectionTitle("This week")
            val ms = week.sumOf { it.listenedMs }
            val top = week.groupBy { it.entry.artist }.maxByOrNull { (_, s) -> s.sumOf { it.plays } }?.key
            Text(
                if (week.isEmpty()) "Nothing played yet this week."
                else "${hoursMinutes(ms)} listened · ${week.sumOf { it.plays }} plays" + (top?.let { " · mostly $it" } ?: ""),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (recent.isNotEmpty()) item { SectionTitle("Recently played") }
        itemsIndexed(recent, key = { _, p -> "r" + p.entry.mediaId }) { i, p ->
            val t = byId[p.entry.id]
            ListItem(
                headlineContent = { Text(p.entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(p.entry.artist + " · " + ago(p.at), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingContent = { Artwork(t?.artPath ?: p.entry.art, Modifier.size(48.dp)) },
                trailingContent = { MoreMenu(items = { listOf(p.entry.toMediaItem(byId)) }) },
                modifier = Modifier.clickable { player?.playList(recent.map { it.entry.toMediaItem(byId) }, i) },
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun MixCard(m: Mix) {
    Column(Modifier.width(140.dp).clickable(onClick = m.play)) {
        Box(
            Modifier.size(140.dp).clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (m.art != null) Artwork(m.art, Modifier.size(140.dp), corner = 10)
            else SpinningMedium(null, false, 72.dp)
        }
        Spacer(Modifier.height(6.dp))
        Text(m.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(m.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Browse the music folder exactly as it's organized on Drive. */
@Composable
fun FolderScreen(path: String, tracks: List<Track>, player: PlayerUi?, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val f = remember(path, tracks) { Mixes.folder(tracks, path) }
    val all = remember(path, tracks) {
        val prefix = if (path.isEmpty()) "" else "$path/"
        tracks.filter { path.isEmpty() || it.folder == path || it.folder.startsWith(prefix) }
            .sortedWith(compareBy({ it.folder.lowercase() }, { it.discNo }, { it.trackNo }, { it.fileName.lowercase() }))
            .map { it.toMediaItem() }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    Column {
                        Text(f.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(path.takeIf { it.contains('/') }?.substringBeforeLast('/'), songs(f.total)).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Box(Modifier.padding(start = 12.dp, top = 8.dp)) { PlayRow(all, player) }
            }
        }
        items(f.folders, key = { "f$it" }) { sub ->
            val count = remember(sub, tracks) { tracks.count { it.folder == sub || it.folder.startsWith("$sub/") } }
            val art = remember(sub, tracks) { tracks.firstOrNull { (it.folder == sub || it.folder.startsWith("$sub/")) && it.artPath != null }?.artPath }
            ListItem(
                headlineContent = { Text(sub.substringAfterLast('/'), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(songs(count)) },
                leadingContent = {
                    if (art != null) Artwork(art, Modifier.size(48.dp))
                    else Icon(Icons.Rounded.Folder, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                },
                modifier = Modifier.clickable { onOpen(sub) },
            )
        }
        itemsIndexed(f.songs, key = { _, t -> "s" + t.id }) { i, t ->
            TrackRow(t, showArt = false, playing = player?.item?.mediaId == "drive:${t.id}") {
                player?.playList(f.songs.map { it.toMediaItem() }, i)
            }
        }
    }
}

/** Your listening, by week, month or all time. */
@Composable
fun StatsScreen(tracks: List<Track>, player: PlayerUi?, onBack: () -> Unit) {
    val app = LocalContext.current.app
    val plays by app.history.plays.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableIntStateOf(0) }
    val since = when (period) { 0 -> startOfWeek(); 1 -> System.currentTimeMillis() - 30L * 24 * 3600 * 1000; else -> 0L }
    val stats = remember(plays, period) { if (period == 3) emptyList() else app.history.songStats(since) }
    val byId = remember(tracks) { tracks.associateBy { it.id } }
    val artists = remember(stats) {
        stats.groupBy { it.entry.artist }.map { (a, s) -> Triple(a, s.sumOf { it.plays }, s.sumOf { it.listenedMs }) }.sortedByDescending { it.second }.take(10)
    }
    val albums = remember(stats, byId) {
        stats.mapNotNull { s -> byId[s.entry.id]?.let { it to s } }
            .groupBy { it.first.album }
            .map { (album, l) -> Triple(album, l.first().first, l.sumOf { it.second.plays }) }
            .sortedByDescending { it.third }.take(10)
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Your stats", style = MaterialTheme.typography.titleLarge)
            }
            Row(
                Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("This week", "30 days", "All time", "Year in review").forEachIndexed { i, l -> FilterChip(selected = period == i, onClick = { period = i }, label = { Text(l) }) }
            }
            if (period == 3) {
                YearReview(plays, tracks, player)
                return@item
            }
            Text(
                "${hoursMinutes(stats.sumOf { it.listenedMs })} listened · ${stats.sumOf { it.plays }} plays · ${songs(stats.size)}",
                style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(16.dp),
            )
        }
        if (stats.isEmpty() && period != 3) item {
            Text("Nothing played in this period yet. Songs count once you've heard 30 seconds.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
        }
        if (stats.isNotEmpty()) item { SectionTitle("Top songs") }
        itemsIndexed(stats.take(10), key = { _, s -> "s" + s.entry.mediaId }) { i, s -> StatRow(i + 1, s, byId, player, stats) }
        if (artists.isNotEmpty()) item { SectionTitle("Top artists") }
        itemsIndexed(artists, key = { _, a -> "a" + a.first }) { i, (a, n, ms) ->
            ListItem(
                headlineContent = { Text(a.ifBlank { "Unknown artist" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text("$n plays · ${hoursMinutes(ms)}") },
                leadingContent = { Rank(i + 1) },
            )
        }
        if (albums.isNotEmpty()) item { SectionTitle("Top albums") }
        itemsIndexed(albums, key = { _, a -> "al" + a.first }) { i, (album, t, n) ->
            ListItem(
                headlineContent = { Text(album, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text("${t.albumArtist ?: t.artist} · $n plays", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingContent = { Row(verticalAlignment = Alignment.CenterVertically) { Rank(i + 1); Artwork(t.artPath, Modifier.size(44.dp)) } },
            )
        }
    }
}

@Composable
private fun StatRow(rank: Int, s: SongStats, byId: Map<String, Track>, player: PlayerUi?, all: List<SongStats>) {
    ListItem(
        headlineContent = { Text(s.entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text("${s.entry.artist} · ${s.plays} plays", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = { Row(verticalAlignment = Alignment.CenterVertically) { Rank(rank); Artwork(byId[s.entry.id]?.artPath ?: s.entry.art, Modifier.size(44.dp)) } },
        modifier = Modifier.clickable { player?.playList(all.take(10).map { it.entry.toMediaItem(byId) }, rank - 1) },
    )
}

@Composable
private fun Rank(n: Int) {
    Text("$n", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(28.dp))
}

private fun startOfWeek(): Long = Calendar.getInstance().apply {
    set(Calendar.DAY_OF_WEEK, firstDayOfWeek); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun hoursMinutes(ms: Long): String {
    val m = ms / 60_000
    return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
}

private fun ago(t: Long): String {
    val d = System.currentTimeMillis() - t
    return when {
        d < 60_000 -> "just now"
        d < 3_600_000 -> "${d / 60_000} min ago"
        d < 86_400_000 -> "${d / 3_600_000} h ago"
        d < 7 * 86_400_000L -> "${d / 86_400_000} d ago"
        else -> java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(t))
    }
}


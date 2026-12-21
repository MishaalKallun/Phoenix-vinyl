package com.personal.tunog.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.tunog.history.Play
import com.personal.tunog.library.Track
import java.util.Calendar

/** What a year of listening adds up to. */
private class YearSummary(
    val year: Int,
    val ms: Long,
    val plays: Int,
    val songs: Int,
    val artists: Int,
    val discovered: Int,
    val topSongs: List<Pair<Play, Int>>,
    val topArtists: List<Pair<String, Int>>,
    val topAlbums: List<Triple<String, Track, Int>>,
    val months: IntArray,
    val hours: IntArray,
    val streak: Int,
    val busiestDay: Pair<Long, Int>?,
)

private fun summarize(all: List<Play>, year: Int, byId: Map<String, Track>): YearSummary {
    val cal = Calendar.getInstance()
    fun yearOf(t: Long) = cal.apply { timeInMillis = t }.get(Calendar.YEAR)
    val ps = all.filter { yearOf(it.at) == year }
    // songs first heard this year: their earliest listen ever falls in it
    val firstEver = HashMap<String, Long>()
    for (p in all) firstEver.merge(p.entry.mediaId, p.at) { a, b -> minOf(a, b) }
    val bySong = ps.groupBy { it.entry.mediaId }
    val months = IntArray(12)
    val hours = IntArray(24)
    val days = HashMap<Long, Int>()
    for (p in ps) {
        cal.timeInMillis = p.at
        months[cal.get(Calendar.MONTH)] += 1
        hours[cal.get(Calendar.HOUR_OF_DAY)] += 1
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        days.merge(cal.timeInMillis, 1, Int::plus)
    }
    // longest run of days in a row with music
    var streak = 0
    var run = 0
    var prev: Long? = null
    for (d in days.keys.sorted()) {
        run = if (prev != null && (d - prev) in 82_800_000L..90_000_000L) run + 1 else 1 // a day, give or take DST
        streak = maxOf(streak, run)
        prev = d
    }
    return YearSummary(
        year = year,
        ms = ps.sumOf { it.listenedMs },
        plays = ps.size,
        songs = bySong.size,
        artists = ps.map { it.entry.artist }.distinct().size,
        discovered = bySong.keys.count { id -> firstEver[id]?.let { yearOf(it) == year } == true },
        topSongs = bySong.values.map { it.first() to it.size }.sortedByDescending { it.second }.take(25),
        topArtists = ps.groupingBy { it.entry.artist.ifBlank { "Unknown artist" } }.eachCount().entries
            .sortedByDescending { it.value }.take(5).map { it.key to it.value },
        topAlbums = ps.mapNotNull { p -> byId[p.entry.id]?.let { it to p } }.groupBy { it.first.albumKey }
            .map { (_, l) -> Triple(l.first().first.album, l.first().first, l.size) }
            .sortedByDescending { it.third }.take(5),
        months = months,
        hours = hours,
        streak = streak,
        busiestDay = days.maxByOrNull { it.value }?.let { it.key to it.value },
    )
}

private val MONTHS = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")

private fun hoursLabel(ms: Long): String {
    val h = ms / 3_600_000
    val m = (ms / 60_000) % 60
    return if (h > 0) "$h h $m min" else "$m min"
}

private fun timeOfDay(hours: IntArray): String {
    if (hours.sum() == 0) return ""
    val parts = listOf("an early bird" to (5..10), "a daytime listener" to (11..16), "an evening listener" to (17..21), "a night owl" to listOf(22, 23, 0, 1, 2, 3, 4))
    val best = parts.maxBy { (_, range) -> range.sumOf { hours[it] } }
    return "You're ${best.first}"
}

/** The year-in-review page, shown inside Your stats. */
@Composable
fun YearReview(plays: List<Play>, tracks: List<Track>, player: PlayerUi?) {
    val years = remember(plays) {
        val cal = Calendar.getInstance()
        plays.map { cal.apply { timeInMillis = it.at }.get(Calendar.YEAR) }.distinct().sortedDescending()
    }
    val thisYear = Calendar.getInstance().get(Calendar.YEAR)
    var year by rememberSaveable { mutableIntStateOf(years.firstOrNull() ?: thisYear) }
    val byId = remember(tracks) { tracks.associateBy { it.id } }
    val s = remember(plays, year, byId) { summarize(plays, year, byId) }
    val primary = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.onSurfaceVariant

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (years.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            years.forEach { y -> FilterChip(selected = y == year, onClick = { year = y }, label = { Text("$y") }) }
        }
        if (s.plays == 0) {
            Text("Nothing played in $year yet.", color = dim, modifier = Modifier.padding(vertical = 16.dp))
            return@Column
        }
        Text(
            "Your $year in music", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 12.dp),
        )
        if (year == thisYear) Text("So far — the year isn't over yet.", style = MaterialTheme.typography.bodySmall, color = dim)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigNumber(hoursLabel(s.ms), "listening", Modifier.weight(1f))
            BigNumber("${s.plays}", "plays", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigNumber("${s.songs}", "different songs", Modifier.weight(1f))
            BigNumber("${s.artists}", "artists", Modifier.weight(1f))
            BigNumber("${s.discovered}", "new to you", Modifier.weight(1f))
        }

        // the song of the year
        s.topSongs.firstOrNull()?.let { (p, n) ->
            Label("Song of the year")
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(16.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(byId[p.entry.id]?.artPath ?: p.entry.art, Modifier.size(84.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(p.entry.artist, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("played $n times", color = primary, style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { player?.playList(s.topSongs.map { it.first.entry.toMediaItem(byId) }, 0) }) {
                Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Play your top ${s.topSongs.size} of $year")
            }
        }

        if (s.topArtists.isNotEmpty()) {
            Label("Top artists")
            s.topArtists.forEachIndexed { i, (a, n) -> RankLine(i + 1, a, "$n plays") }
        }
        if (s.topAlbums.isNotEmpty()) {
            Label("Top albums")
            s.topAlbums.forEachIndexed { i, (album, t, n) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", color = primary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(28.dp))
                    Artwork(t.artPath, Modifier.size(40.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(album, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(t.albumArtist ?: t.artist, color = dim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("$n", color = dim)
                }
            }
        }

        Label("Month by month")
        Bars(s.months, MONTHS, Modifier.fillMaxWidth().height(110.dp))
        val best = s.months.indices.maxBy { s.months[it] }
        Text(
            "Most music in " + java.text.DateFormatSymbols().months[best] + " (${s.months[best]} plays)",
            style = MaterialTheme.typography.bodySmall, color = dim,
        )

        Label("Time of day")
        Bars(s.hours, List(24) { if (it % 6 == 0) "$it" else "" }, Modifier.fillMaxWidth().height(90.dp))
        Text(timeOfDay(s.hours), style = MaterialTheme.typography.bodySmall, color = dim)

        Label("Habits")
        if (s.streak > 1) Text("Longest streak: ${s.streak} days in a row with music")
        s.busiestDay?.let { (day, n) ->
            Text("Busiest day: " + java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG).format(java.util.Date(day)) + " ($n songs)")
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun BigNumber(value: String, label: String, modifier: Modifier) {
    Column(
        modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
}

@Composable
private fun RankLine(rank: Int, name: String, right: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$rank", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(28.dp))
        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(right, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A plain bar chart with a label under each bar. */
@Composable
private fun Bars(values: IntArray, labels: List<String>, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val n = values.size
            val slot = size.width / n
            val w = slot * 0.7f
            values.forEachIndexed { i, v ->
                val x = i * slot + (slot - w) / 2
                drawRoundRect(track, Offset(x, 0f), Size(w, size.height), CornerRadius(w / 4))
                val h = size.height * v / max
                if (v > 0) drawRoundRect(color, Offset(x, size.height - h), Size(w, h), CornerRadius(w / 4))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { l ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(l, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

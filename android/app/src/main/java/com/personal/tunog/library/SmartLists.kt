package com.personal.tunog.library

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.UUID

/**
 * Smart playlists: saved rules instead of saved songs, so they keep themselves up to date
 * ("Liked FLACs I haven't heard in a month", "24-bit only", "Added this week").
 */
data class SmartList(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val likedOnly: Boolean = false,
    /** File types to include, e.g. FLAC, MP3. Empty = any. */
    val formats: Set<String> = emptySet(),
    val minBits: Int = 0,
    val minRate: Int = 0,
    /** Only files added to Drive within this many days (0 = any time). */
    val addedDays: Int = 0,
    /** Only songs not heard for this many days, or never (0 = no rule). */
    val notPlayedDays: Int = 0,
    val minPlays: Int = 0,
    val yearFrom: Int = 0,
    val yearTo: Int = 0,
    /** Artist, album or folder contains this (case-insensitive). */
    val text: String = "",
    val order: Order = Order.Shuffle,
    /** At most this many songs (0 = all). */
    val limit: Int = 0,
) {
    enum class Order(val label: String) { Shuffle("Shuffled"), Title("Title A–Z"), Added("Recently added"), Played("Most played"), Year("Year, newest") }

    /** A one-line description of the rules, e.g. "Liked · FLAC · 24-bit · not played in 30 days". */
    fun summary(): String = listOfNotNull(
        "Liked".takeIf { likedOnly },
        formats.sorted().joinToString("/").takeIf { formats.isNotEmpty() },
        "$minBits-bit+".takeIf { minBits > 0 },
        "${rateLabel(minRate)}+".takeIf { minRate > 0 },
        "added in $addedDays days".takeIf { addedDays > 0 },
        "not played in $notPlayedDays days".takeIf { notPlayedDays > 0 },
        "played $minPlays+ times".takeIf { minPlays > 0 },
        when {
            yearFrom > 0 && yearTo > 0 -> "$yearFrom–$yearTo"
            yearFrom > 0 -> "from $yearFrom"
            yearTo > 0 -> "until $yearTo"
            else -> null
        },
        "“$text”".takeIf { text.isNotBlank() },
        "max $limit".takeIf { limit > 0 },
    ).ifEmpty { listOf("All songs") }.joinToString(" · ")

    /** The songs that match right now. */
    fun evaluate(tracks: List<Track>, likedIds: Set<String>, plays: Map<String, Int>, lastPlayed: Map<String, Long>): List<Track> {
        val now = System.currentTimeMillis()
        val addedCutoff = if (addedDays > 0) Instant.ofEpochMilli(now - addedDays * DAY).toString() else ""
        val heardCutoff = now - notPlayedDays * DAY
        val needle = text.trim().lowercase()
        val matched = tracks.filter { t ->
            val id = "drive:${t.id}"
            (!likedOnly || id in likedIds) &&
                (formats.isEmpty() || t.format in formats) &&
                (minBits == 0 || t.bits >= minBits) &&
                (minRate == 0 || t.sampleRate >= minRate) &&
                (addedDays == 0 || t.modified >= addedCutoff) &&
                (notPlayedDays == 0 || (lastPlayed[id] ?: 0L) < heardCutoff) &&
                (minPlays == 0 || (plays[id] ?: 0) >= minPlays) &&
                (yearFrom == 0 || t.year >= yearFrom) &&
                (yearTo == 0 || (t.year in 1..yearTo)) &&
                (needle.isEmpty() || needle in t.artist.lowercase() || needle in t.album.lowercase() ||
                    needle in (t.albumArtist ?: "").lowercase() || needle in t.folder.lowercase())
        }
        val ordered = when (order) {
            Order.Shuffle -> matched.shuffled()
            Order.Title -> matched.sortedBy { it.title.lowercase() }
            Order.Added -> matched.sortedByDescending { it.modified }
            Order.Played -> matched.sortedByDescending { plays["drive:${it.id}"] ?: 0 }
            Order.Year -> matched.sortedWith(compareByDescending<Track> { it.year }.thenBy { it.album.lowercase() }.thenBy { it.trackNo })
        }
        return if (limit > 0) ordered.take(limit) else ordered
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("liked", likedOnly)
        .put("formats", JSONArray(formats.toList()))
        .put("bits", minBits).put("rate", minRate).put("added", addedDays).put("unplayed", notPlayedDays)
        .put("plays", minPlays).put("from", yearFrom).put("to", yearTo).put("text", text)
        .put("order", order.name).put("limit", limit)

    companion object {
        private const val DAY = 24L * 3600 * 1000

        fun fromJson(o: JSONObject) = SmartList(
            id = o.getString("id"), name = o.getString("name"), likedOnly = o.optBoolean("liked"),
            formats = o.optJSONArray("formats")?.let { a -> List(a.length()) { a.getString(it) }.toSet() } ?: emptySet(),
            minBits = o.optInt("bits"), minRate = o.optInt("rate"), addedDays = o.optInt("added"),
            notPlayedDays = o.optInt("unplayed"), minPlays = o.optInt("plays"),
            yearFrom = o.optInt("from"), yearTo = o.optInt("to"), text = o.optString("text"),
            order = runCatching { Order.valueOf(o.optString("order")) }.getOrDefault(Order.Shuffle),
            limit = o.optInt("limit"),
        )

        /** Ready-made ones offered the first time. */
        val starters = listOf(
            SmartList(name = "Hi-res only", minBits = 24),
            SmartList(name = "Liked, not heard in a month", likedOnly = true, notPlayedDays = 30),
            SmartList(name = "Added this month", addedDays = 30, order = Order.Added),
        )
    }
}

class SmartListStore(context: Context) {
    private val file = File(context.filesDir, FILE)
    private val _lists = MutableStateFlow(load())
    val lists: StateFlow<List<SmartList>> = _lists.asStateFlow()

    fun save(list: SmartList) {
        val cur = _lists.value
        _lists.value = if (cur.any { it.id == list.id }) cur.map { if (it.id == list.id) list else it } else cur + list
        write()
    }

    fun delete(id: String) {
        _lists.value = _lists.value.filterNot { it.id == id }
        write()
    }

    private fun load(): List<SmartList> = runCatching {
        val a = JSONArray(file.readText())
        List(a.length()) { SmartList.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun write() = runCatching {
        file.writeText(JSONArray(_lists.value.map { it.toJson() }).toString())
    }

    companion object { const val FILE = "smartlists.json" }
}

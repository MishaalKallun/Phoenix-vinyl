package com.personal.tunog.riding

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(val lat: Double, val lon: Double)

data class Place(val name: String, val detail: String, val at: LatLon)

/** One turn of a route: where it is and what to do there. */
data class Turn(val at: LatLon, val type: String, val modifier: String, val road: String, val exit: Int) {
    /** "Turn right onto Main Street", "Take the 2nd exit", "Arrive". */
    fun spoken(): String {
        val onto = if (road.isNotBlank()) " onto $road" else ""
        return when (type) {
            "arrive" -> "You have arrived"
            "roundabout", "rotary", "roundabout turn" ->
                if (exit > 0) "At the roundabout, take the ${ordinal(exit)} exit$onto" else "Go through the roundabout$onto"
            "fork" -> "Keep ${side()}$onto"
            "merge" -> "Merge$onto"
            "on ramp" -> "Take the ramp$onto"
            "off ramp" -> "Take the exit$onto"
            "end of road" -> "At the end of the road, turn ${side()}$onto"
            "continue", "new name" -> if (modifier == "straight" || modifier.isBlank()) "Continue$onto" else "Bear ${side()}$onto"
            else -> when (modifier) {
                "uturn" -> "Make a U-turn$onto"
                "straight" -> "Go straight$onto"
                "slight left", "slight right" -> "Bear ${side()}$onto"
                "sharp left", "sharp right" -> "Turn sharp ${side()}$onto"
                else -> "Turn ${side()}$onto"
            }
        }
    }

    /** For the big turn card, where the arrow already shows which way: the road, or the exit to take. */
    fun short(): String {
        val out = if ((type.startsWith("roundabout") || type == "rotary") && exit > 0) "Exit $exit" else ""
        return listOf(out, road).filter { it.isNotBlank() }.joinToString(", ").ifEmpty { spoken() }
    }

    private fun side() = if ("left" in modifier) "left" else if ("right" in modifier) "right" else "straight"
    private fun ordinal(n: Int) = when (n) { 1 -> "first"; 2 -> "second"; 3 -> "third"; 4 -> "fourth"; 5 -> "fifth"; else -> "${n}th" }
}

class Route(val to: Place, val path: List<LatLon>, val turns: List<Turn>, val meters: Double, val seconds: Double) {
    /** How far along the way each point of [path] is, in metres. */
    private val along = DoubleArray(path.size).also { a -> for (i in 1 until path.size) a[i] = a[i - 1] + RideRoute.distance(path[i - 1], path[i]) }

    /** The whole way, measured along [path]. */
    val length: Double = along.lastOrNull() ?: 0.0

    /** How far along the way each turn is. The turns are in order, so each is looked for after the last. */
    val turnAt: DoubleArray = DoubleArray(turns.size).also { at ->
        var from = 0
        for ((n, t) in turns.withIndex()) {
            if (path.isEmpty()) break
            var best = from
            var bestD = Double.MAX_VALUE
            for (i in from until path.size) {
                val d = RideRoute.distance(path[i], t.at)
                if (d < bestD) { bestD = d; best = i }
                if (d < 1) break // the way goes through its turns, so this is it
            }
            from = best
            at[n] = along[best]
        }
    }

    /** Where you are on the way: [along] it in metres, how far [off] it, and the nearest point [on] it (after path point [index]). */
    class Spot(val along: Double, val off: Double, val on: LatLon, val index: Int)

    /**
     * The nearest place on the way to [p]. Where the way passes the same spot twice, the one
     * that carries on from [last] (metres along) wins.
     */
    fun spot(p: LatLon, last: Double?): Spot? {
        if (path.size < 2) return null
        val k = cos(Math.toRadians(p.lat)) * 111_320
        var best: Spot? = null
        var bestCost = Double.MAX_VALUE
        for (i in 0 until path.size - 1) {
            val a = path[i]; val b = path[i + 1]
            // flat projection in metres around p; fine over a few hundred metres
            val ax = (a.lon - p.lon) * k; val ay = (a.lat - p.lat) * 110_540
            val dx = (b.lon - a.lon) * k; val dy = (b.lat - a.lat) * 110_540
            val len = dx * dx + dy * dy
            val t = if (len == 0.0) 0.0 else (-(ax * dx + ay * dy) / len).coerceIn(0.0, 1.0)
            val x = ax + t * dx; val y = ay + t * dy
            val off = sqrt(x * x + y * y)
            if (off >= bestCost) continue
            val at = along[i] + (along[i + 1] - along[i]) * t
            val cost = off + if (last == null) 0.0 else abs(at - last) * 0.05
            if (cost < bestCost) {
                bestCost = cost
                best = Spot(at, off, LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t), i)
            }
        }
        return best
    }

    /** What's left of the way from [s], for drawing. */
    fun ahead(s: Spot): List<LatLon> = ArrayList<LatLon>(path.size - s.index).apply { add(s.on); addAll(path.subList(s.index + 1, path.size)) }
}

/**
 * Finding places and routes, from OpenStreetMap's free services: Nominatim to look up a place
 * by name and OSRM to work out the way there. Only the place you ask for and your position
 * are sent, at the moment you ask; there is no live traffic.
 */
object RideRoute {
    private const val AGENT = "PhoenixVinyl/0.1 (personal music player; driving mode)"

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", AGENT)
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        try {
            if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    /** Places matching [query], the nearest to [near] first. */
    suspend fun search(query: String, near: LatLon?): List<Place> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query, "UTF-8")
        val bias = near?.let {
            val d = 0.6
            "&viewbox=${it.lon - d},${it.lat + d},${it.lon + d},${it.lat - d}"
        } ?: ""
        val arr = JSONArray(get("https://nominatim.openstreetmap.org/search?q=$q&format=jsonv2&limit=8&addressdetails=0$bias"))
        val places = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val full = o.optString("display_name")
            val name = o.optString("name").ifBlank { full.substringBefore(',') }
            Place(name, full.substringAfter(", ", "").take(80), LatLon(o.getString("lat").toDouble(), o.getString("lon").toDouble()))
        }
        if (near == null) places else places.sortedBy { distance(near, it.at) }
    }

    /** The way from [from] to [to] by road. */
    suspend fun route(from: LatLon, to: Place): Route = withContext(Dispatchers.IO) {
        val url = "https://router.project-osrm.org/route/v1/driving/${from.lon},${from.lat};${to.at.lon},${to.at.lat}" +
            "?overview=full&geometries=geojson&steps=true"
        val r = JSONObject(get(url)).getJSONArray("routes").getJSONObject(0)
        val coords = r.getJSONObject("geometry").getJSONArray("coordinates")
        val path = (0 until coords.length()).map { val p = coords.getJSONArray(it); LatLon(p.getDouble(1), p.getDouble(0)) }
        val turns = ArrayList<Turn>()
        val legs = r.getJSONArray("legs")
        for (l in 0 until legs.length()) {
            val steps = legs.getJSONObject(l).getJSONArray("steps")
            for (s in 0 until steps.length()) {
                val st = steps.getJSONObject(s)
                val m = st.getJSONObject("maneuver")
                val type = m.optString("type")
                if (type == "depart") continue
                val loc = m.getJSONArray("location")
                turns += Turn(
                    LatLon(loc.getDouble(1), loc.getDouble(0)), type, m.optString("modifier"),
                    st.optString("name").ifBlank { st.optString("ref") }, m.optInt("exit", 0),
                )
            }
        }
        Route(to, path, turns, r.getDouble("distance"), r.getDouble("duration"))
    }

    /** Metres between two points. */
    fun distance(a: LatLon, b: LatLon): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2).let { it * it } + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).let { it * it }
        return 2 * r * atan2(sqrt(h), sqrt(1 - h))
    }

    /** "300 metres", "1.2 kilometres", for speaking. */
    fun spokenDistance(m: Double): String = when {
        m < 1000 -> "${((m / 50).roundToInt() * 50).coerceAtLeast(50)} metres"
        else -> String.format(java.util.Locale.US, "%.1f kilometres", m / 1000).replace(".0 ", " ")
    }

    /** "300 m", "1.2 km", for the screen. */
    fun shortDistance(m: Double): String = when {
        m < 1000 -> "${((m / 10).roundToInt() * 10)} m"
        else -> String.format(java.util.Locale.US, "%.1f km", m / 1000)
    }

    /** "9 min", "1 h 20 min", for the screen. */
    fun shortTime(seconds: Double): String {
        val min = (seconds / 60).roundToInt().coerceAtLeast(1)
        return if (min < 60) "$min min" else "${min / 60} h ${min % 60} min"
    }

    fun spokenTime(seconds: Double): String {
        val min = (seconds / 60).roundToInt().coerceAtLeast(1)
        return if (min == 1) "1 minute" else if (min < 60) "$min minutes" else "${min / 60} hour${if (min < 120) "" else "s"} ${min % 60} minutes"
    }
}

package com.personal.tunog.riding

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

/** A way you rode and kept. [matched] once its turns have been worked out, which needs internet. */
class SavedRoute(
    val id: String, val name: String, val savedAt: Long,
    val path: List<LatLon>, val turns: List<Turn>, val seconds: Double, val matched: Boolean,
) {
    /** The whole of it, from its first point to its last. */
    val whole: Route by lazy { Route(Place(name, "", path.last()), path, turns.ifEmpty { listOf(end()) }, 0.0, seconds) }
    val meters: Double get() = whole.length

    private fun end() = Turn(path.last(), "arrive", "", "", 0)

    fun with(name: String = this.name, turns: List<Turn> = this.turns, matched: Boolean = this.matched) =
        SavedRoute(id, name, savedAt, path, turns, seconds, matched)

    /**
     * Where to join it from [p]: wherever is nearest, but at its start when that's about as near,
     * or when only the last bit would be left (standing at the office with the way to the office).
     * With [after] (metres along), only what comes after that counts: you've already ridden the rest.
     */
    fun join(p: LatLon, after: Double? = null): Route.Spot {
        val start = Route.Spot(0.0, RideRoute.distance(p, path.first()), path.first(), 0)
        if (after != null) {
            var best: Route.Spot? = null
            for (i in path.indices) {
                if (whole.along(i) < after) continue
                val d = RideRoute.distance(p, path[i])
                if (best == null || d < best.off) best = Route.Spot(whole.along(i), d, path[i], i)
            }
            return best ?: Route.Spot(whole.length, RideRoute.distance(p, path.last()), path.last(), path.lastIndex)
        }
        val near = whole.spot(p, null) ?: return start
        if (whole.length - near.along < maxOf(300.0, whole.length * 0.1)) return start
        return if (near.off > ON_IT && start.off < near.off + 300) start else near
    }

    /** The way from [here] along this route: [lead] gets you to where it's [joined], if you aren't on it. */
    fun from(here: LatLon, joined: Route.Spot, lead: Route?): Route {
        val rest = whole.ahead(joined)
        val before = lead?.path ?: listOf(here)
        val turns = lead?.turns.orEmpty().filter { it.type != "arrive" } +
            whole.turns.filterIndexed { i, _ -> whole.turnAt[i] > joined.along + 5 || i == whole.turns.lastIndex }
        val share = if (whole.length > 0) (whole.length - joined.along) / whole.length else 0.0
        return Route(
            Place(name, "", path.last()), before + rest, turns, 0.0, (lead?.seconds ?: 0.0) + seconds * share,
            forCars = lead?.forCars == true, own = this, joined = joined.along,
        )
    }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("savedAt", savedAt)
        .put("seconds", seconds).put("matched", matched).put("path", RideRoute.encode(path))
        .put("turns", JSONArray().apply {
            turns.forEach { put(JSONObject().put("lat", it.at.lat).put("lon", it.at.lon).put("type", it.type).put("modifier", it.modifier).put("road", it.road).put("exit", it.exit)) }
        })

    companion object {
        /** Closer than this and you're on it, in metres. */
        const val ON_IT = 60.0

        fun of(o: JSONObject): SavedRoute {
            val t = o.getJSONArray("turns")
            return SavedRoute(
                o.getString("id"), o.getString("name"), o.getLong("savedAt"), RideRoute.decode(o.getString("path")),
                (0 until t.length()).map { i -> t.getJSONObject(i).run { Turn(LatLon(getDouble("lat"), getDouble("lon")), getString("type"), getString("modifier"), getString("road"), getInt("exit")) } },
                o.getDouble("seconds"), o.getBoolean("matched"),
            )
        }
    }
}

/**
 * Notes down the way as you ride it. Each point also goes into [draft] at once, so a crash or an
 * empty battery doesn't lose the ride.
 */
class RideRecorder(private val draft: File) {
    private val points = ArrayList<LatLon>()
    var meters = 0.0; private set
    var seconds = 0.0; private set
    /** How often a stretch was missed, because GPS or the app was away. */
    var gaps = 0; private set
    var lastAt = 0L; private set
    val path: List<LatLon> get() = points.toList()
    val size get() = points.size

    /** True when the point was worth keeping. */
    fun add(at: LatLon, accuracy: Float, timeMs: Long, moving: Boolean = true): Boolean {
        if (accuracy > 35) return false
        if (points.isNotEmpty() && RideRoute.distance(points.last(), at) < if (moving) 8 else 25) return false // standing still, GPS wanders
        keep(at, timeMs)
        runCatching { draft.appendText("${at.lat},${at.lon},$timeMs\n") }
        return true
    }

    private fun keep(at: LatLon, timeMs: Long) {
        if (points.isNotEmpty()) {
            val d = RideRoute.distance(points.last(), at)
            val s = ((timeMs - lastAt) / 1000.0).coerceAtLeast(0.0)
            if (d > 150 && s > 15) gaps++
            meters += d
            seconds += s.coerceAtMost(300.0) // a long stop isn't part of the ride
        }
        points += at
        lastAt = timeMs
    }

    fun forget() { draft.delete() }

    companion object {
        fun start(draft: File): RideRecorder { draft.parentFile?.mkdirs(); draft.writeText(""); return RideRecorder(draft) }

        /** The ride that was being recorded when the app went away, if there was one. */
        fun resume(draft: File): RideRecorder? {
            if (!draft.exists()) return null
            val r = RideRecorder(draft)
            draft.forEachLine { line ->
                val f = line.split(',')
                if (f.size == 3) runCatching { r.keep(LatLon(f[0].toDouble(), f[1].toDouble()), f[2].toLong()) }
            }
            return r
        }
    }
}

/** Your saved routes, one file each. Only on this phone: the folder isn't part of Android's backups. */
class RouteBook(private val dir: File) {
    private val _routes = MutableStateFlow<List<SavedRoute>>(emptyList())
    /** The newest first. */
    val routes: StateFlow<List<SavedRoute>> = _routes.asStateFlow()
    val draft = File(dir, "recording.txt")
    private val lock = Mutex()

    suspend fun load() = withContext(Dispatchers.IO) {
        lock.withLock {
            _routes.value = dir.listFiles { f -> f.extension == "json" }.orEmpty()
                .mapNotNull { runCatching { SavedRoute.of(JSONObject(it.readText())) }.getOrNull() }
                .filter { it.path.size > 1 }.sortedByDescending { it.savedAt }
        }
    }

    suspend fun put(r: SavedRoute) = withContext(Dispatchers.IO) {
        lock.withLock {
            dir.mkdirs()
            val tmp = File(dir, "${r.id}.tmp")
            tmp.writeText(r.toJson().toString())
            val to = File(dir, "${r.id}.json")
            if (!tmp.renameTo(to)) { tmp.copyTo(to, overwrite = true); tmp.delete() }
            _routes.value = (_routes.value.filter { it.id != r.id } + r).sortedByDescending { it.savedAt }
        }
    }

    suspend fun rename(id: String, name: String) {
        val r = _routes.value.firstOrNull { it.id == id } ?: return
        if (name.isNotBlank()) put(r.with(name = free(name.trim(), id)))
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        lock.withLock { File(dir, "$id.json").delete(); _routes.value = _routes.value.filter { it.id != id } }
    }

    /** [name], or "[name] 2" and so on when it's taken. */
    fun free(name: String, except: String? = null): String {
        val taken = _routes.value.filter { it.id != except }.map { it.name.lowercase() }
        return generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name $it" }.first { it.lowercase() !in taken }
    }

    /** The one meant by [said]; [exactly] when it has to be its very name. */
    fun find(said: String, exactly: Boolean = false): SavedRoute? {
        val q = RideMatch.Query(said)
        return _routes.value.map { RideMatch.score(q, RideMatch.Name(it.name)) to it }
            .filter { it.first >= if (exactly) 1.3 else RideMatch.ENOUGH }.maxByOrNull { it.first }?.second
    }

    /** Works out the turns of routes that don't have them yet. */
    suspend fun matchMissing(vehicle: Vehicle) {
        for (r in _routes.value.filter { !it.matched }) {
            val turns = try { RideRoute.turnsAlong(r.path, vehicle) } catch (e: java.io.IOException) { continue } catch (e: org.json.JSONException) { continue }
            // renamed or deleted meanwhile
            _routes.value.firstOrNull { it.id == r.id }?.let { put(it.with(turns = turns, matched = true)) }
        }
    }
}

/** Puts turns found on the map onto the recorded line: [far] is how far along each is expected, in metres. */
internal fun ontoPath(path: List<LatLon>, turns: List<Turn>, far: List<Double>): List<Turn> {
    val line = Route(Place("", "", path.last()), path, emptyList(), 0.0, 0.0)
    val out = ArrayList<Turn>()
    var from = 0
    for ((n, t) in turns.withIndex()) {
        if (t.type == "arrive") continue
        val best = (from until path.size).minByOrNull { RideRoute.distance(path[it], t.at) + abs(line.along(it) - far[n]) * 0.05 } ?: break
        if (RideRoute.distance(path[best], t.at) > 50) continue
        from = best
        out += t.copy(at = path[best])
    }
    return out + Turn(path.last(), "arrive", "", "", 0)
}

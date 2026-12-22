package com.personal.tunog.riding

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Smooth movement between GPS positions, which arrive only about once a second.
 *
 * Between two of them it carries on the way you were going, at the speed you were going, so
 * the map moves on every frame and isn't a second behind. When the next position turns out a
 * little different, the difference is eased away instead of jumping. The heading and the zoom
 * follow their targets like something on a damper, so they start and stop gently.
 *
 * No Android in here, so it can be tested on its own.
 */
class RideGlide {
    /** Where to draw you, now. */
    var lat = 0.0; private set
    var lon = 0.0; private set
    /** The way you're facing, in degrees; it counts on past 360 so that it never spins round. */
    var heading = 0.0; private set
    var zoom = START_ZOOM; private set
    var started = false; private set

    // the last position used, and the speed and direction it came with
    private var fixLat = 0.0
    private var fixLon = 0.0
    private var fixNs = 0L
    private var speed = 0.0 // metres a second
    private var course = 0.0
    // what's left to ease away, in metres east and north, as it was at easeNs
    private var offX = 0.0
    private var offY = 0.0
    private var easeNs = 0L
    private var headingSpeed = 0.0
    private var zoomSpeed = 0.0
    private var lastNs = 0L

    /**
     * A new position, true at [atNs]. [mps] is the speed (0 when it isn't known) and
     * [courseDeg] the direction, or null when it isn't known (standing still).
     */
    fun fix(at: LatLon, mps: Double, courseDeg: Double?, atNs: Long, nowNs: Long) {
        val first = !started
        if (!first) moveTo(nowNs)
        val wasLat = lat; val wasLon = lon
        if (courseDeg != null) course = courseDeg
        val v = if (mps < STILL_MPS) 0.0 else mps
        // standing still, GPS wanders by a few metres: stay put until it's clearly somewhere else
        if (!first && v == 0.0 && speed == 0.0 && metres(fixLat, fixLon, at.lat, at.lon) < STILL_METRES) return
        fixLat = at.lat; fixLon = at.lon; fixNs = atNs; speed = v
        offX = 0.0; offY = 0.0; easeNs = nowNs
        if (first) {
            started = true
            heading = course
            lastNs = nowNs
            moveTo(nowNs)
            return
        }
        moveTo(nowNs)
        val x = (wasLon - lon) * lonMetres(fixLat)
        val y = (wasLat - lat) * LAT_METRES
        // too far to be you riding there (out of a tunnel, say): go straight there
        if (hypot(x, y) < JUMP_METRES) { offX = x; offY = y; moveTo(nowNs) }
    }

    /** Moves everything on to [nowNs]. False when nothing visibly changed, so nothing needs redrawing. */
    fun step(nowNs: Long, zoomTarget: Double): Boolean {
        if (!started) return false
        val dt = ((nowNs - lastNs) / 1e9).coerceIn(0.0, 0.1)
        lastNs = nowNs
        val oldLat = lat; val oldLon = lon; val oldHeading = heading; val oldZoom = zoom
        moveTo(nowNs)
        val turn = turnBetween(heading, course)
        val (dh, vh) = damp(-turn, headingSpeed, HEADING_RATE, dt)
        heading += turn + dh; headingSpeed = vh
        val (dz, vz) = damp(zoom - zoomTarget, zoomSpeed, ZOOM_RATE, dt)
        zoom = zoomTarget + dz; zoomSpeed = vz
        return metres(oldLat, oldLon, lat, lon) > 0.003 || abs(heading - oldHeading) > 0.01 || abs(zoom - oldZoom) > 0.0002
    }

    private fun moveTo(nowNs: Long) {
        val age = ((nowNs - fixNs) / 1e9).coerceAtLeast(0.0)
        // carry on for a while without news, then coast to a stop
        val seconds = if (age <= CARRY_ON) age else CARRY_ON + COAST * (1 - exp(-(age - CARRY_ON) / COAST))
        val ahead = speed * seconds
        val k = exp(-((nowNs - easeNs) / 1e9).coerceAtLeast(0.0) / EASE)
        val a = Math.toRadians(course)
        lat = fixLat + (ahead * cos(a) + offY * k) / LAT_METRES
        lon = fixLon + (ahead * sin(a) + offX * k) / lonMetres(fixLat)
    }

    /** A critically damped spring: how far off it still is after [dt], and how fast it's moving. */
    private fun damp(off: Double, v: Double, rate: Double, dt: Double): Pair<Double, Double> {
        val e = exp(-rate * dt)
        val b = v + rate * off
        return (off + b * dt) * e to (v - rate * b * dt) * e
    }

    companion object {
        const val START_ZOOM = 16.8
        private const val LAT_METRES = 110_540.0
        private const val STILL_MPS = 0.8
        private const val STILL_METRES = 8.0
        private const val JUMP_METRES = 120.0
        private const val CARRY_ON = 1.6
        private const val COAST = 0.6
        private const val EASE = 0.45
        private const val HEADING_RATE = 3.4
        private const val ZOOM_RATE = 1.5

        private fun lonMetres(lat: Double) = 111_320.0 * cos(Math.toRadians(lat))

        private fun metres(lat1: Double, lon1: Double, lat2: Double, lon2: Double) =
            hypot((lon2 - lon1) * lonMetres(lat1), (lat2 - lat1) * LAT_METRES)

        /** The short way round from one direction to another, -180 to 180. */
        fun turnBetween(from: Double, to: Double): Double = ((to - from) % 360 + 540) % 360 - 180

        /**
         * How close to zoom in: out a little with speed so more road shows ahead, and back in for
         * the next turn. It changes gradually, never from one step to the next.
         */
        fun zoomFor(kmh: Float, toTurn: Double?): Double {
            val fast = smooth(((kmh - 20.0) / 70.0).coerceIn(0.0, 1.0))
            val base = 16.9 - 1.3 * fast
            val near = if (toTurn == null) 0.0 else 1 - smooth(((toTurn - 60) / 160).coerceIn(0.0, 1.0))
            return (base + 0.6 * near).coerceAtMost(17.2)
        }

        private fun smooth(x: Double) = x * x * (3 - 2 * x)
    }
}

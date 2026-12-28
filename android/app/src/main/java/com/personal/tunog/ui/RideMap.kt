package com.personal.tunog.ui

import android.graphics.PointF
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.personal.tunog.riding.LatLon
import com.personal.tunog.riding.RideGlide
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.exp

/**
 * The map's look: dark, and only what a rider needs (roads, water, parks and names). Its pictures
 * come from OpenFreeMap; to use another service, change the addresses in this one file.
 */
private const val MAP_STYLE = "asset://ride_map.json"

/** How close the map is when it's opened full screen. */
private const val OPEN_ZOOM = 15.4

/**
 * Moves the map on every frame, and knows where on the screen you are.
 *
 * The map always covers the whole screen; the round minimap is a circle cut out of it. Opening
 * it only lets the circle grow, so nothing has to be loaded or swapped.
 */
@Stable
class RideCamera(private val glide: RideGlide) {
    /** Full screen, rather than the round minimap. */
    var open by mutableStateOf(false)
    /** The map stays with you, until it's dragged by hand. */
    var follow by mutableStateOf(true)
    /** 0 = the round minimap, 1 = full screen, and everything in between while it opens. */
    val opening = Animatable(0f)

    // Where you're drawn. These change on every frame: read them only while drawing.
    var riderX by mutableFloatStateOf(0f); private set
    var riderY by mutableFloatStateOf(0f); private set
    /** The way your arrow points on the screen, and the way the map is turned, in degrees. */
    var arrow by mutableFloatStateOf(0f); private set
    var bearing by mutableFloatStateOf(0f); private set

    // set by the screen's layout, in pixels: its size, and your place in the round and the full map
    private var size = Size.Zero
    private var roundAt = Offset.Zero
    private var fullAt = Offset.Zero

    internal var map: MapLibreMap? = null
        set(v) { field = v; stale = true }
    /** The camera needs setting even if you haven't moved. */
    private var stale = true
    private var lastOpening = -1f
    private var lastNs = 0L
    // going back to you after looking around: where the map was, fading out from 1
    private var left: CameraPosition? = null
    private var back = 0.0

    fun place(size: Size, roundAt: Offset, fullAt: Offset) {
        if (size == this.size && roundAt == this.roundAt && fullAt == this.fullAt) return
        this.size = size; this.roundAt = roundAt; this.fullAt = fullAt
        stale = true
    }

    /** Back to you, gliding there from wherever the map was dragged to. */
    fun followAgain() {
        if (follow) return
        left = map?.cameraPosition
        back = if (left == null) 0.0 else 1.0
        follow = true
    }

    /** One frame. [zoomTarget] is how close the minimap should be. */
    fun frame(nowNs: Long, zoomTarget: Double) {
        val dt = ((nowNs - lastNs) / 1e9).coerceIn(0.0, 0.1)
        lastNs = nowNs
        val moved = glide.step(nowNs, zoomTarget)
        if (!glide.started || size == Size.Zero) return
        val map = map
        if (!follow && map != null) {
            // being looked around by hand: only keep the arrow in its place
            showRider(map, map.cameraPosition.bearing.toFloat())
            return
        }
        val f = opening.value
        back = if (back < 0.002) 0.0 else back * exp(-dt / 0.12)
        if (!moved && !stale && f == lastOpening && back == 0.0) return
        lastOpening = f
        val at = Offset(roundAt.x + (fullAt.x - roundAt.x) * f, roundAt.y + (fullAt.y - roundAt.y) * f)
        // the way you're going is up on the minimap, north is up on the full map
        var turn = RideGlide.turnBetween(0.0, glide.heading) * (1 - f)
        var lat = glide.lat
        var lon = glide.lon
        var zoom = glide.zoom + (OPEN_ZOOM - glide.zoom) * f
        val from = left
        val fromAt = from?.target
        if (back > 0 && from != null && fromAt != null) {
            lat += (fromAt.latitude - lat) * back
            lon += (fromAt.longitude - lon) * back
            zoom += (from.zoom - zoom) * back
            turn += RideGlide.turnBetween(turn, from.bearing) * back
        }
        if (map != null) {
            // padding puts "the middle of the map" where you are on the screen
            map.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(lat, lon))
                        .zoom(zoom)
                        .bearing((turn + 360) % 360)
                        .tilt(0.0)
                        .padding(
                            (2.0 * at.x - size.width).coerceAtLeast(0.0),
                            (2.0 * at.y - size.height).coerceAtLeast(0.0),
                            (size.width - 2.0 * at.x).coerceAtLeast(0.0),
                            (size.height - 2.0 * at.y).coerceAtLeast(0.0),
                        )
                        .build()
                )
            )
            stale = false
        }
        if (map != null && back > 0) showRider(map, turn.toFloat())
        else { riderX = at.x; riderY = at.y; bearing = turn.toFloat(); arrow = (glide.heading - turn).toFloat() }
    }

    private fun showRider(map: MapLibreMap, turned: Float) {
        val at: PointF = map.projection.toScreenLocation(LatLng(glide.lat, glide.lon))
        riderX = at.x
        riderY = at.y
        bearing = turned
        arrow = (glide.heading - turned).toFloat()
    }
}

private fun GeoJsonSource.draw(line: List<LatLon>) {
    if (line.size < 2) setGeoJson(FeatureCollection.fromFeatures(ArrayList<Feature>()))
    else setGeoJson(LineString.fromLngLats(line.map { Point.fromLngLat(it.lon, it.lat) }))
}

/** The map itself, with what's left of the way ([way]) in blue and the ride being recorded ([trail]) in red. */
@Composable
fun RideMap(cam: RideCamera, way: List<LatLon>, trail: List<LatLon>, modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var ready by remember { mutableStateOf<MapLibreMap?>(null) }
    var route by remember { mutableStateOf<GeoJsonSource?>(null) }
    var ridden by remember { mutableStateOf<GeoJsonSource?>(null) }
    val view = remember {
        MapLibre.getInstance(context)
        val options = MapLibreMapOptions.createFromAttributes(context)
            // drawn like any other view, so it can be cut to a circle
            .textureMode(true)
            .foregroundLoadColor(0xFF1B2028.toInt())
            .logoEnabled(false)
            // the map's makers are named on the full map instead
            .attributionEnabled(false)
            .compassEnabled(false)
        MapView(context, options).apply {
            onCreate(null)
            getMapAsync { m ->
                m.uiSettings.setAllGesturesEnabled(false)
                m.addOnCameraMoveStartedListener { why ->
                    if (why == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE && cam.open) cam.follow = false
                }
                m.setStyle(Style.Builder().fromUri(MAP_STYLE)) { style ->
                    val red = GeoJsonSource("trail")
                    style.addSource(red)
                    style.addLayerBelow(
                        LineLayer("trail-line", "trail").withProperties(
                            PropertyFactory.lineColor("#FF5A4F"), PropertyFactory.lineWidth(5f),
                            PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                        ),
                        "route-edge",
                    )
                    ridden = red
                    route = style.getSourceAs("route")
                }
                cam.map = m
                ready = m
            }
        }
    }
    DisposableEffect(view, owner) {
        var started = false
        var resumed = false
        val watch = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (!started) { view.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> if (!resumed) { view.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> if (resumed) { view.onPause(); resumed = false }
                Lifecycle.Event.ON_STOP -> if (started) { view.onStop(); started = false }
                else -> {}
            }
        }
        owner.lifecycle.addObserver(watch)
        onDispose {
            owner.lifecycle.removeObserver(watch)
            cam.map = null
            route = null
            ridden = null
            if (resumed) view.onPause()
            if (started) view.onStop()
            view.onDestroy()
        }
    }
    LaunchedEffect(ready, cam.open) {
        ready?.uiSettings?.apply {
            setAllGesturesEnabled(cam.open)
            // north stays up on the full map
            setRotateGesturesEnabled(false)
            setTiltGesturesEnabled(false)
        }
    }
    LaunchedEffect(route, way) { route?.draw(way) }
    LaunchedEffect(ridden, trail) { ridden?.draw(trail) }
    AndroidView({ view }, modifier)
}

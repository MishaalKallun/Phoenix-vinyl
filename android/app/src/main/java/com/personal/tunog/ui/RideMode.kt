package com.personal.tunog.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.tunog.TunogApp
import com.personal.tunog.app
import com.personal.tunog.library.TidyTitle
import com.personal.tunog.riding.LatLon
import com.personal.tunog.riding.Place
import com.personal.tunog.riding.RideCommand
import com.personal.tunog.riding.RideCommands
import com.personal.tunog.riding.RideGlide
import com.personal.tunog.riding.RideMusic
import com.personal.tunog.riding.RideRecorder
import com.personal.tunog.riding.RideRoute
import com.personal.tunog.riding.RideVoice
import com.personal.tunog.riding.Route
import com.personal.tunog.riding.SavedRoute
import com.personal.tunog.riding.Turn
import com.personal.tunog.ui.theme.LocalLook
import com.personal.tunog.ui.theme.PlayerStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// The driving screen's own colours: black, so nothing glares at night and the bright parts
// stand out by day. Blue only ever means the way to go; the music has the cover's colour.
private val Ink = Color.Black
private val Land = Color(0xFF1B2028) // the map's own background
private val Panel = Color(0xFF262B33)
private val Soft = Color(0xFFB4BCC8)
private val Bright = Color(0xFFF5F7FA)
private val TurnFill = Color(0xFF2A62DD)
private val TurnBack = Color(0xFF142446)
/** Recording: the dot, and the line of the ride so far. */
private val Rec = Color(0xFFFF5A4F)

private const val HOLD_MS = 2000L
/** The speed at the end of the ring. */
private const val RING_KMH = 120f

/** The narrow numerals Android comes with: big figures that don't take much width. */
private val Figures = FontFamily(androidx.compose.ui.text.font.Typeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)))

/**
 * Everything is laid out as drawn in the design, on a screen of 880 x 396, and made to fit the
 * real one. Text goes with it rather than with the phone's text size, like a real dashboard.
 */
private class Fit(val k: Float, private val density: Density) {
    fun d(x: Number): Dp = (x.toFloat() * k).dp
    fun t(x: Number) = with(density) { d(x).toSp() }
    fun px(x: Number): Float = with(density) { d(x).toPx() }
}

/** A circle anywhere on the screen, for cutting the round minimap out of the map. */
private data class CircleAt(val at: Offset, val r: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(Rect(at, r), CornerRadius(r)))
}

/**
 * Driving mode, for riding with the phone on the handlebar stand: full screen and landscape,
 * music on the left (near the stand), a racing-game minimap on the right with the speed around it.
 *  - tap anywhere to play or pause; the map is the one thing that opens when tapped;
 *  - swipe sideways for the next / previous song, up and down for volume (the app's own
 *    volume, so Android's "too loud" warning never appears);
 *  - hold a finger still anywhere for 2 seconds to give a voice command through the helmet;
 *  - on the full-screen map, look around or type a destination (only while stopped: the
 *    keyboard is locked while moving).
 */
@Composable
fun RideMode(p: PlayerUi, onExit: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val view = LocalView.current
    val activity = view.context as? Activity
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    // full screen, landscape, screen on; everything put back on the way out
    DisposableEffect(activity) {
        val window = activity?.window
        val bars = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        app.rideVolume.value = app.prefs.rideVolume.coerceAtLeast(0.3f) // never start silent
        onDispose {
            window?.appBars()
            view.keepScreenOn = false
            activity?.requestedOrientation = when (app.orientation.value) {
                "Portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                "Landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            app.prefs.rideVolume = app.rideVolume.value
            app.rideVolume.value = 1f
        }
    }
    BackHandler(onBack = onExit)

    val voice = remember { RideVoice(context) }
    val ride = remember { RideState(app, voice, scope) }
    val cam = remember { RideCamera(ride.glide) }
    val swipe = remember(p) { SongSwipe(p, scope) }
    DisposableEffect(Unit) { onDispose { voice.close() } }

    // microphone and location, asked for once
    fun has(perm: String) = context.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED
    var micOk by remember { mutableStateOf(has(Manifest.permission.RECORD_AUDIO)) }
    var locOk by remember { mutableStateOf(has(Manifest.permission.ACCESS_FINE_LOCATION)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        micOk = has(Manifest.permission.RECORD_AUDIO)
        locOk = has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    fun askLocation() = ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    LaunchedEffect(Unit) {
        if (!micOk || !locOk) ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    if (locOk) FollowLocation(ride)
    LaunchedEffect(ride) { ride.openRoutes() }

    // the map, moved on every frame
    LaunchedEffect(cam) {
        while (true) withFrameNanos { now ->
            cam.frame(now, RideGlide.zoomFor(ride.speedKmh ?: 0f, if (ride.route != null) ride.toTurn else null))
        }
    }
    LaunchedEffect(cam.open) { cam.opening.animateTo(if (cam.open) 1f else 0f, tween(340, easing = FastOutSlowInEasing)) }

    val volume by app.rideVolume.collectAsStateWithLifecycle()
    var volumeShown by remember { mutableStateOf(false) }
    var volumeTouched by remember { mutableIntStateOf(0) }
    LaunchedEffect(volumeTouched) { if (volumeTouched > 0) { delay(500); volumeShown = false } }
    var holdAt by remember { mutableStateOf<Offset?>(null) }
    var exitAt by remember { mutableStateOf(Rect.Zero) }

    fun talk() {
        if (!micOk) { ride.toast("Microphone permission is off"); ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO)); return }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        ride.talk(p)
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Ink)) {
        val density = LocalDensity.current
        val dir = LocalLayoutDirection.current
        // the camera's cut-out can be on either side
        val cut = WindowInsets.displayCutout.asPaddingValues()
        val before = cut.calculateStartPadding(dir)
        val after = cut.calculateEndPadding(dir)
        val fit = remember(maxWidth, maxHeight, before, after, density) {
            Fit(minOf((maxWidth - before - after) / 880.dp, maxHeight / 396.dp), density)
        }
        // the ring's middle, measured from the right edge; the music gets the rest
        val ringX = maxWidth - after - fit.d(190)
        val ringY = maxHeight / 2
        val ring = with(density) { Offset(ringX.toPx(), ringY.toPx()) }
        val whole = with(density) { Size(maxWidth.toPx(), maxHeight.toPx()) }
        SideEffect {
            cam.place(whole, Offset(ring.x, ring.y + fit.px(20)), Offset(whole.width / 2 + fit.px(20), whole.height / 2 + fit.px(24)))
        }
        val columnX = before + fit.d(28)
        val columnW = ringX - fit.d(198) - columnX

        val covered = volumeShown || ride.busy || cam.open
        val columnAlpha by animateFloatAsState(if (covered) 0f else 1f, tween(200), label = "column")

        Box(
            Modifier.fillMaxSize().rideGestures(
                enabled = !cam.open,
                onSwipe = { swipe.drag(it) },
                onSwipeEnd = { dx -> swipe.release(dx, with(density) { 90.dp.toPx() }) },
                onVolume = { d -> volumeShown = true; app.rideVolume.value = (app.rideVolume.value + d * 1.2f).coerceIn(0f, 1f) },
                onVolumeEnd = { volumeTouched++ },
                onHolding = { holdAt = it },
                onHold = { talk() },
                // a tap anywhere (but on the map or Exit) plays or pauses: there are no buttons to aim for
                onTap = { at ->
                    if ((at - ring).getDistance() > fit.px(180) && !exitAt.contains(at)) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        p.toggle()
                    }
                },
            )
        ) {
            MapAndSpeed(
                ride, cam, fit, ring, locOk,
                onOpen = { if (locOk) cam.open = true else askLocation() },
            )
            Column(
                Modifier.offset(x = columnX).width(columnW).fillMaxHeight()
                    .padding(top = fit.d(12), bottom = fit.d(18))
                    .graphicsLayer { alpha = columnAlpha },
            ) {
                TopBar(ride, fit, enabled = !covered, onExit = onExit, exitModifier = Modifier.onGloballyPositioned { exitAt = it.boundsInRoot() })
                Spacer(Modifier.weight(1f))
                TurnCard(ride, fit)
                Songs(p, swipe, fit, columnW, small = ride.route != null)
                Spacer(Modifier.weight(1f))
                StatusLine(ride, fit)
            }
            VolumePanel(volume, volumeShown && !ride.busy, fit, Modifier.offset(x = columnX).fillMaxHeight())
            TalkPanel(ride, fit, Modifier.offset(x = columnX).width(columnW).fillMaxHeight())
            HoldRing(holdAt, fit)
        }
        AnimatedVisibility(cam.open, enter = fadeIn(tween(260, 120)), exit = fadeOut(tween(140))) {
            FullMap(
                p, ride, cam, before, after, onTalk = { talk() },
                onClose = { cam.followAgain(); cam.open = false },
            )
        }
        // asked once, and never while you're moving
        val vehicle by app.vehicle.collectAsStateWithLifecycle()
        if (vehicle == null && !ride.moving) PickVehicle { app.setVehicle(it) }
    }
}

/** The first time: what you drive. It can be changed in Settings. */
@Composable
private fun PickVehicle(onPick: (com.personal.tunog.riding.Vehicle) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Ink).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 48.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("What do you drive?", color = Bright, style = MaterialTheme.typography.headlineSmall)
        Text(
            "Directions keep to the roads it's allowed on. You can change this in Settings.",
            color = Soft, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        com.personal.tunog.riding.Vehicle.entries.forEach { v ->
            Row(
                Modifier.padding(vertical = 5.dp).widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel)
                    .clickable { onPick(v) }.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(v.icon, null, tint = Bright, modifier = Modifier.size(28.dp))
                Column(Modifier.padding(start = 18.dp)) {
                    Text(v.title, color = Bright, style = MaterialTheme.typography.titleMedium)
                    Text(v.about, color = Soft, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

internal val com.personal.tunog.riding.Vehicle?.icon
    get() = if (this == com.personal.tunog.riding.Vehicle.Car) Icons.Rounded.DirectionsCar else Icons.Rounded.TwoWheeler

// ------------------------------------------------------------------ state

/** Everything driving mode keeps track of: position, the route, and the voice. */
private const val CAR_ROUTE = "This is a car route, so watch out for expressways."

@Stable
private class RideState(val app: TunogApp, val voice: RideVoice, val scope: CoroutineScope) {
    private val music = RideMusic(app, scope).also { it.prepare() }
    private val book = app.rideRoutes
    private var recorder: RideRecorder? = null
    var recording by mutableStateOf(false)
    /** How long the ride being recorded is so far, in metres. */
    var recorded by mutableDoubleStateOf(0.0)
    /** Its line, to draw on the map. */
    var trail by mutableStateOf<List<LatLon>>(emptyList())
    var here by mutableStateOf<LatLon?>(null)
    /** Null while it isn't known. */
    var speedKmh by mutableStateOf<Float?>(null)
    /** GPS is giving positions right now. */
    var gps by mutableStateOf(false)
    /** Moves you smoothly between those positions. */
    val glide = RideGlide()
    private var accuracy = 999f
    private var gpsAt = 0L
    private val trust = com.personal.tunog.riding.RideGps()

    var route by mutableStateOf<Route?>(null)
    var turn by mutableIntStateOf(0)
    var toTurn by mutableDoubleStateOf(0.0)
    var left by mutableDoubleStateOf(0.0)
    /** What's left of the way, to draw on the map. */
    var way by mutableStateOf<List<LatLon>>(emptyList())
    /** How far along the way you are, in metres; null until you're on it. */
    private var along: Double? = null
    private var said = 0
    private var offCount = 0
    private var rerouteAt = 0L

    /** "Listening", "Thinking", or what was heard. */
    var heard by mutableStateOf<String?>(null)
    /** What's being said back. */
    var reply by mutableStateOf<String?>(null)
    var listening by mutableStateOf(false)
    /** How loud you're speaking, 0 to 1. Changes often: read it only while drawing. */
    var level by mutableFloatStateOf(0f)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var messageAt by mutableLongStateOf(0L)

    private val vehicle get() = app.vehicle.value ?: com.personal.tunog.riding.Vehicle.SmallBike

    /** Moving faster than a walk: typing is locked. */
    val moving: Boolean get() = gps && (speedKmh ?: 0f) > 8f

    fun toast(m: String) { message = m; messageAt = System.currentTimeMillis() }

    /** A position. [live] is false for the last known one, which only says roughly where to start. */
    fun onLocation(l: Location, live: Boolean) {
        val isGps = live && l.provider == LocationManager.GPS_PROVIDER
        val believed = if (isGps) trust.fix(
            if (l.hasAccuracy()) l.accuracy else null, if (l.hasSpeed()) l.speed else null,
            if (l.hasSpeedAccuracy()) l.speedAccuracyMetersPerSecond else null,
        ) else null
        val fromGps = believed != null
        // GPS that isn't sure where you are is only better than knowing nothing
        if (isGps && !fromGps && here != null) return
        // Wi-Fi and mobile positions are only for before GPS has found you: after that they would
        // pull the map sideways, and they don't know your speed
        if (!fromGps && System.currentTimeMillis() - gpsAt < 60_000) return
        val at = LatLon(l.latitude, l.longitude)
        // how old it is, so that you're drawn where you are now and not where you were
        val now = System.nanoTime()
        val age = if (fromGps) (SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos).coerceIn(0L, 2_000_000_000L) else 0L
        val mps = believed?.toDouble() ?: 0.0
        glide.fix(at, mps, if (fromGps && l.hasBearing() && mps > 1.5) l.bearing.toDouble() else null, now - age, now)
        here = at
        if (!fromGps) return
        gpsAt = System.currentTimeMillis()
        gps = true
        accuracy = if (l.hasAccuracy()) l.accuracy else 999f
        speedKmh = mps.toFloat() * 3.6f
        recorder?.let {
            if (it.add(at, accuracy, l.time, moving = mps > 0)) {
                recorded = it.meters
                if (it.size < 10 || it.size % 5 == 0) trail = it.path
            }
        }
        progress(at)
    }

    /** Once a second: notices when GPS has gone quiet, so an old speed doesn't stay on the screen. */
    fun checkGps() {
        if (gps && System.currentTimeMillis() - gpsAt > 8000) { gps = false; speedKmh = null; trust.lost() }
    }

    /** Works out how far along the way you are, and says the next turn when it's time. */
    private fun progress(pos: LatLon) {
        val r = route ?: return
        // a route of your own may start where it ends
        if (RideRoute.distance(pos, r.to.at) < 35 && (r.own == null || left < 300)) return arrived()
        val spot = r.spot(pos, along) ?: return
        if (spot.off < 60) {
            along = spot.along
            way = r.ahead(spot)
            left = r.length - spot.along
        }
        // the end of the road, even if the place itself is set back from it
        if (spot.off < 60 && left < 20) return arrived()
        // past a turn: on to the next
        val next = r.turnAt.indexOfFirst { it > (along ?: 0.0) - 10 }.let { if (it < 0) r.turns.lastIndex else it }
        if (next != turn) { turn = next; said = 0 }
        val t = r.turns.getOrNull(turn) ?: return
        toTurn = (r.turnAt[turn] - (along ?: 0.0)).coerceAtLeast(0.0) + if (spot.off < 60) 0.0 else spot.off
        if (!busy && t.type != "arrive") {
            if (said < 1 && toTurn in 140.0..450.0) { said = 1; voice.announce("In ${RideRoute.spokenDistance(toTurn)}, ${t.spoken().replaceFirstChar { it.lowercase() }}") }
            if (said < 2 && toTurn < 70) { said = 2; voice.announce(t.spoken()) }
        }
        // left the way: work out a new one
        if (accuracy < 40 && spot.off > 60) offCount++ else offCount = 0
        val now = System.currentTimeMillis()
        if (offCount >= 4 && now - rerouteAt > 20_000) {
            rerouteAt = now; offCount = 0
            scope.launch {
                val own = r.own
                // off your own route: back to the nearest part still to come, not another way to its end
                runCatching { if (own != null) joinOwn(own, pos, r.ownAlong(along ?: 0.0)) else RideRoute.route(pos, r.to, vehicle) }.onSuccess { newRoute ->
                    if (route !== r) return@onSuccess // ended or changed meanwhile
                    startRoute(newRoute)
                    if (!busy && own != null) voice.announce("Going back to your route")
                    else if (!busy) voice.announce(if (newRoute.forCars && !r.forCars) "Rerouting. $CAR_ROUTE" else "Rerouting")
                }
            }
        }
    }

    private fun arrived() {
        startRoute(null)
        if (!busy) voice.announce("You have arrived")
        toast("You have arrived")
    }

    fun startRoute(r: Route?) {
        route = r; turn = 0; said = 0; offCount = 0
        // your own route may pass the same place twice, so it has to begin from its beginning
        along = if (r?.own != null) 0.0 else null
        way = r?.path ?: emptyList()
        left = r?.length ?: 0.0
        toTurn = r?.turnAt?.firstOrNull() ?: 0.0
    }

    suspend fun goTo(place: Place): String {
        val from = here ?: return "I don't know where you are yet. Waiting for GPS."
        return runCatching { RideRoute.route(from, place, vehicle) }.fold(
            onSuccess = { r -> startRoute(r); "Going to ${place.name}. ${RideRoute.spokenDistance(r.meters)}, about ${RideRoute.spokenTime(r.seconds)}." + if (r.forCars) " $CAR_ROUTE" else "" },
            onFailure = { "I couldn't work out a route. Check the internet connection." },
        )
    }

    /** The way onto [own] from [pos], and along it. Without internet the line still shows, but not the way to it. */
    private suspend fun joinOwn(own: SavedRoute, pos: LatLon, after: Double? = null): Route {
        val spot = own.join(pos, after)
        val lead = if (spot.off <= SavedRoute.ON_IT) null else runCatching { RideRoute.route(pos, Place(own.name, "", spot.on), vehicle) }.getOrNull()
        return own.from(pos, spot, lead)
    }

    suspend fun follow(own: SavedRoute): String {
        val from = here ?: return "I don't know where you are yet. Waiting for GPS."
        val r = joinOwn(own, from)
        startRoute(r)
        val ahead = r.length - own.whole.length
        return "Following your route ${own.name}. " +
            (if (ahead > 300) "First, ${RideRoute.spokenDistance(ahead)} to its start. " else "") +
            "${RideRoute.spokenDistance(r.length)}, about ${RideRoute.spokenTime(r.seconds)}." + if (r.forCars) " $CAR_ROUTE" else ""
    }

    /** Gets the saved routes, and picks a recording up again that was cut off. */
    suspend fun openRoutes() {
        book.load()
        if (recorder == null) withContext(Dispatchers.IO) { runCatching { RideRecorder.resume(book.draft) }.getOrNull() }?.let {
            recorder = it
            recorded = it.meters
            trail = it.path
            recording = true
            // too long ago to be the same ride: keep what there was
            if (System.currentTimeMillis() - it.lastAt > 30 * 60_000L) { val said = stopRecording(null); if (said != null) toast(said) }
            else toast("Still recording your route")
        }
        app.appScope.launch { runCatching { book.matchMissing(vehicle) } }
    }

    fun record(): String {
        if (recorder != null) return "Already recording"
        recorder = runCatching { RideRecorder.start(book.draft) }.getOrNull() ?: return "I couldn't start recording"
        recorded = 0.0
        trail = emptyList()
        recording = true
        return if (gps) "Recording your route" else "Recording starts when GPS finds you"
    }

    /** The last route saved, to name it by hand. */
    var justSaved by mutableStateOf<String?>(null)

    /** Ends the recording and keeps it; null when there was nothing in an old one worth a word. */
    suspend fun stopRecording(name: String?): String? {
        val r = recorder ?: return "Nothing is being recorded"
        recorder = null
        recording = false
        trail = emptyList()
        if (r.size < 2 || r.meters < 200) {
            withContext(Dispatchers.IO) { r.forget() }
            return "That was too short to save"
        }
        val at = java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.ENGLISH).format(java.util.Date(r.lastAt))
        val saved = SavedRoute(
            java.util.UUID.randomUUID().toString(), book.free(name?.replaceFirstChar { it.uppercase() } ?: "Ride of $at"),
            System.currentTimeMillis(), r.path, emptyList(), r.seconds, matched = false,
        )
        return try {
            book.put(saved)
            withContext(Dispatchers.IO) { r.forget() }
            justSaved = saved.id
            // its turns, which can wait for internet
            app.appScope.launch { runCatching { book.matchMissing(vehicle) } }
            "Saved as ${saved.name}, ${RideRoute.spokenDistance(saved.meters)}." +
                if (r.gaps > 0) " GPS was lost ${if (r.gaps == 1) "once" else "${r.gaps} times"}, so part of it is a straight line." else ""
        } catch (e: java.io.IOException) {
            recorder = r; recording = true
            "I couldn't save it. Still recording."
        }
    }

    /** One song from YouTube plays: finds more like it to follow, unless something else was put on meanwhile. */
    private fun carryOn(c: androidx.media3.session.MediaController, id: String) = scope.launch {
        val next = music.after(id)
        if (c.mediaItemCount == 1 && c.currentMediaItem?.mediaId == "yt:$id") c.addMediaItems(next.map { it.toMediaItem() })
    }

    /** Listens for one command (music paused meanwhile), carries it out and says what happened. */
    fun talk(p: PlayerUi) {
        if (busy) return
        heard = null
        reply = null
        busy = true
        scope.launch {
            val c = p.controller
            val wasPlaying = c.isPlaying
            if (wasPlaying) c.pause()
            // "Listening" shows once it really is: opening the headset's link takes a moment
            val alts = voice.listen(onReady = { listening = true }, onLevel = { level = it }) { heard = it }
            listening = false
            level = 0f
            var resume = wasPlaying
            val answer: String? = if (alts == null) {
                "Sorry, I didn't catch that"
            } else {
                heard = alts.first()
                when (val cmd = RideCommands.parse(alts)) {
                    RideCommand.Pause -> { resume = false; "Paused" }
                    RideCommand.Resume -> { resume = true; null }
                    RideCommand.Next -> { c.seekToNext(); resume = true; null }
                    RideCommand.Previous -> { c.seekToPrevious(); resume = true; null }
                    RideCommand.Louder -> { app.rideVolume.value = (app.rideVolume.value + 0.15f).coerceAtMost(1f); "Volume ${(app.rideVolume.value * 100).roundToInt()}" }
                    RideCommand.Quieter -> { app.rideVolume.value = (app.rideVolume.value - 0.15f).coerceAtLeast(0.05f); "Volume ${(app.rideVolume.value * 100).roundToInt()}" }
                    RideCommand.WhatsPlaying -> if (p.item == null) "Nothing is playing" else "This is ${p.titleText} by ${p.subtitleText}"
                    RideCommand.StopRoute -> if (route == null) "There's no route to stop" else { startRoute(null); "Navigation ended" }
                    RideCommand.Record -> record()
                    is RideCommand.SaveRoute -> if (recorder == null) "Nothing is being recorded" else {
                        var name = cmd.name
                        if (name == null) {
                            reply = "What should I call it?"
                            voice.say("What should I call it?")
                            reply = null
                            heard = null
                            name = voice.listen(onReady = { listening = true }, onLevel = { level = it }) { heard = it }?.firstOrNull()
                            listening = false
                            level = 0f
                        }
                        stopRecording(name)
                    }
                    is RideCommand.FollowRoute -> book.find(cmd.name)?.let { follow(it) } ?: "You don't have a route called ${cmd.name}"
                    is RideCommand.Navigate -> book.find(cmd.place, exactly = true)?.let { follow(it) } ?: run {
                        val found = runCatching { RideRoute.search(cmd.place, here) }.getOrNull()
                        when {
                            found == null -> "I couldn't search. Check the internet connection."
                            found.isEmpty() -> "I couldn't find ${cmd.place}"
                            else -> goTo(found.first())
                        }
                    }
                    is RideCommand.Play -> {
                        // the library first, then YouTube
                        val found = runCatching { music.find(alts) { reply = "Looking on YouTube" } }
                            .getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it; RideMusic.Result.Nothing("Something went wrong looking for that") }
                        when (found) {
                            is RideMusic.Result.Nothing -> found.why
                            is RideMusic.Result.Found -> {
                                val choice = found.choice
                                resume = false
                                reply = choice.reply
                                voice.say(choice.reply)
                                p.playList(choice.items, choice.start, choice.shuffle)
                                toast(choice.reply)
                                found.more?.let { carryOn(c, it) }
                                null
                            }
                        }
                    }
                    is RideCommand.Unknown -> "Sorry, I didn't understand ${cmd.heard}"
                }
            }
            if (answer != null) { toast(answer); reply = answer; voice.say(answer) }
            if (resume && !c.isPlaying) { if (c.playbackState == androidx.media3.common.Player.STATE_IDLE) c.prepare(); c.play() }
            busy = false
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun FollowLocation(ride: RideState) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val lm = context.getSystemService(LocationManager::class.java)
        val listener = LocationListener { ride.onLocation(it, live = true) }
        // a recent position to start from (the freshest any source has), so the map shows at once
        runCatching {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
                .filter { System.currentTimeMillis() - it.time < 60 * 60_000L }
                .maxByOrNull { it.time }?.let { ride.onLocation(it, live = false) }
        }
        // GPS for riding; Wi-Fi/network positions until GPS has a fix (indoors, at the start)
        runCatching { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper()) }
        for (p in listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)) runCatching {
            // asked for even while Location is off: they start by themselves once it's turned on
            if (p in lm.allProviders) lm.requestLocationUpdates(p, 3000L, 0f, listener, Looper.getMainLooper())
        }
        onDispose { lm.removeUpdates(listener) }
    }
    LaunchedEffect(ride) { while (true) { delay(1000); ride.checkGps() } }
}

// ------------------------------------------------------------------ gestures

/**
 * One finger, three meanings, sized for gloves:
 *  - held still for 2 s (small wobbles allowed): [onHold];
 *  - dragged sideways: [onSwipe] as it moves, [onSwipeEnd] when let go;
 *  - dragged up or down: volume, as it moves.
 * A quick tap is [onTap]. The events are watched before anything underneath sees them, so a
 * swipe or hold that starts on the map or Exit doesn't press it.
 */
@Composable
private fun Modifier.rideGestures(
    enabled: Boolean,
    onSwipe: (Float) -> Unit,
    onSwipeEnd: (Float) -> Unit,
    onVolume: (Float) -> Unit,
    onVolumeEnd: () -> Unit,
    onHolding: (Offset?) -> Unit,
    onHold: () -> Unit,
    onTap: (Offset) -> Unit,
): Modifier {
    // the newest of each, though the watching below starts only once
    val swiped by rememberUpdatedState(onSwipe)
    val swipeEnded by rememberUpdatedState(onSwipeEnd)
    val held by rememberUpdatedState(onHold)
    val tapped by rememberUpdatedState(onTap)
    if (!enabled) return this
    return pointerInput(Unit) {
        val slop = 28.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val start = down.position
            // swipes from the very top or bottom edge bring back Android's bars: not ours
            val edge = 40.dp.toPx()
            if (start.y < edge || start.y > size.height - edge) return@awaitEachGesture
            onHolding(start)
            // 0 = let go (a tap), 1 = sideways, 2 = up/down; null = held for the whole 2 s
            var from = start
            val outcome = withTimeoutOrNull(HOLD_MS) {
                var result = -1
                while (result < 0) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == down.id }
                    if (ch == null || !ch.pressed) { result = 0; break }
                    val d = ch.position - start
                    if (abs(d.x) > slop || abs(d.y) > slop) {
                        ch.consume()
                        from = ch.position // the song starts moving from here, without a jump
                        result = if (abs(d.x) > abs(d.y)) 1 else 2
                    }
                }
                result
            }
            onHolding(null)
            when (outcome) {
                0 -> tapped(start)
                null -> {
                    held()
                    // swallow the rest of the touch so nothing underneath clicks too
                    do {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        ev.changes.forEach { it.consume() }
                    } while (ev.changes.any { it.pressed })
                }
                else -> {
                    var lastY = from.y
                    var dx = from.x - start.x
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        ch.consume()
                        if (outcome == 2) { onVolume((lastY - ch.position.y) / size.height); lastY = ch.position.y }
                        else { dx = ch.position.x - start.x; swiped(ch.position.x - from.x) }
                        if (!ch.pressed) break
                    }
                    if (outcome == 1) swipeEnded(dx) else onVolumeEnd()
                }
            }
        }
    }
}

/** A ring that fills around the finger during the 2-second hold. */
@Composable
private fun HoldRing(at: Offset?, fit: Fit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(at) {
        progress.snapTo(0f)
        if (at != null) {
            delay(250) // not for quick taps
            progress.animateTo(1f, tween((HOLD_MS - 250).toInt(), easing = LinearEasing))
        }
    }
    if (at == null) return
    Canvas(Modifier.fillMaxSize()) {
        if (progress.value == 0f) return@Canvas
        val r = fit.px(66)
        val line = fit.px(10)
        drawCircle(Ink.copy(alpha = 0.6f), r, at)
        drawCircle(Color(0xFF3A414D), r, at, style = Stroke(line))
        drawArc(
            Bright, -90f, 360f * progress.value, false,
            topLeft = Offset(at.x - r, at.y - r), size = Size(r * 2, r * 2),
            style = Stroke(line, cap = StrokeCap.Round),
        )
    }
}

// ------------------------------------------------------------------ the map and your speed

/**
 * The map cut to a circle, your speed as a ring around it and in figures under it, your arrow,
 * and an N that goes round the edge to where north is.
 */
@Composable
private fun MapAndSpeed(ride: RideState, cam: RideCamera, fit: Fit, ring: Offset, locOk: Boolean, onOpen: () -> Unit) {
    val found = locOk && ride.here != null
    val seen by animateFloatAsState(if (ride.gps || cam.open) 1f else 0.35f, tween(300), label = "map")
    Canvas(Modifier.fillMaxSize()) { drawCircle(Land, fit.px(156), ring) }
    if (found) RideMap(
        cam, ride.way, ride.trail,
        Modifier.fillMaxSize().graphicsLayer {
            // the circle grows until it's past the furthest corner
            val far = maxOf(ring.x, size.width - ring.x) + size.height
            shape = CircleAt(ring, fit.px(156) + (far - fit.px(156)) * cam.opening.value)
            clip = true
            alpha = seen
        },
    )

    val kmh by animateFloatAsState(ride.speedKmh ?: 0f, tween(900, easing = LinearEasing), label = "speed")
    val measurer = rememberTextMeasurer()
    val north = remember(fit) {
        measurer.measure("N", TextStyle(color = Bright, fontSize = fit.t(15), fontWeight = FontWeight.Bold))
    }
    Canvas(Modifier.fillMaxSize()) {
        val round = 1 - cam.opening.value
        if (round > 0) {
            // the map fades to black at the bottom, where the speed is
            val r = fit.px(157)
            drawCircle(
                Brush.verticalGradient(0.66f to Color.Transparent, 0.9f to Ink, startY = ring.y - r, endY = ring.y + r),
                r, ring, alpha = round,
            )
            val a = fit.px(175)
            val box = Offset(ring.x - a, ring.y - a)
            val line = Stroke(fit.px(8), cap = StrokeCap.Round)
            drawArc(Panel, 135f, 270f, false, box, Size(a * 2, a * 2), alpha = round, style = line)
            if (ride.gps) drawArc(Bright, 135f, 270f * (kmh / RING_KMH).coerceIn(0.002f, 1f), false, box, Size(a * 2, a * 2), alpha = round, style = line)
            // north; hidden while it would be behind the speed
            val n = Math.toRadians(-cam.bearing.toDouble())
            val show = ((cos(n) + 0.75) * 4).coerceIn(0.0, 1.0).toFloat() * round
            if (found && show > 0) {
                val at = Offset(ring.x + fit.px(146) * sin(n).toFloat(), ring.y - fit.px(146) * cos(n).toFloat())
                drawCircle(Ink, fit.px(12), at, alpha = show)
                drawText(north, topLeft = Offset(at.x - north.size.width / 2f, at.y - north.size.height / 2f), alpha = show)
            }
        }
        // you
        if (found) translate(cam.riderX, cam.riderY) {
            rotate(cam.arrow, Offset.Zero) {
                val you = Path().apply {
                    moveTo(0f, -fit.px(21)); lineTo(fit.px(16), fit.px(17)); lineTo(0f, fit.px(8)); lineTo(-fit.px(16), fit.px(17)); close()
                }
                drawPath(you, if (ride.gps) Color.White else Color(0xFF7A8494))
                drawPath(you, Ink, style = Stroke(fit.px(3), join = StrokeJoin.Round))
            }
        }
    }

    val left = with(LocalDensity.current) { ring.x.toDp() }
    val top = with(LocalDensity.current) { ring.y.toDp() }
    Column(
        Modifier.offset(x = left - fit.d(100), y = top + fit.d(108)).width(fit.d(200)).graphicsLayer { alpha = 1 - cam.opening.value },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            ride.speedKmh?.roundToInt()?.toString() ?: "–", color = Bright, fontFamily = Figures,
            fontSize = fit.t(60), lineHeight = fit.t(56), maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Text("km/h", color = Soft, fontSize = fit.t(16), lineHeight = fit.t(20), maxLines = 1)
    }
    if (!cam.open) {
        if (!ride.gps) Column(
            Modifier.offset(x = left - fit.d(120), y = top - fit.d(74)).width(fit.d(240)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(if (locOk) "Finding GPS" else "Location is off", color = Bright, fontSize = fit.t(22), fontWeight = FontWeight.Medium, maxLines = 1)
            Text(
                if (locOk) "Music and voice still work" else "Tap to allow it", color = Soft, fontSize = fit.t(16), lineHeight = fit.t(22),
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = fit.d(4)),
            )
        }
        // above the map, so the small one can't be dragged
        Box(
            Modifier.offset(x = left - fit.d(175), y = top - fit.d(175)).size(fit.d(350)).clip(CircleShape)
                .clickable(onClickLabel = "Open the map", onClick = onOpen),
        )
    }
}

// ------------------------------------------------------------------ music side

/** Exit on the left; the headset, battery and time on the right (the phone's own bars are hidden). */
@Composable
private fun TopBar(ride: RideState, fit: Fit, enabled: Boolean, onExit: () -> Unit, exitModifier: Modifier) {
    val context = LocalContext.current
    var now by remember { mutableStateOf("") }
    var battery by remember { mutableIntStateOf(-1) }
    var headset by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val fmt = android.text.format.DateFormat.getTimeFormat(context)
        val bm = context.getSystemService(android.os.BatteryManager::class.java)
        while (true) {
            now = fmt.format(java.util.Date())
            battery = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            headset = ride.voice.headset
            delay(5_000)
        }
    }
    Row(Modifier.fillMaxWidth().height(fit.d(48)), verticalAlignment = Alignment.CenterVertically) {
        Row(
            exitModifier.offset(x = -fit.d(10)).fillMaxHeight().clip(RoundedCornerShape(fit.d(14)))
                .clickable(enabled = enabled, onClick = onExit).padding(start = fit.d(8), end = fit.d(14)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Close, null, tint = Bright, modifier = Modifier.size(fit.d(26)))
            Text("Exit", color = Bright, fontSize = fit.t(18), fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = fit.d(8)))
        }
        if (ride.recording) Row(Modifier.padding(start = fit.d(6)), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.FiberManualRecord, "Recording your route", tint = Rec, modifier = Modifier.size(fit.d(18)))
            Text(RideRoute.shortDistance(ride.recorded), color = Bright, fontSize = fit.t(18), maxLines = 1, modifier = Modifier.padding(start = fit.d(4)))
        }
        Spacer(Modifier.weight(1f))
        if (headset) Icon(Icons.Rounded.Headset, "Helmet headset connected", tint = Soft, modifier = Modifier.size(fit.d(22)))
        if (battery >= 0) Row(Modifier.padding(start = fit.d(16)), verticalAlignment = Alignment.CenterVertically) {
            val low = battery <= 20
            if (low) Icon(Icons.Rounded.BatteryAlert, "Battery low", tint = Color(0xFFFFB020), modifier = Modifier.size(fit.d(20)))
            Text("$battery%", color = if (low) Color(0xFFFFB020) else Soft, fontSize = fit.t(18), maxLines = 1)
        }
        Text(now, color = Bright, fontSize = fit.t(22), fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(start = fit.d(16)))
    }
}

private fun turnIcon(t: Turn): ImageVector = when {
    t.type == "arrive" -> Icons.Rounded.Flag
    t.type.startsWith("roundabout") || t.type == "rotary" -> Icons.Rounded.RoundaboutRight
    t.modifier == "uturn" -> Icons.Rounded.UTurnLeft
    t.modifier == "sharp right" -> Icons.Rounded.TurnSharpRight
    t.modifier == "sharp left" -> Icons.Rounded.TurnSharpLeft
    t.modifier == "slight right" -> Icons.Rounded.TurnSlightRight
    t.modifier == "slight left" -> Icons.Rounded.TurnSlightLeft
    t.modifier == "right" -> Icons.Rounded.TurnRight
    t.modifier == "left" -> Icons.Rounded.TurnLeft
    else -> Icons.Rounded.Straight
}

/** The next turn, as big as it gets; blue fills it from the left as the turn comes closer. */
@Composable
private fun TurnCard(ride: RideState, fit: Fit) {
    val current = ride.route?.turns?.getOrNull(ride.turn)
    // what was there stays while the card goes away
    var turn by remember { mutableStateOf<Turn?>(null) }
    SideEffect { if (current != null && turn != current) turn = current }
    AnimatedVisibility(
        current != null,
        enter = fadeIn(tween(240)) + expandVertically(tween(320, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(160)) + shrinkVertically(tween(320, easing = FastOutSlowInEasing)),
    ) {
        val t = current ?: turn ?: return@AnimatedVisibility
        // GPS counts down once a second: spread each step over the second in between
        val near by animateFloatAsState((1 - ride.toTurn / 300).coerceIn(0.0, 1.0).toFloat(), tween(1000, easing = LinearEasing), label = "near")
        Box(Modifier.padding(bottom = fit.d(20))) {
            Row(
                Modifier.fillMaxWidth().height(fit.d(104)).clip(RoundedCornerShape(fit.d(22))).background(TurnBack)
                    .drawWithContent { drawRect(TurnFill, size = Size(size.width * near, size.height)); drawContent() }
                    .padding(start = fit.d(16), end = fit.d(20)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(turnIcon(t), null, tint = Color.White, modifier = Modifier.size(fit.d(76)))
                Column(Modifier.padding(start = fit.d(14)).weight(1f)) {
                    Text(
                        if (ride.toTurn < 15) "Now" else RideRoute.shortDistance(ride.toTurn), color = Color.White, fontFamily = Figures,
                        fontSize = fit.t(48), lineHeight = fit.t(50), maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Text(
                        if (t.type == "arrive") ride.route?.to?.name ?: t.short() else t.short(), color = Color.White, fontSize = fit.t(22), lineHeight = fit.t(28),
                        fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Slides the songs along with the finger, and changes the song when it's let go far enough. */
@Stable
private class SongSwipe(private val p: PlayerUi, private val scope: CoroutineScope) {
    /** How far the songs are moved, in pixels. Read it only while drawing. */
    val x = Animatable(0f)
    /** From one song to the next, in pixels. */
    var step = 1f
    /** The song in the middle. While sliding this stays the old one, though the new one already plays. */
    var shown by mutableIntStateOf(p.currentIndex)
    private var sliding = false

    /** The song before (-1) or after (1) the one shown, in the order they play; null at an end. */
    fun beside(by: Int): Int? {
        val order = p.playOrder
        val at = order.indexOf(shown)
        if (at < 0 || order.size < 2) return null
        order.getOrNull(at + by)?.let { return it }
        return if (p.repeat == androidx.media3.common.Player.REPEAT_MODE_ALL) order[(at + by + order.size) % order.size] else null
    }

    /** The song changed by itself, by voice, or from the headset. */
    fun changed() { if (!sliding) shown = p.currentIndex }

    fun drag(dx: Float) {
        // nothing on that side: it gives a little, and no more
        val to = if (beside(if (dx < 0) 1 else -1) == null) dx * 0.25f else dx
        scope.launch { x.snapTo(to) }
    }

    fun release(dx: Float, enough: Float) {
        val by = if (dx < -enough) 1 else if (dx > enough) -1 else 0
        val to = if (by == 0) null else beside(by)
        scope.launch {
            if (to == null) {
                if (by == -1) p.controller.seekTo(0L) // nothing before it: back to its start
                x.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
                return@launch
            }
            sliding = true
            p.controller.seekTo(to, 0L) // the music doesn't wait for the picture
            try {
                x.animateTo(-by * step, tween(240, easing = FastOutSlowInEasing))
            } finally {
                sliding = false
                shown = to
            }
            x.snapTo(0f)
            changed()
        }
    }
}

/** The song, with the ones before and after it waiting at the sides. */
@Composable
private fun Songs(p: PlayerUi, swipe: SongSwipe, fit: Fit, width: Dp, small: Boolean) {
    LaunchedEffect(p.currentIndex, p.queue) { swipe.changed() }
    val cover by animateDpAsState(fit.d(if (small) 124 else 196), tween(320, easing = FastOutSlowInEasing), label = "cover")
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    LaunchedEffect(p.controller) {
        while (true) {
            position = p.controller.currentPosition
            duration = p.controller.duration.coerceAtLeast(0L)
            delay(500)
        }
    }
    val gap = width + fit.d(36)
    val gapPx = with(LocalDensity.current) { gap.toPx() }
    SideEffect { swipe.step = gapPx }
    // a little wider than the column, so songs fade out at the sides instead of being cut off
    Box(
        Modifier.requiredWidth(gap).offset(x = -fit.d(10)).height(cover)
            .graphicsLayer {
                val moving = swipe.x.value != 0f
                clip = moving
                compositingStrategy = if (moving) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            .drawWithContent {
                drawContent()
                if (swipe.x.value != 0f) drawRect(
                    Brush.horizontalGradient(0f to Color.Transparent, fit.px(28) / size.width to Color.Black, 1 - fit.px(8) / size.width to Color.Black, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        for (side in -1..1) {
            val index = if (side == 0) swipe.shown else swipe.beside(side) ?: continue
            val item = p.queue.getOrNull(index)
            if (side != 0 && item == null) continue
            Box(Modifier.padding(start = fit.d(28)).width(width).fillMaxHeight().graphicsLayer {
                translationX = swipe.x.value + side * gapPx
                // at rest the strip isn't cut off at its sides, so the songs beside it would lie over the map
                alpha = if (side == 0 || swipe.x.value != 0f) 1f else 0f
            }) {
                val current = index == p.currentIndex || item == null
                val (title, artist) = when {
                    side == 0 && p.item == null -> "Hold the screen and say what to play" to ""
                    current -> p.titleText to p.subtitleText
                    else -> item!!.mediaMetadata.let { md ->
                        TidyTitle.of(md.title?.toString() ?: "", md.artist?.toString() ?: "", item.mediaId.startsWith("yt:"))
                    }
                }
                Song(
                    (item ?: p.item)?.mediaMetadata?.artworkUri, title, artist, fit, cover, small,
                    playing = side == 0 && p.isPlaying,
                    paused = side == 0 && !p.isPlaying && !p.buffering && p.item != null,
                    // 0 to 1; below 0 when it has no length (radio)
                    progress = { if (!current) 0f else if (p.isRadio || duration <= 0) -1f else (position.toFloat() / duration).coerceIn(0f, 1f) },
                )
            }
        }
    }
}

@Composable
private fun Song(art: Any?, title: String, artist: String, fit: Fit, cover: Dp, small: Boolean, playing: Boolean, paused: Boolean, progress: () -> Float) {
    val dimmed by animateFloatAsState(if (paused) 1f else 0f, tween(160), label = "paused")
    val accent = MaterialTheme.colorScheme.primary.let { if (it.luminance() < 0.25f) lerp(it, Color.White, 0.45f) else it }
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        RideCover(art, playing, title, artist, fit.d(14), maxHeight = cover, maxWidth = cover * 1.24f) {
            // stays on the cover for as long as it's paused
            if (dimmed > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = dimmed }.background(Ink.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Pause, "Paused", tint = Color.White, modifier = Modifier.size(cover * 0.52f))
            }
        }
        Column(Modifier.padding(start = fit.d(22)).weight(1f)) {
            Text(
                title, color = Bright, fontSize = fit.t(if (small) 26 else 32), lineHeight = fit.t(if (small) 30 else 37),
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (artist.isNotBlank()) Text(
                artist, color = Soft, fontSize = fit.t(19), lineHeight = fit.t(25),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = fit.d(4)),
            )
            Canvas(Modifier.padding(top = fit.d(12)).fillMaxWidth().height(fit.d(6))) {
                val f = progress()
                if (f < 0) return@Canvas
                val round = CornerRadius(size.height / 2)
                drawRoundRect(Panel, cornerRadius = round)
                if (f > 0) drawRoundRect(accent, size = Size((size.width * f).coerceAtLeast(size.height), size.height), cornerRadius = round)
            }
        }
    }
}

/**
 * The cover the way the chosen look shows albums: sleeve and record, jewel case, tape...
 * [over] is drawn on the cover itself, not on the record beside it.
 */
@Composable
private fun RideCover(art: Any?, playing: Boolean, title: String, subtitle: String, corner: Dp, maxHeight: Dp, maxWidth: Dp, over: @Composable () -> Unit) {
    val style = LocalLook.current.style
    // how wide each look is for its height
    val aspect = when (style) {
        PlayerStyle.Vinyl, PlayerStyle.CD -> 1f / 0.74f
        PlayerStyle.Cassette -> 1.58f
        PlayerStyle.Retro -> 0.8f
        PlayerStyle.Modern -> 1f
    }
    val w = minOf(maxHeight * aspect, maxWidth)
    val hgt = w / aspect
    Box(Modifier.width(w).height(hgt), contentAlignment = Alignment.CenterStart) {
        when (style) {
            PlayerStyle.Vinyl -> SleeveWithRecord(art, playing, Modifier.width(w))
            PlayerStyle.CD -> JewelCaseWithDisc(art, playing, Modifier.width(w))
            PlayerStyle.Cassette -> Cassette(art, title, subtitle, if (playing) 0.5f else 0.15f, playing, Modifier.width(w))
            PlayerStyle.Retro -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RetroHero(art, title, subtitle, Modifier.width(hgt * 0.72f))
            }
            PlayerStyle.Modern -> ModernArt(art, corner, Modifier.size(hgt))
        }
        Box(
            Modifier.width(if (style == PlayerStyle.Vinyl || style == PlayerStyle.CD) hgt else w).fillMaxHeight()
                .clip(RoundedCornerShape(if (style == PlayerStyle.Modern) corner else 3.dp)),
        ) { over() }
    }
}

/** One line at the bottom: what was just said back, else where you're going, else how to speak. */
@Composable
private fun StatusLine(ride: RideState, fit: Fit) {
    val msg = ride.message
    var showMsg by remember { mutableStateOf(false) }
    LaunchedEffect(ride.messageAt) { if (msg != null) { showMsg = true; delay(4000); showMsg = false } }
    val route = ride.route
    val going = route != null && !(showMsg && msg != null)
    Row(Modifier.height(fit.d(28)), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (going) Icons.Rounded.Flag else Icons.Rounded.Mic, null, tint = Soft, modifier = Modifier.size(fit.d(22)))
        Text(
            when {
                showMsg && msg != null -> msg
                route != null -> "${route.to.name}, ${RideRoute.shortDistance(ride.left)}"
                else -> "Hold anywhere to speak"
            },
            color = if (showMsg && msg != null) Bright else Soft, fontSize = fit.t(18), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = fit.d(10)),
        )
    }
}

/** The volume, in place of the music while it's being changed: big enough for a glance. */
@Composable
private fun VolumePanel(volume: Float, shown: Boolean, fit: Fit, modifier: Modifier) {
    AnimatedVisibility(shown, enter = fadeIn(tween(120)), exit = fadeOut(tween(220)), modifier = modifier) {
        Row(Modifier.fillMaxHeight().padding(vertical = fit.d(28)), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.width(fit.d(56)).fillMaxHeight().clip(CircleShape).background(Panel)
                    .drawWithContent { val full = size.height * volume; drawRect(Bright, Offset(0f, size.height - full), Size(size.width, full)) },
            )
            Column(Modifier.padding(start = fit.d(36))) {
                Text(
                    "${(volume * 100).roundToInt()}", color = Bright, fontFamily = Figures, fontSize = fit.t(128), lineHeight = fit.t(124),
                    maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text("Volume", color = Soft, fontSize = fit.t(24))
            }
        }
    }
}

/** While it listens and answers, in place of the music: your voice as bars, and the words as they come in. */
@Composable
private fun TalkPanel(ride: RideState, fit: Fit, modifier: Modifier) {
    AnimatedVisibility(ride.busy, enter = fadeIn(tween(180)), exit = fadeOut(tween(220)), modifier = modifier) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            VoiceBars(ride, fit)
            Text(
                ride.reply ?: ride.heard?.replaceFirstChar { it.uppercase() } ?: if (ride.listening) "Listening" else "One moment",
                color = Bright, fontSize = fit.t(38), lineHeight = fit.t(44), fontWeight = FontWeight.Bold,
                maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = fit.d(28)),
            )
        }
    }
}

@Composable
private fun VoiceBars(ride: RideState, fit: Fit) {
    var time by remember { mutableFloatStateOf(0f) }
    var loud by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(ride.listening) {
        if (!ride.listening) { loud = 0f; return@LaunchedEffect }
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1e9f; loud += (ride.level - loud) * 0.2f }
    }
    Canvas(Modifier.size(fit.d(230), fit.d(72))) {
        val bar = fit.px(10)
        val space = fit.px(18)
        for (i in 0 until 13) {
            // taller in the middle, each moving at its own pace; flat when nobody's speaking
            val hill = 0.45f + 0.55f * sin(PI.toFloat() * (i + 0.5f) / 13)
            val wave = 0.55f + 0.45f * sin(time * (7 + i % 4) + i * 1.7f)
            val h = bar + (size.height - bar) * hill * wave * (0.12f + 0.88f * loud)
            drawRoundRect(Bright, Offset(i * space, (size.height - h) / 2), Size(bar, h), CornerRadius(bar / 2))
        }
    }
}

// ------------------------------------------------------------------ the full-screen map

@Composable
private fun RoundButton(icon: ImageVector, label: String, size: Dp, fill: Color, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(fill).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(size * 0.45f)) }
}

/** The song that's on: tap to play or pause, swipe sideways for the next or the one before. */
@Composable
private fun SongCard(p: PlayerUi, modifier: Modifier) {
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(p.controller) {
        while (true) {
            val d = p.controller.duration
            progress = if (p.isRadio || d <= 0) 0f else (p.controller.currentPosition.toFloat() / d).coerceIn(0f, 1f)
            delay(500)
        }
    }
    Row(
        modifier.height(60.dp).clip(RoundedCornerShape(20.dp)).background(Ink)
            .drawWithContent { drawContent(); drawRect(Soft, Offset(0f, size.height - 3.dp.toPx()), Size(size.width * progress, 3.dp.toPx())) }
            .pointerInput(p) {
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onDragEnd = { if (abs(dx) > 48.dp.toPx()) { if (dx < 0) p.controller.seekToNext() else p.controller.seekToPrevious() } },
                ) { change, by -> change.consume(); dx += by }
            }
            .clickable(onClickLabel = if (p.isPlaying) "Pause" else "Play") { p.toggle() }
            .padding(start = 8.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Panel), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, null, tint = Soft, modifier = Modifier.size(20.dp))
            (p.item?.mediaMetadata?.artworkUri ?: p.metadata.artworkUri)?.let {
                coil.compose.AsyncImage(cover(it), null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(if (p.item == null) "Nothing playing" else p.titleText, color = Bright, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p.item != null) Text(p.subtitleText, color = Soft, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(if (p.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Bright, modifier = Modifier.size(28.dp))
    }
}

/** Your saved routes: tap one to ride it. Renaming and deleting only while stopped. */
@Composable
private fun RoutesPanel(ride: RideState, modifier: Modifier, onFollow: (SavedRoute) -> Unit) {
    val scope = rememberCoroutineScope()
    val book = ride.app.rideRoutes
    val routes by book.routes.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(ride.justSaved) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var name by remember(editing) { mutableStateOf(routes.firstOrNull { it.id == editing }?.name ?: "") }
    val moving = ride.moving
    LaunchedEffect(moving) { if (moving) { editing = null; deleting = null } }
    DisposableEffect(Unit) { onDispose { ride.justSaved = null } }
    LazyColumn(modifier.clip(RoundedCornerShape(24.dp)).background(Ink)) {
        item {
            Text(
                if (routes.isEmpty()) "No routes yet. Press the red button and ride; press it again when you're there." else "My routes",
                color = if (routes.isEmpty()) Soft else Bright, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
        items(routes, key = { it.id }) { r ->
            Row(
                Modifier.fillMaxWidth().clickable(enabled = editing != r.id) { onFollow(r) }.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (editing == r.id) {
                    val done = { scope.launch { book.rename(r.id, name) }; editing = null }
                    TextField(
                        name, { name = it }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { done() }),
                        colors = TextFieldDefaults.colors(focusedContainerColor = Panel, unfocusedContainerColor = Panel, focusedTextColor = Bright, unfocusedTextColor = Bright, cursorColor = Bright),
                    )
                    PanelButton("Save") { done() }
                } else {
                    Column(Modifier.weight(1f)) {
                        Text(r.name, color = Bright, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${RideRoute.shortDistance(r.meters)}, took ${RideRoute.shortTime(r.seconds)}", color = Soft, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    }
                    if (!moving) {
                        if (deleting == r.id) PanelButton("Delete?") { deleting = null; scope.launch { book.delete(r.id) } }
                        else {
                            RoundButton(Icons.Rounded.Edit, "Rename ${r.name}", 48.dp, Ink, Soft) { editing = r.id; deleting = null }
                            RoundButton(Icons.Rounded.Delete, "Delete ${r.name}", 48.dp, Ink, Soft) { deleting = r.id }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(start = 8.dp).height(48.dp).clip(RoundedCornerShape(16.dp)).background(Panel).clickable(onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Bright, style = MaterialTheme.typography.titleMedium) }
}

/**
 * What lies over the map when it's full screen: look around, or type where to go (only while
 * stopped; while moving, press the microphone and say it).
 */
@Composable
private fun FullMap(p: PlayerUi, ride: RideState, cam: RideCamera, before: Dp, after: Dp, onTalk: () -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var routesShown by remember { mutableStateOf(false) }
    val moving = ride.moving
    LaunchedEffect(moving) { if (moving) { keyboard?.hide(); focus.clearFocus() } }
    BackHandler(onBack = onClose)

    fun search() {
        if (query.isBlank() || moving) return
        keyboard?.hide()
        searching = true
        scope.launch {
            val found = runCatching { RideRoute.search(query, ride.here) }.getOrNull()
            results = found.orEmpty()
            if (found == null) ride.toast("Couldn't search. Check the internet connection.")
            else if (found.isEmpty()) ride.toast("Nothing found for “$query”")
            searching = false
        }
    }
    val msg = ride.message
    var showMsg by remember { mutableStateOf(false) }
    LaunchedEffect(ride.messageAt) { if (msg != null && System.currentTimeMillis() - ride.messageAt < 1000) { showMsg = true; delay(4000); showMsg = false } }

    Box(Modifier.fillMaxSize().padding(start = before + 16.dp, end = after + 16.dp, top = 16.dp, bottom = 16.dp)) {
        if (ride.here == null) Text("Finding GPS", color = Bright, style = MaterialTheme.typography.titleLarge, modifier = Modifier.align(Alignment.Center))

        Column(Modifier.align(Alignment.TopStart).widthIn(max = 800.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RoundButton(Icons.Rounded.Close, "Close the map", 60.dp, Ink, Bright, onClose)
                SongCard(p, Modifier.weight(1f))
                TextField(
                    value = query, onValueChange = { query = it }, enabled = !moving, singleLine = true,
                    placeholder = { Text(if (moving) "Stop to type, or say it" else "Where to?") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Ink, unfocusedContainerColor = Ink, disabledContainerColor = Ink,
                        focusedTextColor = Bright, unfocusedTextColor = Bright, disabledTextColor = Soft,
                        focusedPlaceholderColor = Soft, unfocusedPlaceholderColor = Soft, disabledPlaceholderColor = Soft,
                        focusedLeadingIconColor = Soft, unfocusedLeadingIconColor = Soft, disabledLeadingIconColor = Soft,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
                        cursorColor = Bright,
                    ),
                    shape = RoundedCornerShape(30.dp),
                    modifier = Modifier.weight(1f).height(60.dp),
                )
            }
            val note = when {
                searching -> "Searching"
                ride.busy -> ride.reply ?: ride.heard?.replaceFirstChar { it.uppercase() } ?: if (ride.listening) "Listening" else "One moment"
                showMsg -> msg
                else -> null
            }
            if (note != null) Text(
                note, color = Bright, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 72.dp, top = 10.dp).background(Ink, RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = 10.dp),
            )
            if (results.isNotEmpty()) LazyColumn(
                Modifier.padding(start = 72.dp, top = 10.dp).widthIn(max = 480.dp).clip(RoundedCornerShape(24.dp)).background(Ink).heightIn(max = 200.dp),
            ) {
                items(results) { place ->
                    Column(
                        Modifier.fillMaxWidth().clickable {
                            results = emptyList(); query = ""
                            focus.clearFocus()
                            cam.followAgain()
                            scope.launch { val said = ride.goTo(place); ride.toast(said); ride.voice.announce(said) }
                        }.padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        Text(place.name, color = Bright, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val km = ride.here?.let { RideRoute.shortDistance(RideRoute.distance(it, place.at)) }
                        Text(listOfNotNull(km, place.detail.ifBlank { null }).joinToString(", "), color = Soft, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // where the way goes, and ending it
        ride.route?.let { r ->
            Row(
                Modifier.align(Alignment.BottomStart).padding(bottom = 26.dp).height(72.dp).background(Ink, RoundedCornerShape(24.dp)).padding(start = 24.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.widthIn(max = 280.dp)) {
                    Text(r.to.name, color = Bright, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val time = if (r.length > 0) RideRoute.shortTime(r.seconds * ride.left / r.length) else null
                    Text(listOfNotNull("${RideRoute.shortDistance(ride.left)} left", time?.let { "about $it" }).joinToString(", "), color = Soft, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                }
                Box(
                    Modifier.padding(start = 24.dp).height(52.dp).clip(RoundedCornerShape(16.dp)).background(Panel)
                        .clickable { ride.startRoute(null); ride.toast("Navigation ended") }.padding(horizontal = 22.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("End route", color = Bright, style = MaterialTheme.typography.titleMedium) }
            }
        }

        if (routesShown) RoutesPanel(ride, Modifier.align(Alignment.BottomEnd).padding(end = 88.dp).widthIn(max = 380.dp).heightIn(max = 260.dp)) { r ->
            routesShown = false
            keyboard?.hide()
            cam.followAgain()
            scope.launch { val said = ride.follow(r); ride.toast(said); ride.voice.announce(said) }
        }
        Column(Modifier.align(Alignment.BottomEnd), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!cam.follow) RoundButton(Icons.Rounded.MyLocation, "Back to me", 60.dp, Ink, Bright) { cam.followAgain() }
            RoundButton(Icons.Rounded.Route, "My routes", 60.dp, if (routesShown) Bright else Ink, if (routesShown) Ink else Bright) { routesShown = !routesShown }
            RoundButton(
                if (ride.recording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                if (ride.recording) "Stop recording and save" else "Record this route", 60.dp, if (ride.recording) Rec else Ink, if (ride.recording) Bright else Rec,
            ) {
                scope.launch {
                    val said = if (ride.recording) ride.stopRecording(null) else ride.record()
                    if (said != null) { ride.toast(said); ride.voice.announce(said) }
                    if (ride.justSaved != null && !ride.moving) routesShown = true // to give it a name
                }
            }
            RoundButton(Icons.Rounded.Mic, "Voice command", 72.dp, Bright, Ink, onTalk)
        }
        val links = androidx.compose.ui.platform.LocalUriHandler.current
        Text(
            "© OpenFreeMap © OpenMapTiles © OpenStreetMap contributors (ODbL), routes by FOSSGIS. Fix the map", color = Soft, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.BottomStart).clickable { runCatching { links.openUri("https://www.openstreetmap.org/fixthemap") } }.background(Ink.copy(alpha = 0.6f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

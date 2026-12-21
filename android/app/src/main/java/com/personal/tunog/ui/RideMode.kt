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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Speed
import com.personal.tunog.ui.theme.LocalLook
import com.personal.tunog.ui.theme.PlayerStyle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.personal.tunog.TunogApp
import com.personal.tunog.app
import com.personal.tunog.riding.LatLon
import com.personal.tunog.riding.Place
import com.personal.tunog.riding.RideCommand
import com.personal.tunog.riding.RideCommands
import com.personal.tunog.riding.RideRoute
import com.personal.tunog.riding.RideVoice
import com.personal.tunog.riding.Route
import com.personal.tunog.riding.Turn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration

import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

// The driving screen's own colours: dark, so it's easy on the eyes and doesn't glare at night.
private val Ink = Color(0xFF0B0D12)
private val Panel = Color(0xFF1C2233)
private val Line = Color(0xFF3A4152)
private val Soft = Color(0xFF9AA3B5)
private val Bright = Color(0xFFE9ECF2)
private val Accent = Color(0xFF4F86FF)

private const val HOLD_MS = 2000L

/**
 * Driving mode, for riding with the phone on the handlebar stand: full screen and landscape,
 * music on the left (near the stand), a racing-game minimap on the right.
 *  - swipe sideways for the next / previous song, up and down for volume (the app's own
 *    volume, so Android's "too loud" warning never appears);
 *  - hold a finger still anywhere for 2 seconds to give a voice command through the helmet;
 *  - tap the map to open it full screen, to look around or type a destination (only while
 *    stopped: the keyboard is locked while moving).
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
    DisposableEffect(Unit) { onDispose { voice.close() } }

    // microphone and location, asked for once
    fun has(perm: String) = context.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED
    var micOk by remember { mutableStateOf(has(Manifest.permission.RECORD_AUDIO)) }
    var locOk by remember { mutableStateOf(has(Manifest.permission.ACCESS_FINE_LOCATION)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        micOk = has(Manifest.permission.RECORD_AUDIO)
        locOk = has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    LaunchedEffect(Unit) {
        if (!micOk || !locOk) ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    if (locOk) FollowLocation(ride)

    val volume by app.rideVolume.collectAsStateWithLifecycle()
    var volumeShown by remember { mutableStateOf(false) }
    var holdAt by remember { mutableStateOf<Offset?>(null) }
    var mapOpen by remember { mutableStateOf(false) }
    val noTap = remember { mutableStateMapOf<String, Rect>() }
    var tapAt by remember { mutableLongStateOf(0L) }

    fun talk() {
        if (!micOk) { ride.toast("Microphone permission is off"); ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO)); return }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        ride.talk(p)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .rideGestures(
                enabled = !mapOpen,
                onNext = { p.controller.seekToNext() },
                onPrevious = { p.controller.seekToPrevious() },
                onVolume = { d -> volumeShown = true; app.rideVolume.value = (app.rideVolume.value + d * 1.2f).coerceIn(0f, 1f) },
                onVolumeEnd = { volumeShown = false },
                onHolding = { holdAt = it },
                onHold = { talk() },
                // a tap anywhere (but on the map or Exit) plays or pauses: there are no buttons to aim for
                onTap = { at ->
                    if (noTap.values.none { it.contains(at) }) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        p.toggle()
                        tapAt = System.currentTimeMillis()
                    }
                },
            )
    ) {
        // placed in fractions of the screen, as in the mockup, so wide phones and the M500 look alike:
        // volume panel at ~2%, music from ~10% to ~58%, map from ~62% with the turn panel under it
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth
            val h = maxHeight
            VolumePanel(
                volume, volumeShown,
                Modifier.padding(start = w * 0.022f, top = h * 0.05f, bottom = h * 0.06f).width(w * 0.054f).fillMaxHeight(),
            )
            MusicSide(
                p, ride, h,
                onExit = onExit,
                exitModifier = Modifier.onGloballyPositioned { noTap["exit"] = it.boundsInRoot() },
                modifier = Modifier.padding(start = w * 0.10f, top = h * 0.05f, bottom = h * 0.06f).width(w * 0.48f).fillMaxHeight(),
            )
            MapSide(
                ride, locOk, h,
                onOpen = { mapOpen = true },
                mapModifier = Modifier.onGloballyPositioned { noTap["map"] = it.boundsInRoot() },
                modifier = Modifier.align(Alignment.TopEnd).padding(end = w * 0.03f).width(w * 0.35f).fillMaxHeight(),
            )
        }

        // a big play / pause sign for a moment after a tap, so you know it took
        TapFlash(tapAt, p.isPlaying, Modifier.align(Alignment.Center))

        HoldRing(holdAt)

        // what's being heard / said
        RideBanner(ride, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))

        if (mapOpen) FullMap(ride, onTalk = { talk() }, onClose = { mapOpen = false })
    }
}

// ------------------------------------------------------------------ state

/** Everything driving mode keeps track of: position, the route, and the voice. */
@Stable
private class RideState(val app: TunogApp, val voice: RideVoice, val scope: CoroutineScope) {
    var here by mutableStateOf<LatLon?>(null)
    var accuracy by mutableFloatStateOf(999f)
    var bearing by mutableFloatStateOf(0f)
    var speedKmh by mutableFloatStateOf(0f)
    private var fixAt = 0L
    private var gpsAt = 0L

    var route by mutableStateOf<Route?>(null)
    var turn by mutableIntStateOf(0)
    var toTurn by mutableDoubleStateOf(0.0)
    var left by mutableDoubleStateOf(0.0)
    private var said = 0
    private var offCount = 0
    private var rerouteAt = 0L

    /** "Listening", "Thinking", or what was heard. */
    var heard by mutableStateOf<String?>(null)
    /** The last command heard, shown under the cover. */
    var lastHeard by mutableStateOf<String?>(null)
    var listening by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var messageAt by mutableLongStateOf(0L)

    /** Moving faster than a walk: typing is locked. */
    val moving: Boolean get() = speedKmh > 8f && System.currentTimeMillis() - fixAt < 6000

    fun toast(m: String) { message = m; messageAt = System.currentTimeMillis() }

    fun onLocation(l: Location) {
        val now = System.currentTimeMillis()
        val gps = l.provider == LocationManager.GPS_PROVIDER
        if (!gps && now - gpsAt < 8000) return // a GPS fix is better than a network guess
        if (gps) gpsAt = now
        fixAt = now
        here = LatLon(l.latitude, l.longitude)
        accuracy = if (l.hasAccuracy()) l.accuracy else 999f
        speedKmh = if (l.hasSpeed()) l.speed * 3.6f else 0f
        if (l.hasBearing() && l.speed > 1.5f) bearing = l.bearing
        follow()
    }

    private fun follow() {
        val r = route ?: return
        val pos = here ?: return
        if (RideRoute.distance(pos, r.to.at) < 35) {
            route = null
            if (!busy) voice.announce("You have arrived")
            toast("You have arrived")
            return
        }
        // past a turn: on to the next
        while (turn < r.turns.size && RideRoute.distance(pos, r.turns[turn].at) < 25) { turn++; said = 0 }
        // or already nearer the one after (a turn missed or cut short)
        while (turn + 1 < r.turns.size && RideRoute.distance(pos, r.turns[turn + 1].at) < RideRoute.distance(pos, r.turns[turn].at) &&
            RideRoute.distance(pos, r.turns[turn].at) > 150) { turn++; said = 0 }
        val t = r.turns.getOrNull(turn) ?: return
        toTurn = RideRoute.distance(pos, t.at)
        left = toTurn + r.turns.drop(turn).zipWithNext { a, b -> RideRoute.distance(a.at, b.at) }.sum()
        if (!busy) {
            if (said < 1 && toTurn in 140.0..450.0) { said = 1; voice.announce("In ${RideRoute.spokenDistance(toTurn)}, ${t.spoken().replaceFirstChar { it.lowercase() }}") }
            if (said < 2 && toTurn < 70) { said = 2; voice.announce(t.spoken()) }
        }
        // left the route: work out a new one
        if (accuracy < 40 && RideRoute.offPath(pos, r.path) > 60) offCount++ else offCount = 0
        val now = System.currentTimeMillis()
        if (offCount >= 4 && now - rerouteAt > 20_000) {
            rerouteAt = now; offCount = 0
            scope.launch {
                runCatching { RideRoute.route(pos, r.to) }.onSuccess { newRoute ->
                    startRoute(newRoute)
                    if (!busy) voice.announce("Rerouting")
                }
            }
        }
    }

    fun startRoute(r: Route?) {
        route = r; turn = 0; said = 0; offCount = 0
        r?.turns?.firstOrNull()?.let { t -> here?.let { toTurn = RideRoute.distance(it, t.at) } }
        left = r?.meters ?: 0.0
    }

    suspend fun goTo(place: Place): String {
        val from = here ?: return "I don't know where you are yet. Waiting for GPS."
        return runCatching { RideRoute.route(from, place) }.fold(
            onSuccess = { r -> startRoute(r); "Going to ${place.name}. ${RideRoute.spokenDistance(r.meters)}, about ${RideRoute.spokenTime(r.seconds)}." },
            onFailure = { "I couldn't work out a route. Check the internet connection." },
        )
    }

    /** Listens for one command (music paused meanwhile), carries it out and says what happened. */
    fun talk(p: PlayerUi) {
        if (busy) return
        busy = true
        scope.launch {
            val c = p.controller
            val wasPlaying = c.isPlaying
            if (wasPlaying) c.pause()
            listening = true
            heard = null
            val alts = voice.listen { heard = it }
            listening = false
            var resume = wasPlaying
            val reply: String? = if (alts == null) {
                "Sorry, I didn't catch that"
            } else {
                heard = alts.first()
                lastHeard = alts.first()
                when (val cmd = RideCommands.parse(alts)) {
                    RideCommand.Pause -> { resume = false; "Paused" }
                    RideCommand.Resume -> { resume = true; null }
                    RideCommand.Next -> { c.seekToNext(); resume = true; null }
                    RideCommand.Previous -> { c.seekToPrevious(); resume = true; null }
                    RideCommand.Louder -> { app.rideVolume.value = (app.rideVolume.value + 0.15f).coerceAtMost(1f); "Volume ${(app.rideVolume.value * 100).roundToInt()}" }
                    RideCommand.Quieter -> { app.rideVolume.value = (app.rideVolume.value - 0.15f).coerceAtLeast(0.05f); "Volume ${(app.rideVolume.value * 100).roundToInt()}" }
                    RideCommand.WhatsPlaying -> if (p.item == null) "Nothing is playing" else "This is ${p.titleText} by ${p.subtitleText}"
                    RideCommand.StopRoute -> if (route == null) "There's no route to stop" else { startRoute(null); "Navigation ended" }
                    is RideCommand.Navigate -> {
                        val found = runCatching { RideRoute.search(cmd.place, here) }.getOrNull()
                        when {
                            found == null -> "I couldn't search. Check the internet connection."
                            found.isEmpty() -> "I couldn't find ${cmd.place}"
                            else -> goTo(found.first())
                        }
                    }
                    is RideCommand.Play -> {
                        // try each way the words were heard until one matches something
                        val choice = withContext(Dispatchers.Default) {
                            alts.asSequence().map { RideCommands.parse(listOf(it)) }.filterIsInstance<RideCommand.Play>()
                                .firstNotNullOfOrNull { RideCommands.resolve(app, it) }
                        }
                        if (choice == null) "I couldn't find ${cmd.what} in your music"
                        else {
                            resume = false
                            voice.say(choice.reply)
                            p.playList(choice.items, choice.start, choice.shuffle)
                            toast(choice.reply)
                            null
                        }
                    }
                    is RideCommand.Unknown -> "Sorry, I didn't understand ${cmd.heard}"
                }
            }
            if (reply != null) { toast(reply); voice.say(reply) }
            if (resume && !c.isPlaying) { if (c.playbackState == androidx.media3.common.Player.STATE_IDLE) c.prepare(); c.play() }
            heard = null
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
        val listener = LocationListener { ride.onLocation(it) }
        // a recent position to start from (the freshest any source has), so the map shows at once
        runCatching {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
                .filter { System.currentTimeMillis() - it.time < 60 * 60_000L }
                .maxByOrNull { it.time }?.let(ride::onLocation)
        }
        // GPS for riding; Wi-Fi/network positions until GPS has a fix (indoors, at the start)
        runCatching { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper()) }
        for (p in listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)) runCatching {
            if (p in lm.allProviders && lm.isProviderEnabled(p)) lm.requestLocationUpdates(p, 3000L, 0f, listener, Looper.getMainLooper())
        }
        onDispose { lm.removeUpdates(listener) }
    }
}

// ------------------------------------------------------------------ gestures

/**
 * One finger, three meanings, sized for gloves:
 *  - held still for 2 s (small wobbles allowed): [onHold];
 *  - dragged sideways: next / previous song when let go;
 *  - dragged up or down: volume, as it moves.
 * A quick tap is left to whatever is under the finger (the buttons). The events are watched
 * before the buttons see them, so a swipe or hold that starts on a button doesn't press it.
 */
private fun Modifier.rideGestures(
    enabled: Boolean,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onVolume: (Float) -> Unit,
    onVolumeEnd: () -> Unit,
    onHolding: (Offset?) -> Unit,
    onHold: () -> Unit,
    onTap: (Offset) -> Unit,
): Modifier = if (!enabled) this else pointerInput(Unit) {
    val slop = 28.dp.toPx()
    val swipe = 90.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val start = down.position
        // swipes from the very top or bottom edge bring back Android's bars: not ours
        val edge = 40.dp.toPx()
        if (start.y < edge || start.y > size.height - edge) return@awaitEachGesture
        onHolding(start)
        // 0 = let go (a tap), 1 = sideways, 2 = up/down; null = held for the whole 2 s
        val outcome = withTimeoutOrNull(HOLD_MS) {
            var result = -1
            while (result < 0) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id }
                if (ch == null || !ch.pressed) { result = 0; break }
                val d = ch.position - start
                if (abs(d.x) > slop || abs(d.y) > slop) {
                    ch.consume()
                    result = if (abs(d.x) > abs(d.y)) 1 else 2
                }
            }
            result
        }
        onHolding(null)
        when (outcome) {
            0 -> onTap(start)
            null -> {
                onHold()
                // swallow the rest of the touch so the button underneath doesn't click too
                do {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    ev.changes.forEach { it.consume() }
                } while (ev.changes.any { it.pressed })
            }
            else -> {
                var lastY = start.y
                var dx = 0f
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    ch.consume()
                    if (outcome == 2) { onVolume((lastY - ch.position.y) / size.height); lastY = ch.position.y }
                    else dx = ch.position.x - start.x
                    if (!ch.pressed) break
                }
                if (outcome == 1) { if (dx < -swipe) onNext() else if (dx > swipe) onPrevious() }
                else onVolumeEnd()
            }
        }
    }
}

/** A ring that fills around the finger during the 2-second hold. */
@Composable
private fun HoldRing(at: Offset?) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(at) {
        progress.snapTo(0f)
        if (at != null) {
            delay(250) // not for quick taps
            progress.animateTo(1f, tween((HOLD_MS - 250).toInt(), easing = LinearEasing))
        }
    }
    if (at == null || progress.value == 0f) return
    val r = with(LocalDensity.current) { 56.dp.toPx() }
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(Panel.copy(alpha = 0.55f), r, at)
        drawArc(
            Accent, -90f, 360f * progress.value, false,
            topLeft = Offset(at.x - r, at.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
            style = Stroke(10f, cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
    }
}

// ------------------------------------------------------------------ music side

private fun durationLabelOf(ms: Long) = com.personal.tunog.library.durationLabel(ms)

@Composable
private fun RoundButton(icon: ImageVector, label: String, size: Int, fill: Color, tint: Color, border: Color? = null, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(fill)
            .then(if (border != null) Modifier.border(2.dp, border, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size((size * 0.45f).dp)) }
}

/** "Listening…" with the words as they come in. */
@Composable
private fun RideBanner(ride: RideState, modifier: Modifier) {
    AnimatedVisibility(ride.busy, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Row(
            Modifier.background(Panel, RoundedCornerShape(28.dp)).border(2.dp, Accent, RoundedCornerShape(28.dp))
                .padding(horizontal = 20.dp, vertical = 12.dp).widthIn(max = 560.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Mic, null, tint = Accent, modifier = Modifier.size(26.dp))
            Text(
                ride.heard?.let { "“$it”" } ?: if (ride.listening) "Listening…" else "One moment…",
                color = Bright, fontSize = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ map side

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

/** You, as a white arrow; [degrees] turns it (0 = pointing up). */
@Composable
private fun PlayerArrow(degrees: Float, modifier: Modifier) {
    Canvas(modifier.rotate(degrees)) {
        val w = size.width; val h = size.height
        val path = Path().apply {
            moveTo(w / 2, 0f); lineTo(w, h); lineTo(w / 2, h * 0.75f); lineTo(0f, h); close()
        }
        drawPath(path, Bright)
        drawPath(path, Accent, style = Stroke(4f))
    }
}

/**
 * OpenStreetMap's own map, turned dark: the colours are inverted and then turned half-way
 * round the colour wheel, so roads go dark grey but water stays blue and parks green.
 */
private val NightMap: android.graphics.ColorFilter = run {
    val invert = android.graphics.ColorMatrix(floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f,
    ))
    val hue180 = android.graphics.ColorMatrix(floatArrayOf(
        -0.574f, 1.430f, 0.144f, 0f, 0f,
        0.426f, 0.430f, 0.144f, 0f, 0f,
        0.426f, 1.430f, -0.856f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))
    val dim = android.graphics.ColorMatrix().apply { setScale(0.85f, 0.85f, 0.9f, 1f) }
    val m = android.graphics.ColorMatrix(dim)
    m.preConcat(hue180)
    m.preConcat(invert)
    android.graphics.ColorMatrixColorFilter(m)
}

/**
 * The map: OpenStreetMap, darkened, with the route in blue. The minimap ([interactive] off)
 * follows you heading-up and zooms out as you speed up; the full map can be dragged and
 * pinched, north up, until "follow me" is pressed.
 */
@Composable
private fun RideMapView(ride: RideState, interactive: Boolean, modifier: Modifier, follow: Boolean = true) {
    val context = LocalContext.current
    val map = remember {
        Configuration.getInstance().apply {
            userAgentValue = "PhoenixVinyl/0.1 (personal music player; github.com/MishaalKallun/Phoenix-vinyl)"
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
        }
        MapView(context).apply {
            setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK)
            overlayManager.tilesOverlay.setColorFilter(NightMap)
            setMultiTouchControls(interactive)
            isClickable = interactive
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 4.0
            maxZoomLevel = 19.0
            overlayManager.tilesOverlay.loadingBackgroundColor = android.graphics.Color.rgb(20, 24, 33)
            overlayManager.tilesOverlay.loadingLineColor = android.graphics.Color.rgb(20, 24, 33)
            controller.setZoom(if (interactive) 15.0 else 17.0)
            ride.here?.let { controller.setCenter(GeoPoint(it.lat, it.lon)) }
        }
    }
    DisposableEffect(map) {
        map.onResume()
        onDispose { map.onPause(); map.onDetach() }
    }
    var shownRoute by remember { mutableStateOf<Route?>(null) }
    var line by remember { mutableStateOf<Polyline?>(null) }
    var zoomedFor by remember { mutableIntStateOf(-1) }
    AndroidView({ map }, modifier) { m ->
        val r = ride.route
        if (r !== shownRoute) {
            line?.let { m.overlays.remove(it) }
            line = r?.let {
                Polyline(m).apply {
                    setPoints(it.path.map { p -> GeoPoint(p.lat, p.lon) })
                    outlinePaint.color = android.graphics.Color.rgb(79, 134, 255)
                    outlinePaint.strokeWidth = 14f
                    outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                    m.overlays.add(this)
                }
            }
            shownRoute = r
            m.invalidate()
        }
        val here = ride.here
        if (!interactive) {
            // zoom out a little at speed so the next turn shows up sooner
            val band = when { ride.speedKmh < 35 -> 0; ride.speedKmh < 70 -> 1; else -> 2 }
            if (band != zoomedFor) { m.controller.setZoom(17.0 - band); zoomedFor = band }
            m.mapOrientation = -ride.bearing
        }
        if (follow && here != null) m.controller.setCenter(GeoPoint(here.lat, here.lon))
    }
}

/**
 * The map full screen: look around, or type where to go (only while stopped; while moving,
 * hold the mic button and say it).
 */
@Composable
private fun FullMap(ride: RideState, onTalk: () -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var follow by remember { mutableStateOf(true) }
    val moving = ride.moving
    LaunchedEffect(moving) { if (moving) { keyboard?.hide(); focus.clearFocus() } }
    BackHandler(onBack = onClose)

    fun search() {
        if (query.isBlank() || moving) return
        keyboard?.hide()
        searching = true
        scope.launch {
            results = runCatching { RideRoute.search(query, ride.here) }.getOrElse { ride.toast("Couldn't search. Check the internet."); emptyList() }
            if (results.isEmpty()) ride.toast("Nothing found for “$query”")
            searching = false
        }
    }

    Box(Modifier.fillMaxSize().background(Ink)) {
        if (ride.here != null) RideMapView(ride, interactive = true, Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); follow = false }
        }, follow = follow)
        else Text("Finding GPS…", color = Soft, modifier = Modifier.align(Alignment.Center))
        if (ride.here != null) PlayerArrow(ride.bearing, Modifier.align(Alignment.Center).size(28.dp).then(if (follow) Modifier else Modifier.size(0.dp)))

        Column(Modifier.align(Alignment.TopStart).padding(12.dp).widthIn(max = 520.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(Panel).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, "Close the map", tint = Bright)
                }
                Spacer(Modifier.width(10.dp))
                TextField(
                    value = query, onValueChange = { query = it }, enabled = !moving, singleLine = true,
                    placeholder = { Text(if (moving) "Stop to type, or hold the mic and say it" else "Where to?") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Panel, unfocusedContainerColor = Panel, disabledContainerColor = Panel,
                        focusedTextColor = Bright, unfocusedTextColor = Bright, disabledTextColor = Soft,
                        focusedPlaceholderColor = Soft, unfocusedPlaceholderColor = Soft, disabledPlaceholderColor = Soft,
                        focusedLeadingIconColor = Soft, unfocusedLeadingIconColor = Soft, disabledLeadingIconColor = Soft,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
                        cursorColor = Accent,
                    ),
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.weight(1f),
                )
            }
            if (searching) Text("Searching…", color = Soft, modifier = Modifier.padding(start = 70.dp, top = 8.dp))
            if (results.isNotEmpty()) LazyColumn(
                Modifier.padding(start = 66.dp, top = 8.dp).background(Panel, RoundedCornerShape(16.dp)).height(240.dp),
            ) {
                items(results) { place ->
                    Column(
                        Modifier.fillMaxWidth().clickable {
                            results = emptyList(); query = ""
                            scope.launch { val msg = ride.goTo(place); ride.toast(msg); ride.voice.announce(msg) }
                            follow = true
                        }.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(place.name, color = Bright, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val km = ride.here?.let { RideRoute.shortDistance(RideRoute.distance(it, place.at)) }
                        Text(listOfNotNull(km, place.detail.ifBlank { null }).joinToString(" · "), color = Soft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // where the route goes, and ending it
        ride.route?.let { r ->
            Row(
                Modifier.align(Alignment.BottomStart).padding(12.dp).background(Panel, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Flag, null, tint = Accent)
                Text("${r.to.name} · ${RideRoute.shortDistance(ride.left)}", color = Bright, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp).widthIn(max = 300.dp))
                Text("End route", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape).clickable { ride.startRoute(null); ride.toast("Navigation stopped") }.padding(horizontal = 10.dp, vertical = 8.dp))
            }
        }

        Column(Modifier.align(Alignment.BottomEnd).padding(12.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!follow) RoundButton(Icons.Rounded.MyLocation, "Follow me", 56, Panel, Bright, border = Line) { follow = true }
            RoundButton(Icons.Rounded.Mic, "Voice command", 68, Panel, if (ride.listening) Accent else Color(0xFF8FB0FF), border = Accent, onClick = onTalk)
            Text("© OpenStreetMap contributors", color = Soft, fontSize = 10.sp)
        }
        RideBanner(ride, Modifier.align(Alignment.TopCenter).padding(top = 80.dp))
    }
}

// ------------------------------------------------------------------ the screen, after the mockup

/** The volume in its own tall panel on the left; brighter while it's being changed. */
@Composable
private fun VolumePanel(volume: Float, active: Boolean, modifier: Modifier) {
    Column(
        modifier.background(Panel.copy(alpha = 0.55f), RoundedCornerShape(16.dp)).border(1.dp, Line, RoundedCornerShape(16.dp))
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.VolumeUp, null, tint = Soft, modifier = Modifier.size(22.dp))
        Box(
            Modifier.padding(vertical = 12.dp).weight(1f).width(if (active) 14.dp else 10.dp).clip(CircleShape).background(Line),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                Modifier.fillMaxWidth().fillMaxHeight(volume)
                    .background(Brush.verticalGradient(listOf(Bright, Accent)), CircleShape),
            )
        }
        Text("${(volume * 100).roundToInt()}", color = if (active) Bright else Soft, fontSize = 15.sp, fontFamily = FontFamily.Monospace)
    }
}

/** A rounded outlined chip: Exit, the clock, what was heard. */
@Composable
private fun Chip(modifier: Modifier = Modifier, fill: Color = Panel.copy(alpha = 0.6f), content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.background(fill, RoundedCornerShape(12.dp)).border(1.dp, Line, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Exit and the status pill on top, the song in the middle, what was said under it. No buttons: tap, swipe, hold. */
@Composable
private fun MusicSide(p: PlayerUi, ride: RideState, h: Dp, onExit: () -> Unit, exitModifier: Modifier, modifier: Modifier) {
    val md = p.item?.mediaMetadata
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    LaunchedEffect(p.controller) {
        while (true) {
            position = p.controller.currentPosition
            duration = p.controller.duration.coerceAtLeast(0L)
            delay(500)
        }
    }
    BoxWithConstraints(modifier) {
        val width = maxWidth
        Column(Modifier.fillMaxSize()) {
            // Exit on the left, time / battery / headset on the right
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Chip(exitModifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onExit)) {
                    Icon(Icons.Rounded.Close, null, tint = Bright, modifier = Modifier.size(20.dp))
                    Text("Exit", color = Bright, fontSize = 17.sp, modifier = Modifier.padding(start = 6.dp))
                }
                Spacer(Modifier.weight(1f))
                StatusPill(ride)
            }
            Spacer(Modifier.weight(1f))

            // the cover in the chosen style, then the song
            Row(verticalAlignment = Alignment.CenterVertically) {
                RideCover(md?.artworkUri, p.isPlaying, p.titleText, p.subtitleText, maxHeight = h * 0.46f, maxWidth = width * 0.56f)
                Column(Modifier.padding(start = 22.dp).weight(1f)) {
                    Text(
                        if (p.item == null) "Hold the screen and say what to play" else p.titleText,
                        color = Bright, fontSize = (h.value * 0.068f).sp, lineHeight = (h.value * 0.078f).sp,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (p.item != null) Text(
                        p.subtitleText, color = Soft, fontSize = (h.value * 0.045f).sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
                    )
                    if (!p.isRadio && duration > 0) {
                        val f = (position.toFloat() / duration).coerceIn(0f, 1f)
                        BoxWithConstraints(Modifier.padding(top = 22.dp).fillMaxWidth().height(16.dp), contentAlignment = Alignment.CenterStart) {
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Line))
                            Box(Modifier.fillMaxWidth(f).height(6.dp).clip(CircleShape).background(Accent))
                            Box(Modifier.offset(x = (maxWidth - 16.dp) * f).size(16.dp).background(Accent, CircleShape))
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(durationLabelOf(position), color = Soft, fontSize = 15.sp)
                            Text(durationLabelOf(duration), color = Soft, fontSize = 15.sp)
                        }
                    }
                }
            }

            // the last thing said back for a few seconds, otherwise the last command heard
            val msg = ride.message
            var showMsg by remember { mutableStateOf(false) }
            LaunchedEffect(ride.messageAt) { if (msg != null) { showMsg = true; delay(4000); showMsg = false } }
            val line = when {
                showMsg && msg != null -> msg
                ride.lastHeard != null -> "“${ride.lastHeard}”"
                else -> "Hold the screen to speak"
            }
            Chip(Modifier.padding(top = h * 0.045f)) {
                Icon(Icons.Rounded.Mic, null, tint = Accent, modifier = Modifier.size(20.dp))
                Text(line, color = Bright, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

/** The cover the way the chosen look shows albums: sleeve and record, jewel case, tape... */
@Composable
private fun RideCover(art: Any?, playing: Boolean, title: String, subtitle: String, maxHeight: Dp, maxWidth: Dp) {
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
            PlayerStyle.Modern -> ModernCover(art, playing, Modifier.size(hgt))
        }
    }
}

/** Time, battery and whether the helmet headset is there (the phone's own bars are hidden). */
@Composable
private fun StatusPill(ride: RideState) {
    val context = LocalContext.current
    var now by remember { mutableStateOf("") }
    var battery by remember { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) {
        val fmt = android.text.format.DateFormat.getTimeFormat(context)
        val bm = context.getSystemService(android.os.BatteryManager::class.java)
        while (true) {
            now = fmt.format(java.util.Date())
            battery = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            delay(15_000)
        }
    }
    Chip {
        Text(now, color = Bright, fontSize = 17.sp)
        if (battery >= 0) {
            Icon(
                if (battery > 20) Icons.Rounded.BatteryFull else Icons.Rounded.BatteryAlert, null,
                tint = if (battery > 20) Soft else Color(0xFFFF8A80),
                modifier = Modifier.padding(start = 12.dp).size(20.dp).rotate(90f),
            )
            Text("$battery%", color = Soft, fontSize = 15.sp, modifier = Modifier.padding(start = 2.dp))
        }
        Icon(
            if (ride.voice.headset) Icons.Rounded.Headset else Icons.Rounded.Mic, null,
            tint = if (ride.listening) Accent else Soft, modifier = Modifier.padding(start = 12.dp).size(20.dp),
        )
    }
}

/** The round minimap with an "N"-style notch (the way you're heading), and the turn / speed panel under it. */
@Composable
private fun MapSide(ride: RideState, locOk: Boolean, h: Dp, onOpen: () -> Unit, mapModifier: Modifier, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val d = minOf(maxWidth * 0.92f, h * 0.70f)
        Box(Modifier.align(Alignment.TopCenter).padding(top = h * 0.065f).size(d)) {
            Box(
                mapModifier.fillMaxSize().clip(CircleShape).border(4.dp, Line, CircleShape).clickable(onClick = onOpen),
                contentAlignment = Alignment.Center,
            ) {
                if (locOk && ride.here != null) {
                    RideMapView(ride, interactive = false, Modifier.fillMaxSize())
                    PlayerArrow(0f, Modifier.size(d * 0.11f))
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize().background(Color(0xFF141821)).padding(24.dp),
                    ) {
                        Icon(Icons.Rounded.MyLocation, null, tint = Soft)
                        Text(if (locOk) "Finding GPS…" else "Location is off", color = Soft, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            // the notch: north when the map is north-up, else the way you're heading
            val heading = ride.route != null || ride.speedKmh > 5
            Box(
                Modifier.align(Alignment.TopCenter).offset(y = (-4).dp).size(width = 46.dp, height = 34.dp)
                    .background(Ink, RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (heading) compass(ride.bearing) else "N", color = Bright, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }

        // the turn and your speed, in a panel standing on the bottom edge
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Panel.copy(alpha = 0.7f), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .border(1.dp, Line, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val t = ride.route?.turns?.getOrNull(ride.turn)
            if (t != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.background(Accent, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(turnIcon(t), null, tint = Bright, modifier = Modifier.size(26.dp))
                        Text(RideRoute.shortDistance(ride.toTurn), color = Bright, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                    }
                    Text(
                        t.spoken(), color = Bright, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = if (t != null) 4.dp else 0.dp)) {
                Icon(Icons.Rounded.Speed, null, tint = Soft, modifier = Modifier.size(24.dp))
                Text("${ride.speedKmh.roundToInt()}", color = Bright, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                Text(" km/h", color = Soft, fontSize = 17.sp)
            }
        }
    }
}

private fun compass(bearing: Float): String =
    listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(((bearing % 360 + 360) % 360 + 22.5f) / 45f).toInt() % 8]

/** The play or pause sign, big, for a moment after a tap. */
@Composable
private fun TapFlash(at: Long, playing: Boolean, modifier: Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(at) { if (at > 0) { shown = true; delay(700); shown = false } }
    AnimatedVisibility(shown, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Box(Modifier.size(120.dp).background(Ink.copy(alpha = 0.75f), CircleShape).border(2.dp, Accent, CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (playing) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null, tint = Bright, modifier = Modifier.size(64.dp))
        }
    }
}

package com.personal.tunog.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import kotlinx.coroutines.delay

/**
 * The music video's picture. While it's on screen the player decodes video; when it goes
 * away the video track is switched off, so audio-only listening costs no extra battery.
 */
@Composable
fun VideoSurface(p: PlayerUi, modifier: Modifier = Modifier) {
    val c = p.controller
    val surface = remember { arrayOfNulls<SurfaceView>(1) }
    DisposableEffect(c) {
        if (videoViews++ == 0) {
            c.trackSelectionParameters = c.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false).build()
        }
        onDispose {
            // detach only our own picture: another video view may already have taken over
            surface[0]?.let { c.clearVideoSurfaceView(it) }
            if (--videoViews == 0) {
                c.trackSelectionParameters = c.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
            }
        }
    }
    val size = p.videoSize
    val ratio = if (size.width > 0 && size.height > 0) size.width * size.pixelWidthHeightRatio / size.height else 16f / 9f
    Box(modifier, contentAlignment = Alignment.Center) {
        // fit the picture inside the space, keeping its shape
        AndroidView(
            factory = { ctx -> SurfaceView(ctx).also { surface[0] = it; c.setVideoSurfaceView(it) } },
            modifier = Modifier.aspectRatio(ratio),
        )
        if (size.width == 0 || p.buffering) CircularProgressIndicator(color = Color.White.copy(alpha = 0.8f))
    }
}

/** How many video views are on screen; video decoding is switched off when it drops to 0. */
private var videoViews = 0

/** The video in Now Playing: rounded, 16:9, with a full-screen button. */
@Composable
fun VideoPanel(p: PlayerUi, onFullscreen: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Color.Black)) {
        VideoSurface(p, Modifier.fillMaxSize())
        IconButton(
            onClick = onFullscreen,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(40.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape),
        ) { Icon(Icons.Rounded.Fullscreen, "Full screen", tint = Color.White) }
    }
}

/**
 * Full-screen video: landscape, no system bars. Tap to show the controls for a few seconds;
 * Back or the exit button returns. The screen stays on while it plays.
 */
@Composable
fun VideoFullscreen(p: PlayerUi, onExit: () -> Unit) {
    val view = LocalView.current
    val activity = view.context as? Activity
    DisposableEffect(activity) {
        val window = activity?.window
        val bars = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        val before = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            window?.appBars()
            view.keepScreenOn = false
            if (before != null) activity.requestedOrientation = before
        }
    }
    BackHandler(onBack = onExit)

    var touch by remember { mutableIntStateOf(0) }
    var hud by remember { mutableStateOf(true) }
    LaunchedEffect(touch) { hud = true; delay(3500); hud = false }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { if (hud) hud = false else touch++ } }
            .swipeToSkip(onNext = { p.controller.seekToNext() }, onPrevious = { p.controller.seekToPrevious() }),
    ) {
        VideoSurface(p, Modifier.fillMaxSize())
        AnimatedVisibility(hud, enter = fadeIn(tween(200)), exit = fadeOut(tween(500)), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))) {
                Text(
                    p.titleText, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.TopStart).padding(20.dp).fillMaxWidth(0.8f),
                )
                IconButton(onClick = onExit, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                    Icon(Icons.Rounded.FullscreenExit, "Leave full screen", tint = Color.White)
                }
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { p.controller.seekToPrevious(); touch++ }, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                    IconButton(
                        onClick = { p.toggle(); touch++ },
                        modifier = Modifier.padding(horizontal = 28.dp).size(72.dp).background(Color.White.copy(alpha = 0.2f), CircleShape),
                    ) {
                        Icon(if (p.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/pause", tint = Color.White, modifier = Modifier.size(44.dp))
                    }
                    IconButton(onClick = { p.controller.seekToNext(); touch++ }, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                }
            }
        }
    }
}

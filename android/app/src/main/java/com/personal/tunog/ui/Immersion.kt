package com.personal.tunog.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.tunog.app
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.personal.tunog.ui.theme.LocalLook
import com.personal.tunog.ui.theme.PlayerStyle
import kotlinx.coroutines.delay

/**
 * Immersion mode: the whole screen is just the player (turntable, CD player or tape deck),
 * with no app or system bars, in portrait or landscape. Tap once to bring back the controls
 * for a few seconds; Back or the exit button leaves. The screen stays on while it's open.
 */
@Composable
fun ImmersionMode(p: PlayerUi, onExit: () -> Unit) {
    // Drawn over the app's own (edge-to-edge) window, which already covers the whole
    // display; the status and navigation bars are hidden while it's open.
    val view = LocalView.current
    val window = (view.context as? Activity)?.window
    DisposableEffect(window) {
        val bars = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE // edge swipe peeks them
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            window?.appBars() // back to the app's usual: status bar hidden, navigation bar shown
            view.keepScreenOn = false
        }
    }
    BackHandler(onBack = onExit)
    ImmersionContent(p, onExit)
}

@Composable
private fun ImmersionContent(p: PlayerUi, onExit: () -> Unit) {
    val c = p.controller
    val md = p.item?.mediaMetadata
    val app = LocalContext.current.app
    var subsOn by remember { androidx.compose.runtime.mutableStateOf(app.lyrics.immersionSubtitles) }
    var position by remember { mutableLongStateOf(c.currentPosition) }
    var duration by remember { mutableLongStateOf(c.duration) }
    LaunchedEffect(c) {
        while (true) {
            position = c.currentPosition
            duration = c.duration
            delay(if (subsOn) 200 else 500)
        }
    }
    // the song's synced lyrics, shown as subtitles under the player when turned on
    val item = p.item
    val lyricsChanges by app.lyrics.changes.collectAsStateWithLifecycle()
    var lyrics by remember(item?.mediaId) { androidx.compose.runtime.mutableStateOf<com.personal.tunog.lyrics.Lyrics?>(null) }
    LaunchedEffect(item?.mediaId, subsOn, lyricsChanges) {
        if (subsOn && !p.isRadio && item != null) lyrics = runCatching { app.lyrics.load(item) }.getOrNull()
    }
    val subs = lyrics?.takeIf { subsOn && !p.isRadio && it.synced && it.lines.isNotEmpty() }
    val lyricsOffset = remember(item?.mediaId, lyricsChanges) { item?.let { app.lyrics.offset(it) } ?: 0L }
    val romajiMode = remember(lyricsChanges) { app.lyrics.romajiMode }
    // Controls show for a few seconds after a tap, then fade away again.
    var hudTouch by remember { mutableIntStateOf(0) }
    var hud by remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(hudTouch) {
        if (hudTouch > 0) {
            hud = true
            delay(4000)
            hud = false
        }
    }

    val info = NowInfo(
        title = p.titleText, artist = p.subtitleText,
        positionMs = position, durationMs = if (duration > 0) duration else 0L,
        track = p.currentIndex + 1, tracks = p.queue.size,
    )
    val colors = MaterialTheme.colorScheme
    val style = LocalLook.current.style

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(colors.surfaceContainerLowest)
            .pointerInput(Unit) { detectTapGestures { if (hud) hud = false else hudTouch++ } }
            .swipeToSkip(onNext = { c.seekToNext() }, onPrevious = { c.seekToPrevious() }),
        contentAlignment = Alignment.Center,
    ) {
        // The whole screen is the player: turntable, CD player, tape player, or a radio set.
        // With subtitles on, the player moves up and the lyrics get a strip of their own
        // below it, so they never sit on top of the cover.
        val wide = maxWidth > maxHeight
        Column(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                ImmersionDevice(p, info, md?.artworkUri, landscape = maxWidth > maxHeight, modifier = Modifier.fillMaxSize())
            }
            AnimatedVisibility(subs != null) {
                subs?.let {
                    SubtitleStrip(
                        it, position - lyricsOffset, if (it.hasRomaji) romajiMode else com.personal.tunog.lyrics.RomajiMode.Off,
                        Modifier.fillMaxWidth().height(if (wide) 104.dp else 128.dp).padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                }
            }
        }

        AnimatedVisibility(hud, enter = fadeIn(tween(250)), exit = fadeOut(tween(600)), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                val chip = Modifier.background(colors.surfaceContainerHigh.copy(alpha = 0.7f), androidx.compose.foundation.shape.CircleShape)
                Row(Modifier.align(Alignment.TopEnd).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!p.isRadio) IconButton(
                        onClick = { subsOn = !subsOn; app.lyrics.immersionSubtitles = subsOn; hudTouch++ },
                        modifier = chip,
                    ) {
                        Icon(
                            Icons.Rounded.FormatQuote, if (subsOn) "Hide lyrics" else "Show lyrics",
                            tint = if (subsOn) colors.primary else colors.onSurface,
                        )
                    }
                    IconButton(onClick = onExit, modifier = chip) { Icon(Icons.Rounded.FullscreenExit, "Leave immersion mode") }
                }

                // a solid panel, so the controls stay readable over any player — only where
                // the player has no skip and play buttons of its own (the turntable and the
                // radio); elsewhere it would just repeat the controls already on screen
                if (p.isRadio || style == PlayerStyle.Vinyl) Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .background(colors.surfaceContainerHigh, androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(p.titleText, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    Text(
                        p.subtitleText, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(top = 8.dp)) {
                        IconButton(onClick = { c.seekToPrevious(); hudTouch++ }) { Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(32.dp)) }
                        FilledIconButton(onClick = { p.toggle(); hudTouch++ }, modifier = Modifier.size(60.dp)) {
                            Icon(if (p.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/pause", Modifier.size(34.dp))
                        }
                        IconButton(onClick = { c.seekToNext(); hudTouch++ }) { Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(32.dp)) }
                    }
                }
            }
        }
    }
}

/**
 * Lyrics as subtitles: the line being sung (with its romaji under it when shown), and the
 * next line faintly below. Each new line fades in over the last.
 */
@Composable
private fun SubtitleStrip(l: com.personal.tunog.lyrics.Lyrics, positionMs: Long, romaji: com.personal.tunog.lyrics.RomajiMode, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val current = l.lines.indexOfLast { it.timeMs <= positionMs + 250 }
    fun mainOf(line: com.personal.tunog.lyrics.LyricLine) =
        (if (romaji == com.personal.tunog.lyrics.RomajiMode.Only && !line.romaji.isNullOrBlank()) line.romaji else line.text).ifBlank { "♪" }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        AnimatedContent(
            targetState = current,
            transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(200)) },
            label = "subtitle",
        ) { i ->
            val line = l.lines.getOrNull(i)
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    line?.let { mainOf(it) } ?: "♪", style = MaterialTheme.typography.titleLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = colors.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
                val sub = line?.romaji?.takeIf { romaji == com.personal.tunog.lyrics.RomajiMode.Under && it.isNotBlank() && it != line.text }
                if (sub != null) Text(
                    sub, style = MaterialTheme.typography.bodyMedium, color = colors.primary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
            }
        }
        val next = l.lines.drop(current + 1).firstOrNull { it.text.isNotBlank() }
        if (next != null) Text(
            mainOf(next), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant.copy(alpha = 0.6f),
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
        )
    }
}

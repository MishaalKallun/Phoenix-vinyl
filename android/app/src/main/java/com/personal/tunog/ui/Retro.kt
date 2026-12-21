package com.personal.tunog.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.tunog.library.durationLabel
import com.personal.tunog.playback.Spectrum
import kotlinx.coroutines.delay

// ------------------------------------------------------------------ palette & bits

internal val Metal = Color(0xFF3A404C)
internal val MetalLight = Color(0xFF5A6272)
internal val MetalDark = Color(0xFF1C2027)
internal val Lcd = Color(0xFF050906)
val LcdGreen = Color(0xFF7CFF4F)
internal val LcdDim = Color(0xFF1C3A16)
internal val TitleBar = Brush.horizontalGradient(listOf(Color(0xFF2A3550), Color(0xFF4A5C86), Color(0xFF2A3550)))

internal fun lcdText(size: TextUnit, glow: Boolean = true, color: Color = LcdGreen) = TextStyle(
    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = size, color = color,
    shadow = if (glow) Shadow(color.copy(alpha = 0.7f), blurRadius = 10f) else null,
)

/** Raised (or, pressed, sunken) beveled panel edges, as on 90s desktop software. */
internal fun Modifier.bevel(sunken: Boolean = false, width: Dp = 2.dp) = this.then(
    Modifier.border(width, Brush.linearGradient(
        if (sunken) listOf(Color.Black.copy(alpha = 0.7f), Color.White.copy(alpha = 0.18f))
        else listOf(Color.White.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.7f)),
        start = Offset.Zero, end = Offset(1f, 1f) * 4000f,
    ), RectangleShape)
)

/**
 * Spectrum levels while this is on screen (the analyzer only runs while someone watches).
 * Counts as watching only while the app is visible, so it stops with the screen off.
 */
@Composable
fun rememberSpectrum(playing: Boolean): androidx.compose.runtime.State<FloatArray> {
    androidx.lifecycle.compose.LifecycleStartEffect(Unit) {
        Spectrum.watchers++
        onStopOrDispose { Spectrum.watchers-- }
    }
    LaunchedEffect(playing) {
        // let the bars settle when the music stops, then stop redrawing them
        if (!playing) while (Spectrum.idle()) delay(33)
    }
    // handed on as a State and read only while drawing, so ~30 updates a second redraw the
    // bars without recomposing the screen around them
    return Spectrum.levels.collectAsStateWithLifecycle()
}

/** LED-segment spectrum bars with falling peak caps. */
@Composable
fun SpectrumBars(levels: () -> FloatArray, modifier: Modifier = Modifier, segments: Int = 12) {
    val peaks = remember { FloatArray(Spectrum.BANDS) }
    Canvas(modifier) {
        val levels = levels()
        val n = levels.size
        val gap = size.width * 0.012f
        val w = (size.width - gap * (n - 1)) / n
        val segH = size.height / segments
        for (i in 0 until n) {
            val v = levels[i]
            peaks[i] = if (v > peaks[i]) v else (peaks[i] - 0.012f).coerceAtLeast(0f)
            val lit = (v * segments).toInt()
            val x = i * (w + gap)
            for (s in 0 until segments) {
                val y = size.height - (s + 1) * segH
                val c = when {
                    s >= segments * 0.85 -> Color(0xFFFF4A3D)
                    s >= segments * 0.6 -> Color(0xFFFFD23D)
                    else -> LcdGreen
                }
                drawRect(if (s < lit) c else LcdDim.copy(alpha = 0.55f), Offset(x, y + segH * 0.15f), Size(w, segH * 0.7f))
            }
            val py = size.height - peaks[i] * size.height
            drawRect(Color.White.copy(alpha = 0.85f), Offset(x, py - segH * 0.25f), Size(w, segH * 0.25f))
        }
    }
}

/** A chunky beveled key; it dips in while pressed. */
@Composable
internal fun RetroKey(label: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier, wide: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .height(30.dp)
            .width(if (wide) 46.dp else 36.dp)
            .background(Brush.verticalGradient(if (pressed) listOf(MetalDark, Metal) else listOf(MetalLight, Metal)))
            .bevel(sunken = pressed)
            .then(if (onClick != null) Modifier.clickable(interactionSource = source, indication = null, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDCE2EC)))
    }
}

private fun DrawScope.brushedMetal() {
    drawRect(Brush.verticalGradient(listOf(MetalLight, Metal, MetalDark)))
    var y = 0f
    var i = 0
    while (y < size.height) {
        drawLine(Color.White.copy(alpha = if (i % 2 == 0) 0.035f else 0.015f), Offset(0f, y), Offset(size.width, y), 1f)
        y += 2.5f; i++
    }
}

// ------------------------------------------------------------------ the player window

data class RetroControls(
    val prev: () -> Unit, val play: () -> Unit, val pause: () -> Unit,
    val stop: () -> Unit, val next: () -> Unit,
)

/**
 * The desktop player's main window: title bar, a green LCD with the time, scrolling title
 * and a live spectrum analyzer, a seek groove and, when [controls] are given, transport keys.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RetroWindow(
    art: Any?,
    info: NowInfo,
    playing: Boolean,
    modifier: Modifier = Modifier,
    quality: String = "",
    controls: RetroControls? = null,
) {
    val levels = rememberSpectrum(playing)
    Column(modifier.background(Metal).bevel()) {
        // title bar
        Row(
            Modifier.fillMaxWidth().height(20.dp).background(TitleBar).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("PHOENIX VINYL", style = TextStyle(fontSize = 10.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6ECF7)), modifier = Modifier.weight(1f))
            repeat(3) { Box(Modifier.padding(start = 3.dp).size(9.dp).background(Metal).bevel(width = 1.dp)) }
        }
        Box(Modifier.fillMaxWidth()) {
            Canvas(Modifier.matchParentSize()) { brushedMetal() }
            Column(Modifier.padding(8.dp)) {
                Row(Modifier.fillMaxWidth().height(96.dp)) {
                    // LCD: state, time, spectrum
                    Column(
                        Modifier.weight(1f).fillMaxHeight().background(Lcd).bevel(sunken = true).padding(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (playing) "▶" else "❚❚", style = lcdText(11.sp))
                            Spacer(Modifier.width(6.dp))
                            Text(durationLabel(info.positionMs).padStart(5, '0'), style = lcdText(26.sp))
                        }
                        SpectrumBars({ levels.value }, Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    // cover in a sunken frame
                    Box(Modifier.fillMaxHeight().aspectRatio(1f).background(Lcd).bevel(sunken = true).padding(3.dp)) {
                        Artwork(art, Modifier.fillMaxSize(), corner = 0)
                    }
                }
                Spacer(Modifier.height(6.dp))
                // scrolling title, like the marquee of old players
                Box(Modifier.fillMaxWidth().background(Lcd).bevel(sunken = true).padding(horizontal = 6.dp, vertical = 4.dp)) {
                    Text(
                        "${info.track}. ${info.artist} - ${info.title} (${durationLabel(info.durationMs)})   ***   ",
                        style = lcdText(13.sp), maxLines = 1,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, velocity = 40.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(quality.ifBlank { "STEREO" }.uppercase(), style = lcdText(10.sp, glow = false, color = Color(0xFFB6F59A)), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${info.track}/${info.tracks}", style = lcdText(10.sp, glow = false, color = Color(0xFFB6F59A)))
                }
                Spacer(Modifier.height(6.dp))
                // seek groove
                Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                    drawRect(Color.Black.copy(alpha = 0.6f), Offset(0f, size.height * 0.35f), Size(size.width, size.height * 0.3f))
                    val x = (size.width - 22.dp.toPx()) * info.progress
                    drawRect(Brush.verticalGradient(listOf(MetalLight, MetalDark)), Offset(x, 0f), Size(22.dp.toPx(), size.height))
                    drawRect(Color.White.copy(alpha = 0.3f), Offset(x, 0f), Size(22.dp.toPx(), 1.5f))
                }
                if (controls != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RetroKey("⏮", controls.prev)
                        RetroKey("▶", controls.play)
                        RetroKey("❚❚", controls.pause)
                        RetroKey("■", controls.stop)
                        RetroKey("⏭", controls.next)
                        Spacer(Modifier.weight(1f))
                        Text("STEREO", style = lcdText(9.sp, glow = playing, color = if (playing) LcdGreen else LcdDim))
                    }
                }
            }
        }
    }
}

/** The playlist window: the queue as green text on black, the current song highlighted. */
@Composable
fun RetroPlaylist(p: PlayerUi, modifier: Modifier = Modifier) {
    val state = rememberLazyListState()
    val order = p.playOrder
    LaunchedEffect(p.currentIndex) {
        val at = order.indexOf(p.currentIndex)
        if (at >= 0) state.animateScrollToItem((at - 3).coerceAtLeast(0))
    }
    Column(modifier.background(Metal).bevel()) {
        Row(Modifier.fillMaxWidth().height(20.dp).background(TitleBar).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("PLAYLIST", style = TextStyle(fontSize = 10.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6ECF7)), modifier = Modifier.weight(1f))
            Text(songs(order.size).uppercase(), style = TextStyle(fontSize = 9.sp, color = Color(0xFFB8C2D6)))
        }
        LazyColumn(state = state, modifier = Modifier.fillMaxSize().padding(6.dp).background(Lcd).bevel(sunken = true).padding(4.dp)) {
            itemsIndexed(order, key = { _, i -> i }) { n, i ->
                val item = p.queue.getOrNull(i) ?: return@itemsIndexed
                val md = item.mediaMetadata
                val now = i == p.currentIndex
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (now) Color(0xFF203A86) else Color.Transparent)
                        .clickable { p.controller.seekTo(i, 0); p.controller.play() }
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                ) {
                    Text(
                        "${n + 1}. ${md.artist ?: ""} - ${md.title ?: ""}",
                        style = lcdText(12.sp, glow = now, color = if (now) Color.White else LcdGreen),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    md.durationMs?.takeIf { it > 0 }?.let { Text("  " + durationLabel(it),style = lcdText(12.sp, glow = false, color = if (now) Color.White else LcdGreen)) }
                }
            }
        }
    }
}

/** Immersion mode for the desktop player: the main window and the playlist window. */
@Composable
fun RetroFace(p: PlayerUi, info: NowInfo, art: Any?, landscape: Boolean) {
    val c = p.controller
    val controls = RetroControls(
        prev = { c.seekToPrevious() }, play = { c.play() }, pause = { c.pause() },
        stop = { c.pause(); c.seekTo(0) }, next = { c.seekToNext() },
    )
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF0E4D57), Color(0xFF0A2E45), Color(0xFF071C2B))))) {
        // a desktop of the era: teal wallpaper with the player windows on it
        if (landscape) {
            Row(Modifier.fillMaxSize().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                RetroWindow(art, info, p.isPlaying, Modifier.weight(1.1f), quality = info.quality, controls = controls)
                RetroPlaylist(p, Modifier.weight(0.9f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 30.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RetroWindow(art, info, p.isPlaying, Modifier.fillMaxWidth(), quality = info.quality, controls = controls)
                RetroPlaylist(p, Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}

/** Mini player / style picker: a little LCD with dancing bars. */
@Composable
fun RetroMini(spinning: Boolean, height: Dp) {
    val levels = rememberSpectrum(spinning)
    Box(Modifier.height(height).width(height * 1.3f).clip(RectangleShape).background(Metal).bevel(width = 1.5.dp).padding(height * 0.08f)) {
        Box(Modifier.fillMaxSize().background(Lcd).padding(height * 0.06f)) {
            val still = remember { FloatArray(8) { 0.18f + 0.5f * ((((it * 2) * 7) % 5) / 5f) } }
            val shown = remember { FloatArray(8) }
            SpectrumBars({ if (spinning) levels.value.let { l -> for (i in 0 until 8) shown[i] = l[i * 2]; shown } else still }, Modifier.fillMaxSize(), segments = 7)
        }
    }
}

/** Album pages: the cover in a beveled frame with an LCD label. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RetroHero(art: Any?, title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().background(Metal).bevel().padding(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Lcd).bevel(sunken = true).padding(4.dp)) {
            Artwork(art, Modifier.fillMaxSize(), corner = 0)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().background(Lcd).bevel(sunken = true).padding(horizontal = 6.dp, vertical = 4.dp)) {
            Text("$subtitle - $title   ***   ", style = lcdText(13.sp), maxLines = 1, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, velocity = 35.dp))
        }
    }
}


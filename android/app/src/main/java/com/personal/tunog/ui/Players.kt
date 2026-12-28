package com.personal.tunog.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.personal.tunog.library.durationLabel
import com.personal.tunog.ui.theme.LocalLook
import com.personal.tunog.ui.theme.PlayerStyle
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Turns while [spinning] (one turn per [periodMs]) and stops where it is. Advanced every
 * frame by the time that passed, so there's no hitch at the end of each turn (restarting a
 * one-turn animation held the disc still for a frame, which showed at CD speed).
 */
@Composable
fun rememberSpin(spinning: Boolean, periodMs: Int): State<Float> {
    val rotation = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(spinning, periodMs) {
        if (!spinning) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val turned = 360f * ((now - last) / 1_000_000f) / periodMs
                    rotation.floatValue = (rotation.floatValue + turned) % 360f
                }
                last = now
            }
        }
    }
    return rotation
}

/** What the current song looks like, in whichever player the user picked. */
data class NowInfo(
    val title: String,
    val artist: String,
    val positionMs: Long,
    val durationMs: Long,
    val track: Int,
    val tracks: Int,
    /** e.g. "FLAC · 16-bit · 96 kHz", for players that show it. */
    val quality: String = "",
) {
    val progress: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** Now Playing centerpiece for the chosen style. */
@Composable
fun PlayerArt(art: Any?, playing: Boolean, info: NowInfo, modifier: Modifier = Modifier) {
    when (LocalLook.current.style) {
        PlayerStyle.Vinyl -> SleeveWithRecord(art, playing, modifier, progress = info.progress, tonearm = true)
        PlayerStyle.CD -> Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            JewelCaseWithDisc(art, playing)
            Spacer(Modifier.height(14.dp))
            CdLcd(info, playing)
        }
        PlayerStyle.Cassette -> CassetteDeck(art, info, playing, modifier)
        PlayerStyle.Retro -> RetroWindow(art, info, playing, modifier.fillMaxWidth(), quality = info.quality)
        PlayerStyle.Modern -> ModernCover(art, playing, modifier)
    }
}

/** Small spinning thing for the mini player, empty states and the style picker. */
@Composable
fun SpinningMedium(art: Any?, spinning: Boolean, height: Dp, style: PlayerStyle = LocalLook.current.style) {
    when (style) {
        PlayerStyle.Vinyl -> VinylRecord(art, spinning, Modifier.size(height))
        PlayerStyle.CD -> CdDisc(art, spinning, Modifier.size(height))
        PlayerStyle.Cassette -> Cassette(art, null, null, 0.35f, spinning, Modifier.height(height).width(height * 1.58f), compact = true)
        PlayerStyle.Retro -> RetroMini(spinning, height)
        PlayerStyle.Modern -> ModernMini(art, height)
    }
}

// ---------------------------------------------------------------- CD

private val rainbow = listOf(
    Color(0xFFFF6B6B), Color(0xFFFFD166), Color(0xFF8CE99A), Color(0xFF66D9E8),
    Color(0xFF748FFC), Color(0xFFDA77F2), Color(0xFFFF6B6B),
)

/** A compact disc: art printed on top, an iridescent shimmer, and the clear centre hub. */
@Composable
fun CdDisc(label: Any?, spinning: Boolean, modifier: Modifier = Modifier) {
    val rotation by rememberSpin(spinning, 1300)
    val hole = MaterialTheme.colorScheme.surfaceContainerLow
    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        // Drawn once into a texture that only turns: re-drawing the printed disc, its shimmer
        // and round clip every frame was heavy for the M500 at full-screen sizes.
        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = rotation; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
            Box(
                Modifier.fillMaxSize().clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFFF2F5F8), Color(0xFFB9C3CE))))
            ) {
                if (label != null) AsyncImage(cover(label), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                val c = center
                drawCircle(Brush.sweepGradient(rainbow, c), r, alpha = if (label == null) 0.45f else 0.16f)
                // clear plastic hub
                drawCircle(Color(0xFFDCE3EA).copy(alpha = 0.92f), r * 0.32f)
                drawCircle(Color.White.copy(alpha = 0.7f), r * 0.32f, style = Stroke(r * 0.012f))
                drawCircle(Color(0xFFAAB4BF), r * 0.2f, style = Stroke(r * 0.018f))
                drawCircle(hole, r * 0.085f)
                drawCircle(Color.White.copy(alpha = 0.55f), r, style = Stroke(r * 0.02f))
            }
        }
        // light catches the disc in the same place while it turns
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(
                Brush.sweepGradient(
                    0f to Color.Transparent, 0.08f to Color.White.copy(alpha = 0.35f), 0.16f to Color.Transparent,
                    0.5f to Color.Transparent, 0.58f to Color.White.copy(alpha = 0.25f), 0.66f to Color.Transparent,
                    center = center,
                ),
                r,
            )
        }
    }
}

/** Jewel case with the disc sliding out while it plays. */
@Composable
fun JewelCaseWithDisc(art: Any?, spinning: Boolean, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val case = maxWidth * 0.74f
        val travel = maxWidth - case
        val out by animateFloatAsState(
            if (spinning) 1f else 0.3f,
            animationSpec = spring(dampingRatio = 0.75f, stiffness = 90f),
            label = "discOut",
        )
        Box(Modifier.fillMaxWidth().height(case)) {
            CdDisc(
                art, spinning,
                Modifier.size(case * 0.92f).align(Alignment.CenterStart).offset(x = travel * out + case * 0.04f),
            )
            Box(
                Modifier.size(case).align(Alignment.CenterStart)
                    .shadow(16.dp, RoundedCornerShape(2.dp))
                    .clip(RoundedCornerShape(2.dp))
            ) {
                Artwork(art, Modifier.fillMaxSize(), corner = 0)
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    // hinge strip on the left edge
                    drawRect(Color.White.copy(alpha = 0.16f), Offset.Zero, Size(w * 0.07f, size.height))
                    var x = w * 0.012f
                    while (x < w * 0.07f) {
                        drawLine(Color.White.copy(alpha = 0.22f), Offset(x, 0f), Offset(x, size.height), 1f)
                        x += w * 0.014f
                    }
                    drawLine(Color.Black.copy(alpha = 0.35f), Offset(w * 0.07f, 0f), Offset(w * 0.07f, size.height), 2f)
                    // glossy plastic front
                    drawRect(
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = 0.0f), 0.38f to Color.White.copy(alpha = 0.0f),
                            0.45f to Color.White.copy(alpha = 0.18f), 0.55f to Color.White.copy(alpha = 0.0f),
                            start = Offset.Zero, end = Offset(w, size.height),
                        )
                    )
                }
                Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(2.dp)))
            }
        }
    }
}

/** Backlit LCD readout: track number, time and a play indicator. */
@Composable
fun CdLcd(info: NowInfo, playing: Boolean, modifier: Modifier = Modifier) {
    val glow = Color(0xFF7FF3FF)
    val style = TextStyle(
        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = glow,
        shadow = Shadow(glow.copy(alpha = 0.8f), blurRadius = 12f),
    )
    val ghost = style.copy(color = glow.copy(alpha = 0.08f), shadow = null)
    Row(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF07161C), Color(0xFF0B2229))))
            .border(1.dp, Color(0xFF2B4A55), RoundedCornerShape(6.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Text("TRK 88", style = ghost)
            Text("TRK %02d".format(info.track.coerceIn(0, 99)), style = style)
        }
        Box {
            Text("88:88", style = ghost)
            Text(if (info.durationMs > 0) durationLabel(info.positionMs).padStart(5, '0').takeLast(5) else "--:--", style = style)
        }
        Text(if (playing) "▶" else "❚❚", style = style.copy(fontSize = 14.sp))
    }
}

// ---------------------------------------------------------------- cassette

private val ShellDark = Color(0xFF232227)
private val ShellEdge = Color(0xFF3A3940)
private val LabelPaper = Color(0xFFF3E7CC)
private val TapeBrown = Color(0xFF3B2A1F)
private val HubWhite = Color(0xFFEDE6D8)

/** Cassette in a deck: the tape plays left to right, and the label carries the song. */
@Composable
fun CassetteDeck(art: Any?, info: NowInfo, playing: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2E2C33), Color(0xFF1B1A1F))))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Cassette(art, info.title, info.artist, info.progress, playing, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(10.dp))
        // tape counter
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val counter = (info.positionMs / 1000).toInt().coerceIn(0, 999)
            Row(
                Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF1A1A1A)).padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                "%03d".format(counter).forEach { d ->
                    Text(
                        d.toString(),
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFFF4EAD5)),
                        modifier = Modifier.background(Color(0xFF2C2C2C), RoundedCornerShape(2.dp)).padding(horizontal = 3.dp),
                    )
                }
            }
            Text(
                if (playing) "● PLAY" else "■ STOP",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * A compact cassette. Tape winds from the left reel to the right one as [progress] goes
 * 0 -> 1, and each reel turns at the speed that keeps the tape moving steadily.
 */
@Composable
fun Cassette(
    art: Any?,
    title: String?,
    artist: String?,
    progress: Float,
    playing: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val accent = MaterialTheme.colorScheme.primary
    val second = MaterialTheme.colorScheme.secondary
    var angleL by remember { mutableFloatStateOf(0f) }
    var angleR by remember { mutableFloatStateOf(0f) }
    val p by animateFloatAsState(progress, tween(600), label = "tape")

    // pack radii as fractions of width; area of tape is conserved between the two reels
    val hub = 0.06f
    val full = 0.165f
    fun pack(f: Float) = sqrt(hub * hub + (full * full - hub * hub) * f.coerceIn(0f, 1f))
    val rl = pack(1f - p)
    val rr = pack(p)

    LaunchedEffect(playing) {
        var last = 0L
        while (playing) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = (now - last) / 1e9f
                    val v = 70f * hub // degrees·width per second at the tape
                    angleL += v / rl * dt
                    angleR += v / rr * dt
                }
                last = now
            }
        }
    }

    BoxWithConstraints(modifier.aspectRatio(1.58f)) {
        val w = maxWidth
        val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            drawShell()
            // label paper
            val lx = size.width * 0.06f
            val ly = size.height * 0.07f
            val lw = size.width * 0.88f
            val lh = size.height * 0.6f
            drawRoundRect(LabelPaper, Offset(lx, ly), Size(lw, lh), CornerRadius(size.width * 0.015f))
            drawRect(accent, Offset(lx, ly + lh * 0.62f), Size(lw, lh * 0.07f))
            drawRect(second, Offset(lx, ly + lh * 0.71f), Size(lw, lh * 0.04f))
            // window with tape and reels
            val win = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        size.width * 0.22f, size.height * 0.36f, size.width * 0.78f, size.height * 0.6f,
                        CornerRadius(size.height * 0.06f),
                    )
                )
            }
            val cy = size.height * 0.48f
            val cl = Offset(size.width * 0.32f, cy)
            val cr = Offset(size.width * 0.68f, cy)
            // reel holes in the label
            drawCircle(Color(0xFF15141A), size.width * 0.075f, cl)
            drawCircle(Color(0xFF15141A), size.width * 0.075f, cr)
            clipPath(win) {
                drawRect(Color(0xFF1C1A20))
                drawTapePack(cl, rl * size.width)
                drawTapePack(cr, rr * size.width)
                // tape running along the bottom of the window
                drawLine(TapeBrown, Offset(cl.x, cy + rl * size.width), Offset(cr.x, cy + rr * size.width), size.width * 0.006f)
                drawRect(Color.White.copy(alpha = 0.06f), Offset(0f, size.height * 0.36f), Size(size.width, size.height * 0.05f))
            }
            drawReelHub(cl, hub * size.width, angleL)
            drawReelHub(cr, hub * size.width, angleR)
            drawPath(win, Color.White.copy(alpha = 0.18f), style = Stroke(1.5f))
        }
        if (!compact) {
            // song on the label: art on the left like a J-card, typed title on the right
            Row(
                Modifier
                    .offset(x = w * 0.09f, y = h * 0.1f)
                    .width(w * 0.82f)
                    .height(h * 0.22f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (art != null) {
                    AsyncImage(
                        cover(art), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(2.dp)),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF2A2230)),
                    )
                    Text(
                        artist ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Color(0xFF5A4A55)),
                    )
                }
                Text(
                    "A", modifier = Modifier.padding(start = 6.dp),
                    style = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Color(0xFF2A2230)),
                )
            }
        }
    }
}

private fun DrawScope.drawShell() {
    val r = CornerRadius(size.width * 0.04f)
    drawRoundRect(Brush.verticalGradient(listOf(ShellEdge, ShellDark)), size = size, cornerRadius = r)
    // bottom trapezoid where the tape meets the head
    val path = Path().apply {
        moveTo(size.width * 0.18f, size.height)
        lineTo(size.width * 0.24f, size.height * 0.76f)
        lineTo(size.width * 0.76f, size.height * 0.76f)
        lineTo(size.width * 0.82f, size.height)
        close()
    }
    drawPath(path, Color(0xFF2E2D34))
    drawPath(path, Color.White.copy(alpha = 0.08f), style = Stroke(1.5f))
    listOf(0.36f, 0.64f).forEach { drawCircle(Color(0xFF111015), size.width * 0.018f, Offset(size.width * it, size.height * 0.88f)) }
    listOf(0.47f, 0.5f, 0.53f).forEach {
        drawRect(Color(0xFF111015), Offset(size.width * it - size.width * 0.008f, size.height * 0.84f), Size(size.width * 0.016f, size.height * 0.08f))
    }
    // screws
    listOf(Offset(0.035f, 0.07f), Offset(0.965f, 0.07f), Offset(0.035f, 0.93f), Offset(0.965f, 0.93f), Offset(0.5f, 0.71f)).forEach {
        val c = Offset(size.width * it.x, size.height * it.y)
        drawCircle(Color(0xFF55545C), size.width * 0.014f, c)
        drawLine(Color(0xFF222127), c - Offset(size.width * 0.009f, 0f), c + Offset(size.width * 0.009f, 0f), 1.5f)
    }
    drawRoundRect(Color.White.copy(alpha = 0.07f), size = size, cornerRadius = r, style = Stroke(2f))
}

private fun DrawScope.drawTapePack(c: Offset, r: Float) {
    drawCircle(TapeBrown, r, c)
    var g = r * 0.92f
    while (g > r * 0.45f) {
        drawCircle(Color.White.copy(alpha = 0.035f), g, c, style = Stroke(1f))
        g -= r * 0.09f
    }
}

private fun DrawScope.drawReelHub(c: Offset, r: Float, angle: Float) {
    drawCircle(HubWhite, r, c)
    rotate(angle, c) {
        for (i in 0 until 6) {
            val a = Math.toRadians(i * 60.0)
            val inner = Offset(c.x + (r * 0.42f * cos(a)).toFloat(), c.y + (r * 0.42f * sin(a)).toFloat())
            val outer = Offset(c.x + (r * 0.92f * cos(a)).toFloat(), c.y + (r * 0.92f * sin(a)).toFloat())
            drawLine(Color(0xFF9B9283), inner, outer, r * 0.16f, cap = StrokeCap.Round)
        }
    }
    drawCircle(Color(0xFF15141A), r * 0.38f, c)
    drawCircle(Color(0xFF9B9283), r, c, style = Stroke(r * 0.08f))
}

// ---------------------------------------------------------------- turntable

/**
 * Tonearm drawn over [SleeveWithRecord]'s box. It swings onto the record when playing and
 * moves inward across the grooves as the song progresses.
 */
@Composable
fun Tonearm(playing: Boolean, progress: Float, modifier: Modifier = Modifier) {
    val target = if (playing) 20f + 10f * progress else -6f
    val angle by animateFloatAsState(target, spring(dampingRatio = 0.7f, stiffness = 60f), label = "tonearm")
    Canvas(
        modifier.graphicsLayer {
            transformOrigin = TransformOrigin(0.955f, 0.1f)
            rotationZ = angle
        }
    ) {
        val hgt = size.height
        val pivot = Offset(size.width * 0.955f, hgt * 0.1f)
        val tip = Offset(pivot.x, pivot.y + hgt * 0.8f)
        val metal = Brush.linearGradient(listOf(Color(0xFFE9ECEF), Color(0xFF9AA1A8)), pivot, tip)
        // counterweight behind the pivot
        drawRoundRect(
            Color(0xFF3A3A3F), Offset(pivot.x - hgt * 0.035f, pivot.y - hgt * 0.14f),
            Size(hgt * 0.07f, hgt * 0.1f), CornerRadius(hgt * 0.012f),
        )
        drawLine(metal, pivot, Offset(tip.x, tip.y - hgt * 0.07f), hgt * 0.02f, cap = StrokeCap.Round)
        // headshell and cartridge
        drawRoundRect(
            Color(0xFF2A2A2E), Offset(tip.x - hgt * 0.03f, tip.y - hgt * 0.09f),
            Size(hgt * 0.06f, hgt * 0.1f), CornerRadius(hgt * 0.01f),
        )
        drawRect(Color(0xFFC9A227), Offset(tip.x - hgt * 0.012f, tip.y - hgt * 0.005f), Size(hgt * 0.024f, hgt * 0.012f))
        // pivot base
        drawCircle(Color(0xFF2A2A2E), hgt * 0.075f, pivot)
        drawCircle(metal, hgt * 0.05f, pivot)
        drawCircle(Color(0xFF55595E), hgt * 0.018f, pivot)
    }
}

/** Album / playlist header art in the chosen style. */
@Composable
fun AlbumHero(art: Any?, spinning: Boolean, title: String, subtitle: String, modifier: Modifier = Modifier) {
    when (LocalLook.current.style) {
        PlayerStyle.Vinyl -> SleeveWithRecord(art, spinning, modifier)
        PlayerStyle.CD -> JewelCaseWithDisc(art, spinning, modifier)
        PlayerStyle.Cassette -> Cassette(art, title, subtitle, if (spinning) 0.5f else 0.15f, spinning, modifier.fillMaxWidth())
        PlayerStyle.Retro -> RetroHero(art, title, subtitle, modifier)
        PlayerStyle.Modern -> ModernHero(art, spinning, modifier)
    }
}
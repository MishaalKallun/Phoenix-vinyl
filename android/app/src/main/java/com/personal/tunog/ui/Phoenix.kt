package com.personal.tunog.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.tunog.R
import com.personal.tunog.library.durationLabel
import com.personal.tunog.playback.Spectrum
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ------------------------------------------------------------------ palette & shapes

private val Ember = Color(0xFFFF5A1F)
private val Gold = Color(0xFFFFB020)
private val Flare = Color(0xFFFFE38A)
private val Crimson = Color(0xFFB0200C)
private val Ash = Color(0xFF140806)

// The phoenix from the app icon (a 108-unit canvas): flame wings, inner feathers and crest.
private val wingOuter = PathParser().parsePathString(
    "M54,30 C60,40 74,38 84,30 C80,44 70,52 58,56 L54,66 L50,56 C38,52 28,44 24,30 C34,38 48,40 54,30z",
).toPath()
private val wingInner = PathParser().parsePathString(
    "M54,38 C58,45 66,46 72,42 C68,50 62,53 57,55 L54,61 L51,55 C46,53 40,50 36,42 C42,46 50,45 54,38z",
).toPath()
private val crest = PathParser().parsePathString("M54,24 C57,28 57,33 54,36 C51,33 51,28 54,24z").toPath()

private fun fire(size: TextUnit, color: Color, weight: FontWeight = FontWeight.Bold, glow: Boolean = true) = TextStyle(
    fontFamily = FontFamily.Serif, fontWeight = weight, fontSize = size, color = color,
    shadow = if (glow) Shadow(Ember.copy(alpha = 0.8f), blurRadius = 18f) else null,
)

/** Seconds of flame time: runs full speed while playing, smoulders slowly while paused. */
@Composable
private fun rememberFlameTime(playing: Boolean): State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        var last = 0L
        val speed = if (playing) 1f else 0.25f
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) t.floatValue += (now - last) / 1e9f * speed
                last = now
            }
        }
    }
    return t
}

// ------------------------------------------------------------------ the ember orb

/**
 * Phoenix's "medium": the cover as a slowly turning ember orb, ringed by flames that leap with
 * the music (from the spectrum analyzer), with the phoenix's wings spread behind it and embers
 * drifting up. [wings] and [embers] are left off for the small versions.
 */
@Composable
fun PhoenixOrb(
    art: Any?,
    playing: Boolean,
    modifier: Modifier = Modifier,
    wings: Boolean = true,
    embers: Boolean = true,
) {
    val levels = rememberSpectrum(playing).value
    val spin by rememberSpin(playing, 24_000)
    val time = rememberFlameTime(playing)
    val bass = (levels[0] + levels[1] + levels[2] + levels[3]) / 4f
    val orb = if (wings) 0.46f else 0.66f // small versions: mostly orb, a short flame fringe

    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val t = time.value
            val c = center
            val r = size.minDimension / 2
            val orbR = r * orb

            // halo, breathing with the bass
            val halo = r * (0.92f + 0.10f * bass)
            drawCircle(
                Brush.radialGradient(listOf(Ember.copy(alpha = 0.55f), Gold.copy(alpha = 0.14f), Color.Transparent), c, halo),
                halo, c,
            )

            // wings, beating gently
            if (wings) {
                val flap = 1f + 0.035f * sin(t * 2.1f) + 0.07f * bass
                withTransform({
                    translate(c.x, c.y)
                    scale(r / 31f * flap, r / 31f, Offset.Zero)
                    translate(-54f, -47f)
                }) {
                    drawPath(wingOuter, Brush.verticalGradient(listOf(Flare, Gold, Ember, Crimson), startY = 28f, endY = 66f), alpha = 0.95f)
                    drawPath(wingInner, Brush.verticalGradient(listOf(Flare, Gold), startY = 38f, endY = 61f), alpha = 0.8f)
                    drawPath(crest, Flare)
                }
            }

            // ring of flame tongues: low notes at the bottom, highs at the top
            val n = 44
            val turn = Math.toRadians(spin * 0.25).toFloat()
            for (i in 0 until n) {
                val a = i * 2f * PI.toFloat() / n + turn
                val up = (1f - sin(a)) / 2f // 0 at the bottom … 1 at the top (screen y points down)
                val band = levels[(up * (Spectrum.BANDS - 1)).toInt().coerceIn(0, Spectrum.BANDS - 1)]
                val flicker = 0.5f + 0.5f * sin(t * 7.3f + i * 1.7f)
                val len = orbR * (0.08f + 0.10f * flicker + 0.55f * band) * (if (wings) 1f else 0.42f)
                val start = orbR * 1.03f
                val dir = Offset(cos(a), sin(a))
                val from = c + dir * start
                val to = c + dir * (start + len)
                drawLine(
                    Brush.linearGradient(listOf(Flare, Gold, Ember.copy(alpha = 0.6f), Color.Transparent), from, to),
                    from, to, strokeWidth = orbR * 0.085f, cap = StrokeCap.Round,
                )
            }

            // embers drifting up
            if (embers) {
                for (k in 0 until 28) {
                    val seed = k * 37.7f
                    val life = 3.5f + (k % 5)
                    val ph = ((t + seed) % life) / life
                    // spread wide so they rise past the orb's sides, not hidden behind it
                    val side = if (k % 2 == 0) 1f else -1f
                    val h = sin(k * 12.9898f) * 43758.547f
                    val spread = h - kotlin.math.floor(h) // a steady pseudo-random 0..1 per ember
                    val x = c.x + side * r * (0.35f + 0.6f * spread) + sin(t * 1.3f + seed) * r * 0.07f
                    val y = c.y + r * 0.95f - ph * r * 1.9f
                    val col = if (k % 3 == 0) Flare else if (k % 3 == 1) Gold else Ember
                    drawCircle(col.copy(alpha = (1f - ph) * 0.95f), r * 0.02f * (1f - ph) + 2f, Offset(x, y))
                }
            }
        }

        // the cover, turning slowly inside its glowing rim
        Box(
            Modifier.fillMaxSize(orb)
                .graphicsLayer { rotationZ = spin }
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF5A1A08), Ash))),
            contentAlignment = Alignment.Center,
        ) {
            if (art != null) Artwork(art, Modifier.fillMaxSize(), corner = 0)
            else Image(painterResource(R.drawable.icon_phoenix_fg), null, Modifier.fillMaxSize(0.95f))
        }
        Canvas(Modifier.fillMaxSize(orb)) {
            val r = size.minDimension / 2
            // warm glaze and a molten rim
            drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color.Transparent, Ember.copy(alpha = 0.35f)), center, r), r)
            drawCircle(Brush.sweepGradient(listOf(Flare, Ember, Gold, Crimson, Flare), center), r - 2.dp.toPx(), style = Stroke(3.dp.toPx()))
        }
    }
}

/** Mini player, empty states and the style picker: the orb without wings or embers. */
@Composable
fun PhoenixMini(art: Any?, spinning: Boolean, height: Dp) {
    PhoenixOrb(art, spinning, Modifier.size(height), wings = false, embers = false)
}

// ------------------------------------------------------------------ immersion

/** Immersion mode for Phoenix: the orb with its wings spread on a dark ember sky. */
@Composable
fun PhoenixFace(
    art: Any?,
    info: NowInfo,
    playing: Boolean,
    landscape: Boolean,
    prev: () -> Unit,
    toggle: () -> Unit,
    next: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.radialGradient(listOf(Color(0xFF3E1408), Color(0xFF170705), Color.Black), radius = 1400f),
        ),
    ) {
        if (landscape) {
            Row(Modifier.fillMaxSize().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                PhoenixOrb(art, playing, Modifier.fillMaxHeight())
                Spacer(Modifier.width(24.dp))
                PhoenixDeck(info, playing, prev, toggle, next, Modifier.weight(1f))
            }
        } else {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                PhoenixOrb(art, playing, Modifier.fillMaxWidth().widthIn(max = 460.dp))
                Spacer(Modifier.height(20.dp))
                PhoenixDeck(info, playing, prev, toggle, next, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PhoenixDeck(info: NowInfo, playing: Boolean, prev: () -> Unit, toggle: () -> Unit, next: () -> Unit, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(info.title, style = fire(22.sp, Color(0xFFFFEBD9)), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(info.artist, style = fire(15.sp, Color(0xFFE6A47C), FontWeight.Medium, glow = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(18.dp))
        EmberLine(info.progress, Modifier.fillMaxWidth().height(14.dp))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(durationLabel(info.positionMs), style = fire(11.sp, Color(0xFFC98A66), FontWeight.Normal, glow = false), modifier = Modifier.weight(1f))
            Text(durationLabel(info.durationMs), style = fire(11.sp, Color(0xFFC98A66), FontWeight.Normal, glow = false))
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            EmberKey("⏮", 52.dp, prev)
            EmberKey(if (playing) "❚❚" else "▶", 72.dp, toggle)
            EmberKey("⏭", 52.dp, next)
        }
    }
}

/** A burning fuse for the song's progress, with a bright spark at the current spot. */
@Composable
private fun EmberLine(progress: Float, modifier: Modifier) {
    Canvas(modifier) {
        val y = size.height / 2
        drawLine(Color(0xFF3A1A10), Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), cap = StrokeCap.Round)
        val x = size.width * progress
        drawLine(Brush.horizontalGradient(listOf(Crimson, Ember, Gold), 0f, x.coerceAtLeast(1f)), Offset(0f, y), Offset(x, y), 3.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(Brush.radialGradient(listOf(Flare, Gold.copy(alpha = 0.6f), Color.Transparent), Offset(x, y), size.height), size.height, Offset(x, y))
    }
}

/** A round key with a glowing ember rim. */
@Composable
private fun EmberKey(symbol: String, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF4A1A0C), Color(0xFF1A0806))))
            .border(2.dp, Brush.sweepGradient(listOf(Flare, Ember, Crimson, Gold, Flare)), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = fire((size.value * 0.36f).sp, Color(0xFFFFE2C4)))
    }
}

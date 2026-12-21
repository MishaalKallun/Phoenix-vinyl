package com.personal.tunog.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.tunog.ui.theme.LocalLook
import com.personal.tunog.ui.theme.PlayerStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Immersion mode's "device": the whole screen becomes the player, as if the record, disc or
 * tape were really spinning inside the player in your hand. Radio stations get a vintage
 * tabletop radio. The device's own buttons work.
 */
@Composable
fun ImmersionDevice(p: PlayerUi, info: NowInfo, art: Any?, landscape: Boolean, modifier: Modifier = Modifier) {
    val c = p.controller
    val prev = { c.seekToPrevious() }
    val next = { c.seekToNext() }
    val toggle = { p.toggle() }
    Box(modifier) {
        when {
            p.isRadio -> RadioFace(info.title, info.artist, p.isPlaying, landscape, toggle, next)
            LocalLook.current.style == PlayerStyle.Vinyl -> TurntableFace(art, p.isPlaying, info.progress, landscape, toggle)
            LocalLook.current.style == PlayerStyle.CD -> DiscPlayerFace(art, info, p.isPlaying, landscape, prev, toggle, next)
            LocalLook.current.style == PlayerStyle.Retro -> RetroFace(p, info, art, landscape)
            LocalLook.current.style == PlayerStyle.Modern -> ModernFace(art, info, p.isPlaying, landscape, prev, toggle, next)
            else -> TapePlayerFace(art, info, p.isPlaying, landscape, prev, toggle, next)
        }
    }
}

// ------------------------------------------------------------------ shared bits

private fun mono(size: TextUnit, color: Color, weight: FontWeight = FontWeight.Bold) =
    TextStyle(fontFamily = FontFamily.Monospace, fontWeight = weight, fontSize = size, color = color, letterSpacing = 1.5.sp)

/** Silk-screened lettering on the device body. */
@Composable
private fun Silk(text: String, color: Color, size: TextUnit = 10.sp, modifier: Modifier = Modifier) {
    Text(text, style = TextStyle(fontSize = size, color = color, letterSpacing = 2.5.sp, fontWeight = FontWeight.Medium), modifier = modifier)
}

/** A physical key: dips in while pressed (or while latched down, like a tape deck's PLAY). */
@Composable
private fun DeviceKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    latched: Boolean = false,
    face: Color = Color(0xFF2A2B30),
    ink: Color = Color(0xFFD9DEE6),
    shape: RoundedCornerShape = RoundedCornerShape(50),
    caption: String? = null,
    captionColor: Color = ink,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val down = pressed || latched
    val depth by animateFloatAsState(if (down) 1f else 0f, spring(stiffness = 900f), label = "key")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationY = depth * 3.dp.toPx(); scaleX = 1f - depth * 0.02f }
                .shadow((6f - depth * 5f).dp, shape)
                .background(
                    Brush.verticalGradient(listOf(face.lighten(0.18f - depth * 0.12f), face, face.darken(0.25f))),
                    shape,
                )
                .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
                .clickable(interactionSource = source, indication = null, onClick = onClick)
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = TextStyle(fontSize = 18.sp, color = ink, fontWeight = FontWeight.Bold))
        }
        if (caption != null) {
            Spacer(Modifier.height(4.dp))
            Silk(caption, captionColor, 9.sp)
        }
    }
}

private fun Color.lighten(f: Float) = Color(red + (1 - red) * f.coerceIn(0f, 1f), green + (1 - green) * f.coerceIn(0f, 1f), blue + (1 - blue) * f.coerceIn(0f, 1f), alpha)
private fun Color.darken(f: Float) = Color(red * (1 - f), green * (1 - f), blue * (1 - f), alpha)

/** A small indicator lamp. */
@Composable
private fun Lamp(on: Boolean, color: Color, size: Dp = 8.dp) {
    val glow by animateFloatAsState(if (on) 1f else 0f, tween(400), label = "lamp")
    Canvas(Modifier.size(size * 2.2f)) {
        val r = size.toPx() / 2
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f * glow), Color.Transparent), center, r * 2.2f), r * 2.2f)
        drawCircle(lerpColor(Color(0xFF2B2B2B), color, glow), r)
        drawCircle(Color.White.copy(alpha = 0.35f), r * 0.35f, center + Offset(-r * 0.3f, -r * 0.3f))
    }
}

private fun lerpColor(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, a.alpha + (b.alpha - a.alpha) * t,
)

// ------------------------------------------------------------------ turntable

private val WalnutDark = Color(0xFF24160D)
private val Walnut = Color(0xFF4A2E1B)
private val WalnutLight = Color(0xFF6B4429)

/** A turntable seen from above: wood plinth, platter, the record, and a tonearm that follows the song. */
@Composable
private fun TurntableFace(art: Any?, playing: Boolean, progress: Float, landscape: Boolean, onToggle: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        val r = if (landscape) h * 0.40f else minOf(w * 0.39f, h * 0.29f)
        val cx = if (landscape) r + 40.dp else w * 0.45f
        val cy = if (landscape) h / 2 else h * 0.40f
        val spin by rememberSpin(playing, 1800)

        // Tonearm: parked beside the record when stopped; while playing the needle sits in the
        // groove, from the outer edge at the start of the song to the label at the end.
        val target = if (playing) armAngleFor(0.94f - 0.5f * progress) else 90f
        val angle by animateFloatAsState(target, spring(dampingRatio = 0.9f, stiffness = 25f), label = "arm")

        StaticBackdrop(drawPlinth)
        // platter with its strobe dots
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(cx.toPx(), cy.toPx())
            val pr = r.toPx() * 1.04f
            drawCircle(Color.Black.copy(alpha = 0.45f), pr * 1.02f, c + Offset(0f, pr * 0.03f))
            drawCircle(Brush.sweepGradient(listOf(Color(0xFF9EA4AB), Color(0xFFE3E6EA), Color(0xFF7D838B), Color(0xFFD3D7DC), Color(0xFF9EA4AB)), c), pr, c)
            rotate(spin, c) {
                for (i in 0 until 90) {
                    val a = i * 4f * PI.toFloat() / 180f
                    drawCircle(Color(0xFF3A3E44), pr * 0.012f, c + Offset(cos(a), sin(a)) * (pr * 0.985f))
                }
            }
        }
        Crossfade(targetState = art, animationSpec = tween(700), label = "record",
            modifier = Modifier.offset(cx - r, cy - r).size(r * 2)) { a ->
            VinylRecord(a, playing, Modifier.fillMaxSize())
        }
        Canvas(Modifier.fillMaxSize()) { drawTonearm(Offset(cx.toPx(), cy.toPx()), r.toPx(), angle) }

        // controls: start/stop, speed lamps, power lamp
        val controls: @Composable (Modifier) -> Unit = { m ->
            Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Lamp(true, Color(0xFFFF5A3C), 5.dp)
                    Silk("POWER", Color(0xFFE9D9C4).copy(alpha = 0.7f), 9.sp)
                }
                Spacer(Modifier.height(14.dp))
                DeviceKey(
                    if (playing) "■" else "▶", onToggle, Modifier.width(110.dp), latched = playing,
                    face = Color(0xFF2C2622), ink = Color(0xFFF0E2CC), shape = RoundedCornerShape(10.dp),
                    caption = "START · STOP", captionColor = Color(0xFFE9D9C4).copy(alpha = 0.75f),
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Lamp(playing, Color(0xFFFFB347), 5.dp); Silk("33", Color(0xFFE9D9C4), 10.sp)
                    Spacer(Modifier.width(8.dp))
                    Lamp(false, Color(0xFFFFB347), 5.dp); Silk("45", Color(0xFFE9D9C4).copy(alpha = 0.55f), 10.sp)
                }
            }
        }
        if (landscape) {
            val left = cx + r * 1.5f
            controls(Modifier.offset(x = left).width(w - left).padding(top = h * 0.32f))
        } else {
            controls(Modifier.fillMaxWidth().offset(y = cy + r * 1.22f))
        }
    }
}

private fun DrawScope.drawWoodPlinth() {
    drawRect(Brush.linearGradient(listOf(WalnutLight, Walnut, WalnutDark, Walnut), Offset.Zero, Offset(size.width, size.height)))
    // grain
    var y = 0f
    var i = 0
    while (y < size.height) {
        val wobble = sin(i * 1.7f) * 6f
        drawLine(
            Color.Black.copy(alpha = 0.06f + 0.05f * abs(sin(i * 0.9f))),
            Offset(0f, y + wobble), Offset(size.width, y - wobble), strokeWidth = 1.2f + abs(sin(i * 2.3f)) * 1.5f,
        )
        y += 7f + abs(sin(i * 1.3f)) * 9f
        i++
    }
    // soft light from above, darker edges
    drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.35f)), Offset(size.width * 0.4f, size.height * 0.3f), size.maxDimension * 0.8f))
}

// Tonearm geometry, in units of the record radius: pivot up and to the right of the centre.
private const val PivotX = 1.13f
private const val PivotY = -0.86f
private const val ArmLength = 1.32f

/** Arm angle (degrees, 90 = pointing straight down) that puts the needle [d] radii from the centre. */
private fun armAngleFor(d: Float): Float {
    var lo = 90f
    var hi = 150f
    repeat(30) {
        val mid = (lo + hi) / 2
        val a = mid * PI.toFloat() / 180f
        val dist = hypot(PivotX + ArmLength * cos(a), PivotY + ArmLength * sin(a))
        if (dist > d) lo = mid else hi = mid
    }
    return (lo + hi) / 2
}

private fun DrawScope.drawTonearm(center: Offset, r: Float, angleDeg: Float) {
    val pivot = center + Offset(PivotX * r, PivotY * r)
    val a = angleDeg * PI.toFloat() / 180f
    val dir = Offset(cos(a), sin(a))
    val tip = pivot + dir * (ArmLength * r)
    val metal = Brush.linearGradient(listOf(Color(0xFFF2F4F7), Color(0xFF9DA3AB), Color(0xFFE6E9ED)), pivot, tip)
    // arm rest post
    drawCircle(Color(0xFF1C1C1E), r * 0.05f, pivot + Offset(0f, ArmLength * r * 0.98f))
    // base
    drawCircle(Color.Black.copy(alpha = 0.4f), r * 0.2f, pivot + Offset(r * 0.02f, r * 0.03f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFF5A5F66), Color(0xFF26282C)), pivot, r * 0.19f), r * 0.19f, pivot)
    drawCircle(Color(0xFF9DA3AB), r * 0.19f, pivot, style = Stroke(r * 0.012f))
    // counterweight behind the pivot
    val back = pivot - dir * (r * 0.26f)
    drawLine(Color(0xFF2E3136), pivot, back, strokeWidth = r * 0.05f, cap = StrokeCap.Round)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF8A9098), Color(0xFF3A3E44)), back, r * 0.1f), r * 0.1f, back)
    // shadow, arm, headshell
    drawLine(Color.Black.copy(alpha = 0.35f), pivot + Offset(r * 0.03f, r * 0.05f), tip + Offset(r * 0.03f, r * 0.05f), strokeWidth = r * 0.04f, cap = StrokeCap.Round)
    drawLine(metal, pivot, tip, strokeWidth = r * 0.032f, cap = StrokeCap.Round)
    rotate(angleDeg - 90f, tip) {
        drawRoundRect(Color(0xFF1E1F22), Offset(tip.x - r * 0.06f, tip.y - r * 0.02f), Size(r * 0.12f, r * 0.17f), CornerRadius(r * 0.02f))
        drawRect(Color(0xFFD9A441), Offset(tip.x - r * 0.025f, tip.y + r * 0.11f), Size(r * 0.05f, r * 0.03f))
    }
    drawCircle(Color(0xFFDDE1E6), r * 0.05f, pivot)
}

// ------------------------------------------------------------------ portable CD player

private val Graphite = Color(0xFF2B2E33)
private val GraphiteLight = Color(0xFF474B52)

/** A portable CD player: the disc spins under the lid's window, with an LCD and rubber keys. */
@Composable
private fun DiscPlayerFace(
    art: Any?, info: NowInfo, playing: Boolean, landscape: Boolean,
    onPrev: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        val lid = if (landscape) h * 0.42f else minOf(w * 0.43f, h * 0.3f)
        val cx = if (landscape) lid + 40.dp else w / 2
        val cy = if (landscape) h / 2 else h * 0.37f
        val window = lid * 0.62f

        DiscPlayerBody(cx, cy, lid)
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(cx.toPx(), cy.toPx())
            val lr = lid.toPx()
            drawCircle(Color.Black.copy(alpha = 0.5f), lr * 1.02f, c + Offset(0f, lr * 0.04f))
            drawCircle(Brush.linearGradient(listOf(Color(0xFF5B6068), Color(0xFF2E3136)), c - Offset(lr, lr), c + Offset(lr, lr)), lr, c)
            drawCircle(Brush.sweepGradient(listOf(Color(0xFFB8BEC6), Color(0xFF50555C), Color(0xFFD8DCE1), Color(0xFF50555C), Color(0xFFB8BEC6)), c), lr, c, style = Stroke(lr * 0.035f))
            // hinge
            drawRoundRect(Color(0xFF1A1C1F), Offset(c.x - lr * 0.35f, c.y - lr * 1.04f), Size(lr * 0.7f, lr * 0.07f), CornerRadius(lr * 0.03f))
        }
        // the disc, seen through the window
        Box(
            Modifier
                .offset(cx - window, cy - window)
                .size(window * 2)
                .clip(CircleShape)
                .background(Color(0xFF111215)),
            contentAlignment = Alignment.Center,
        ) {
            // the disc is bigger than the window: only its middle shows, as under a real lid
            Box(Modifier.requiredSize(lid * 1.7f)) {
                Crossfade(targetState = art, animationSpec = tween(700), label = "disc") { a -> CdDisc(a, playing, Modifier.fillMaxSize()) }
            }
            // tinted glass with a highlight
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Color(0xFF0A1418).copy(alpha = 0.28f))
                drawCircle(
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.22f), 0.35f to Color.Transparent, 1f to Color.Transparent,
                        start = Offset.Zero, end = Offset(size.width, size.height),
                    )
                )
                drawCircle(Color.Black.copy(alpha = 0.6f), style = Stroke(size.minDimension * 0.03f))
            }
        }
        Silk("▲ OPEN", Color(0xFFC9CED6).copy(alpha = 0.6f), 9.sp, Modifier.offset(cx + lid * 0.72f, cy - lid * 1.02f))

        val panel: @Composable (Modifier) -> Unit = { m ->
            Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                Silk("COMPACT DISC PLAYER", Color(0xFFC9CED6).copy(alpha = 0.75f), 10.sp)
                Spacer(Modifier.height(10.dp))
                CdLcd(info, playing)
                Spacer(Modifier.height(16.dp))
                Row(Modifier.widthIn(max = 300.dp).fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DeviceKey("⏮", onPrev, Modifier.weight(1f), face = Color(0xFF3A3E45))
                    DeviceKey(if (playing) "❚❚" else "▶", onToggle, Modifier.weight(1.3f), face = Color(0xFF1F6F8B), ink = Color.White)
                    DeviceKey("⏭", onNext, Modifier.weight(1f), face = Color(0xFF3A3E45))
                }
                Spacer(Modifier.height(10.dp))
                Silk("ANTI-SHOCK · DIGITAL AUDIO", Color(0xFFC9CED6).copy(alpha = 0.45f), 8.sp)
            }
        }
        if (landscape) {
            val left = cx + lid + 24.dp
            panel(Modifier.offset(x = left).width(w - left).padding(top = h * 0.2f))
        } else {
            panel(Modifier.fillMaxWidth().offset(y = cy + lid + 28.dp))
        }
    }
}

/**
 * The player's spun-metal body. Its own composable (so the LCD's twice-a-second update
 * doesn't redraw it) and cached in a layer: it's hundreds of circles, and redrawing them
 * mid-spin made the disc stutter.
 */
@Composable
private fun DiscPlayerBody(cx: Dp, cy: Dp, lid: Dp) {
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
        val c = Offset(cx.toPx(), cy.toPx())
        drawRect(Brush.verticalGradient(listOf(GraphiteLight, Graphite, Color(0xFF1C1E22))))
        var rr = lid.toPx() * 0.9f
        var i = 0
        while (rr < size.maxDimension) {
            drawCircle(Color.White.copy(alpha = if (i % 3 == 0) 0.035f else 0.018f), rr, c, style = Stroke(1f))
            rr += 5f; i++
        }
    }
}

/** Static backgrounds, drawn once into a layer (see [DiscPlayerBody]). */
@Composable
private fun StaticBackdrop(draw: DrawScope.() -> Unit) {
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }, onDraw = draw)
}

private val drawTapeBody: DrawScope.() -> Unit = {
    drawRect(Brush.linearGradient(listOf(Color(0xFF6E7F90), TapeBody, TapeBodyDark), Offset.Zero, Offset(size.width, size.height)))
    // ribbed grip along the edges
    val rib = 4.dp.toPx()
    var y = 0f
    while (y < size.height) {
        drawLine(Color.Black.copy(alpha = 0.18f), Offset(0f, y), Offset(rib * 3, y), 1.5f)
        drawLine(Color.Black.copy(alpha = 0.18f), Offset(size.width - rib * 3, y), Offset(size.width, y), 1.5f)
        y += rib
    }
}

private val drawPlinth: DrawScope.() -> Unit = { drawWoodPlinth() }

private val drawCabinet: DrawScope.() -> Unit = {
    drawRect(Brush.linearGradient(listOf(MahoganyLight, Mahogany, Color(0xFF2E140A)), Offset.Zero, Offset(size.width, size.height)))
    var y = 0f
    var i = 0
    while (y < size.height) {
        drawLine(Color.Black.copy(alpha = 0.07f + 0.04f * abs(sin(i * 1.1f))), Offset(0f, y), Offset(size.width, y + sin(i * 0.7f) * 8f), 1.4f)
        y += 6f + abs(sin(i * 1.9f)) * 8f; i++
    }
    // brass trim inset
    val inset = 12.dp.toPx()
    drawRoundRect(Brass.copy(alpha = 0.55f), Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), CornerRadius(inset * 2), style = Stroke(2.dp.toPx()))
}

// ------------------------------------------------------------------ portable tape player

private val TapeBody = Color(0xFF51606F)
private val TapeBodyDark = Color(0xFF2F3943)

/** A portable tape player: the cassette turns behind a smoky door, with piano keys below. */
@Composable
private fun TapePlayerFace(
    art: Any?, info: NowInfo, playing: Boolean, landscape: Boolean,
    onPrev: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        StaticBackdrop(drawTapeBody)

        val door: @Composable (Modifier) -> Unit = { m ->
            Box(
                m
                    .shadow(10.dp, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF1C2024), Color(0xFF0F1215))))
                    .border(2.dp, Color(0xFF8C99A6), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                // fit the tape to whichever side of the door is the tight one
                Cassette(art, info.title, info.artist, info.progress, playing, if (landscape) Modifier.fillMaxHeight() else Modifier.fillMaxWidth())
                // smoky plastic door
                Canvas(Modifier.matchParentSize()) {
                    drawRect(Color(0xFF1A2530).copy(alpha = 0.22f))
                    drawRect(
                        Brush.linearGradient(
                            0f to Color.Transparent, 0.3f to Color.White.copy(alpha = 0.14f), 0.42f to Color.Transparent,
                            start = Offset.Zero, end = Offset(size.width, size.height),
                        )
                    )
                }
                Silk("AUTO REVERSE", Color.White.copy(alpha = 0.4f), 8.sp, Modifier.align(Alignment.TopEnd))
            }
        }
        val keys: @Composable (Modifier, Boolean) -> Unit = { m, vertical ->
            val keyFace = Color(0xFFD8DDE2)
            val ink = Color(0xFF2B3138)
            val shape = RoundedCornerShape(6.dp)
            val list = listOf(
                Triple("■", "STOP", { if (playing) onToggle() }),
                Triple("◀◀", "REW", onPrev),
                Triple("▶", "PLAY", { if (!playing) onToggle() }),
                Triple("▶▶", "FF", onNext),
            )
            if (vertical) {
                Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    list.forEach { (sym, cap, act) ->
                        DeviceKey(sym, act, Modifier.fillMaxWidth(), latched = cap == "PLAY" && playing, face = keyFace, ink = ink, shape = shape, caption = cap, captionColor = Color.White.copy(alpha = 0.7f))
                    }
                }
            } else {
                Row(m, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    list.forEach { (sym, cap, act) ->
                        DeviceKey(sym, act, Modifier.weight(1f), latched = cap == "PLAY" && playing, face = keyFace, ink = ink, shape = shape, caption = cap, captionColor = Color.White.copy(alpha = 0.7f))
                    }
                }
            }
        }
        val counter: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF161616)).padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    "%03d".format((info.positionMs / 1000).toInt().coerceIn(0, 999)).forEach { d ->
                        Text(d.toString(), style = mono(16.sp, Color(0xFFF4EAD5)), modifier = Modifier.background(Color(0xFF2C2C2C), RoundedCornerShape(2.dp)).padding(horizontal = 3.dp))
                    }
                }
                Lamp(playing, Color(0xFFFF6B3D), 5.dp)
                Silk("RUN", Color.White.copy(alpha = 0.75f), 9.sp)
            }
        }

        if (landscape) {
            Row(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    door(Modifier.height(h * 0.66f).aspectRatio(1.58f + 0.2f))
                    Spacer(Modifier.height(10.dp))
                    counter()
                }
                Spacer(Modifier.width(24.dp))
                keys(Modifier.width(120.dp), true)
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.weight(0.8f))
                Silk("STEREO CASSETTE PLAYER", Color.White.copy(alpha = 0.7f), 10.sp)
                Spacer(Modifier.height(16.dp))
                door(Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                counter()
                Spacer(Modifier.weight(1f))
                keys(Modifier.fillMaxWidth(), false)
                Spacer(Modifier.height(h * 0.06f))
            }
        }
    }
}

// ------------------------------------------------------------------ vintage radio

/** Where the station sits on the dial: FM 88–108 MHz or AM 530–1610 kHz. */
private data class Tuning(val fm: Boolean, val freq: Float, val known: Boolean = true) {
    val label: String get() = when {
        !known -> "Internet radio"
        fm -> "FM %.1f MHz".format(freq)
        else -> "AM %.0f kHz".format(freq)
    }
    val fraction: Float get() = if (fm) (freq - 87.5f) / (108.5f - 87.5f) else (freq - 520f) / (1620f - 520f)
}

private val fmPattern = Regex("""(?<![\d.])(8[89]|9\d|10[0-8])\.(\d)(?!\d)""")
private val amPattern = Regex("""(?<![\d.])(5[3-9]\d|[6-9]\d\d|1[0-6]\d\d)(?![\d.])""")

/** Reads the frequency out of the station's name ("96.3 Easy Rock", "DZRH 666"); otherwise a stable spot on FM. */
private fun tuningFor(name: String): Tuning {
    fmPattern.find(name)?.let { return Tuning(true, "${it.groupValues[1]}.${it.groupValues[2]}".toFloat()) }
    amPattern.find(name)?.let { return Tuning(false, it.value.toFloat()) }
    // No frequency in the name (an online-only station, or one we can't tell): park the
    // needle at a steady spot for it, but don't claim a real frequency on the plate.
    val slot = (name.hashCode() and 0x7fffffff) % 100
    return Tuning(true, 88.1f + slot * 0.2f, known = false)
}

private val Mahogany = Color(0xFF4B2414)
private val MahoganyLight = Color(0xFF7A3B1F)
private val Brass = Color(0xFFC8A15A)
private val DialCream = Color(0xFFF2E2B6)

/** A wooden tabletop radio: cloth speaker grille, backlit dial with a sweeping needle, knobs. */
@Composable
private fun RadioFace(
    station: String, subtitle: String, playing: Boolean, landscape: Boolean,
    onPower: () -> Unit, onTune: () -> Unit,
) {
    val tuning = remember(station) { tuningFor(station) }
    val needle by animateFloatAsState(tuning.fraction, spring(dampingRatio = 0.45f, stiffness = 30f), label = "needle")
    val glow by animateFloatAsState(if (playing) 1f else 0f, tween(900), label = "dialGlow")

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        StaticBackdrop(drawCabinet)

        val grille: @Composable (Modifier) -> Unit = { m -> Canvas(m.clip(RoundedCornerShape(24.dp))) { drawGrille(glow) } }
        val dial: @Composable (Modifier) -> Unit = { m ->
            Canvas(m.shadow(8.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))) { drawDial(needle, tuning.fm, glow) }
        }
        val plate: @Composable (Modifier) -> Unit = { m ->
            Column(
                m
                    .clip(RoundedCornerShape(6.dp))
                    .background(Brush.verticalGradient(listOf(Brass.lighten(0.25f), Brass, Brass.darken(0.25f))))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    station, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF3A2410),
                        shadow = Shadow(Color.White.copy(alpha = 0.35f), Offset(0f, 1f), 0f)),
                )
                Text(
                    tuning.label + "  ·  " + subtitle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 10.sp, color = Color(0xFF4A3018)),
                )
            }
        }
        val knobs: @Composable (Modifier) -> Unit = { m ->
            Row(m, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Knob("POWER", rotation = if (playing) 40f else -40f, onClick = onPower)
                MagicEye(glow)
                Knob("TUNING", rotation = needle * 540f, onClick = onTune)
            }
        }

        if (landscape) {
            Row(Modifier.fillMaxSize().padding(28.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                grille(Modifier.weight(0.9f).fillMaxSize())
                Column(Modifier.weight(1.1f).fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
                    plate(Modifier.widthIn(max = 360.dp))
                    dial(Modifier.fillMaxWidth().height(h * 0.3f))
                    knobs(Modifier.fillMaxWidth())
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                grille(Modifier.fillMaxWidth().weight(1f))
                Spacer(Modifier.height(18.dp))
                plate(Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                dial(Modifier.fillMaxWidth().height(minOf(h * 0.17f, 130.dp)))
                Spacer(Modifier.height(16.dp))
                knobs(Modifier.fillMaxWidth())
            }
        }
    }
}

/** Woven speaker cloth behind wooden slats; warms slightly when the set is on. */
private fun DrawScope.drawGrille(glow: Float) {
    drawRect(lerpColor(Color(0xFF5E4C39), Color(0xFF6E5940), glow))
    val step = 3.dp.toPx()
    var x = 0f
    while (x < size.width) { drawLine(Color.Black.copy(alpha = 0.16f), Offset(x, 0f), Offset(x, size.height), 1f); x += step }
    var y = 0f
    while (y < size.height) { drawLine(Color(0xFFE8D7B5).copy(alpha = 0.07f), Offset(0f, y), Offset(size.width, y), 1f); y += step }
    // slats
    val slats = 5
    val slatW = size.width * 0.045f
    for (i in 1..slats) {
        val sx = size.width * i / (slats + 1f) - slatW / 2
        drawRect(Color.Black.copy(alpha = 0.3f), Offset(sx + slatW * 0.25f, 0f), Size(slatW, size.height))
        drawRect(Brush.horizontalGradient(listOf(MahoganyLight, Mahogany, MahoganyLight.darken(0.2f)), sx, sx + slatW), Offset(sx, 0f), Size(slatW, size.height))
    }
    drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)), center, size.maxDimension * 0.7f))
}

/** The tuning dial: FM and AM scales, a red needle, and a warm backlight when on. */
private fun DrawScope.drawDial(needle: Float, fm: Boolean, glow: Float) {
    drawRect(lerpColor(Color(0xFFB9AA86), DialCream, 0.35f + 0.65f * glow))
    drawRect(Brush.radialGradient(listOf(Color(0xFFFFD27A).copy(alpha = 0.55f * glow), Color.Transparent), center, size.width * 0.6f))
    // band names sit in a column on the left; the scales run to the right of them
    val left = size.width * 0.15f
    val right = size.width * 0.95f
    val ink = Color(0xFF3B2A1A)
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.SERIF; color = android.graphics.Color.argb(230, 59, 42, 26)
        textSize = size.height * 0.13f
    }
    val text = drawContext.canvas.nativeCanvas
    val fmY = size.height * 0.34f
    val amY = size.height * 0.70f
    // FM scale 88–108 MHz: a tick per MHz, numbers every 4
    for (f in 88..108) {
        val x = left + (right - left) * ((f - 87.5f) / 21f)
        val major = f % 4 == 0
        val mid = f % 2 == 0
        drawLine(ink, Offset(x, fmY - size.height * (if (major) 0.13f else if (mid) 0.09f else 0.05f)), Offset(x, fmY), if (major) 2f else 1f)
        if (major) text.drawText("$f", x, fmY + size.height * 0.15f, paint)
    }
    // AM scale 530–1610 kHz, numbered in tens of kHz as old dials were
    for (k in listOf(600, 800, 1000, 1200, 1400, 1600)) {
        val x = left + (right - left) * ((k - 520f) / 1100f)
        drawLine(ink, Offset(x, amY - size.height * 0.1f), Offset(x, amY), 1.5f)
        text.drawText("${k / 10}", x, amY + size.height * 0.15f, paint)
    }
    for (k in listOf(550, 700, 900, 1100, 1300, 1500)) {
        val x = left + (right - left) * ((k - 520f) / 1100f)
        drawLine(ink, Offset(x, amY - size.height * 0.05f), Offset(x, amY), 1f)
    }
    paint.textAlign = android.graphics.Paint.Align.LEFT
    paint.textSize = size.height * 0.12f
    paint.isFakeBoldText = true
    text.drawText("FM", size.width * 0.035f, fmY - size.height * 0.02f, paint)
    text.drawText("AM", size.width * 0.035f, amY - size.height * 0.02f, paint)
    paint.isFakeBoldText = false
    paint.textSize = size.height * 0.08f
    text.drawText("MHz", size.width * 0.035f, fmY + size.height * 0.1f, paint)
    text.drawText("×10 kHz", size.width * 0.035f, amY + size.height * 0.1f, paint)
    // needle: on the FM band for FM stations, the AM band otherwise (one needle spans both)
    val nx = left + (right - left) * needle.coerceIn(0f, 1f)
    drawLine(Color.Black.copy(alpha = 0.25f), Offset(nx + 3f, size.height * 0.06f), Offset(nx + 3f, size.height * 0.96f), 4f)
    drawLine(Color(0xFFC62828), Offset(nx, size.height * 0.05f), Offset(nx, size.height * 0.95f), 3.5f)
    val band = if (fm) fmY else amY
    drawCircle(Color(0xFFC62828), size.height * 0.035f, Offset(nx, band - size.height * 0.05f))
    // glass
    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.25f), Color.Transparent), 0f, size.height * 0.4f))
}

/** Bakelite knob with a pointer line; tapping it works the set. */
@Composable
private fun Knob(caption: String, rotation: Float, onClick: () -> Unit) {
    val turn by animateFloatAsState(rotation, spring(dampingRatio = 0.6f, stiffness = 60f), label = "knob")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
        ) {
            val r = size.minDimension / 2
            drawCircle(Color.Black.copy(alpha = 0.45f), r * 0.98f, center + Offset(r * 0.04f, r * 0.06f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFF5A3A26), Color(0xFF1E120A)), center - Offset(r * 0.3f, r * 0.3f), r * 1.3f), r * 0.92f)
            rotate(turn) {
                for (i in 0 until 24) {
                    val a = i * 15f * PI.toFloat() / 180f
                    drawLine(Color.Black.copy(alpha = 0.35f), center + Offset(cos(a), sin(a)) * (r * 0.78f), center + Offset(cos(a), sin(a)) * (r * 0.92f), 2f)
                }
                drawLine(Brass, center, center + Offset(0f, -r * 0.7f), r * 0.08f, cap = StrokeCap.Round)
            }
            drawCircle(Brush.radialGradient(listOf(Color(0xFF7A5238), Color(0xFF2A1A10)), center - Offset(r * 0.15f, r * 0.15f), r * 0.5f), r * 0.42f)
        }
        Spacer(Modifier.height(6.dp))
        Text(caption, style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 10.sp, letterSpacing = 2.sp, color = Brass))
    }
}

/** The green "magic eye" tuning indicator of old valve radios: it lights when the set plays. */
@Composable
private fun MagicEye(glow: Float) {
    Canvas(Modifier.size(34.dp)) {
        val r = size.minDimension / 2
        drawCircle(Color(0xFF15110C), r)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF9CFF8A).copy(alpha = glow), Color(0xFF1E6B2A).copy(alpha = 0.3f + 0.6f * glow)), center, r * 0.85f), r * 0.85f)
        // the dark "shadow" wedge narrows when tuned in
        val wedge = 70f - 50f * glow
        drawArc(Color(0xFF0E1A10), -90f - wedge / 2, wedge, true, Offset(center.x - r * 0.85f, center.y - r * 0.85f), Size(r * 1.7f, r * 1.7f))
        drawCircle(Color(0xFF15110C), r * 0.22f)
        drawCircle(Brass, r, style = Stroke(r * 0.1f))
    }
}

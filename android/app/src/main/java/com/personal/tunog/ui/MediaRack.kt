package com.personal.tunog.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import com.personal.tunog.library.Album
import com.personal.tunog.ui.theme.LocalLook
import com.personal.tunog.ui.theme.PlayerStyle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.CompositingStrategy
import kotlinx.coroutines.launch
import androidx.compose.runtime.snapshotFlow
import kotlin.math.abs
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.spring
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Path
import kotlinx.coroutines.Job
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Albums shelved the way the current player style keeps them: records in a crate,
 * CDs in a disc rack, tapes in a cassette rack.
 */
@Composable
fun AlbumRack(
    albums: List<Album>,
    onOpen: (Album) -> Unit,
    onPlay: (Album) -> Unit,
    modifier: Modifier = Modifier,
    rewind: Boolean = true,
) {
    when (LocalLook.current.style) {
        PlayerStyle.Vinyl -> Carousel(albums, records = true, onOpen, onPlay, modifier, rewind)
        PlayerStyle.CD -> CdTower(albums, onOpen, onPlay, modifier, rewind)
        PlayerStyle.Cassette -> Carousel(albums, records = false, onOpen, onPlay, modifier, rewind)
        PlayerStyle.Retro -> SpineRack(albums, Medium.CD, onOpen, onPlay, modifier, rewind) // a desktop player plays CDs
        PlayerStyle.Modern -> CoverShelf(albums, onOpen, onPlay, modifier, rewind)
    }
}

/**
 * The album last in front of the Albums tab's rack. Opening an album takes the rack off the
 * screen, so without this, coming back would start again from the first album.
 */
internal object RackMemory {
    var key: String? = null
    var gridIndex = 0
    var gridOffset = 0
}

/** Where the rack starts: the remembered album in the Albums tab, the first one elsewhere. */
private fun startIndex(keys: List<String>, rewind: Boolean): Int =
    if (rewind) 0 else keys.indexOf(RackMemory.key).coerceAtLeast(0)

/** Keeps [RackMemory] on whichever album is in front (Albums tab only). */
@Composable
private fun RememberFront(keys: List<String>, focused: androidx.compose.runtime.State<Int>, rewind: Boolean) {
    if (!rewind) LaunchedEffect(keys) {
        snapshotFlow { focused.value }.collect { i -> keys.getOrNull(i)?.let { RackMemory.key = it } }
    }
}

private enum class Medium(val spine: Dp, val gap: Dp, val noun: String) {
    CD(30.dp, 3.dp, "case"),
    Tape(40.dp, 4.dp, "tape"),
    /** Phoenix: a column of glowing embers, each one an album. */
    Ember(34.dp, 6.dp, "ember"),
    /** Vinyl: record sleeves facing out around a carousel (only the pulled-out sleeve uses this). */
    Sleeve(30.dp, 3.dp, "record"),
}

private val Coal = Color(0xFF1A0B07)
private val Molten = Color(0xFFFF7A1A)
private val Flame = Color(0xFFFFC44D)
private val Blood = Color(0xFF8A1C0E)

private val RackDark = Color(0xFF141317)
private val RackEdge = Color(0xFF2C2A31)
private val Paper = Color(0xFFF3E7CC)

/** Spine colour for albums without art, so the rack still looks stocked. */
private fun spineColor(key: String): Color {
    val hues = listOf(0xFF8E3B46, 0xFF2F5D8C, 0xFF3C7A5A, 0xFF8C6A2F, 0xFF5B3F8C, 0xFF2F7F86, 0xFF8C4A2F, 0xFF46505E)
    return Color(hues[(key.hashCode() and 0x7fffffff) % hues.size])
}

/**
 * A rack of spines scrolling past. The spine in the middle slides forward, and its case
 * is pulled out underneath so you can see the cover.
 */
@Composable
private fun SpineRack(
    albums: List<Album>,
    medium: Medium,
    onOpen: (Album) -> Unit,
    onPlay: (Album) -> Unit,
    modifier: Modifier,
    rewind: Boolean,
) {
    if (albums.isEmpty()) return
    val keys = remember(albums) { albums.map { it.key } }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = startIndex(keys, rewind))
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val pitch = with(density) { (medium.spine + medium.gap).toPx() }

    // Which album is in the middle is only read where it's needed (the pulled-out case and
    // the haptic tick), so scrolling past an album doesn't recompose every spine.
    val focused = remember(state) { derivedStateOf { centeredIndex(state) } }
    val scrolling = remember(state) { derivedStateOf { state.isScrollInProgress } }
    RememberFront(keys, focused, rewind)

    // In the Albums tab the list keeps its place by key while tags arrive; a new search
    // runs the rack back to the first match.
    if (rewind) LaunchedEffect(keys) {
        // a short rewind: every spine it passes has to be built, so only a few
        val start = minOf(3, albums.lastIndex)
        state.scrollToItem(start)
        state.animateScrollToItem(0)
    }
    LaunchedEffect(state) {
        snapshotFlow { focused.value }.distinctUntilChanged().collect {
            if (state.isScrollInProgress) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun tap(i: Int) {
        if (i == focused.value) onOpen(albums[i]) else scope.launch { state.animateScrollToItem(i) }
    }

    BoxWithConstraints(modifier) {
        val wide = maxWidth > maxHeight * 1.15f
        // Cleaner look (portrait): the cover is shown above the rack, so the selected album
        // sits at the top of the rack instead of the middle, with no empty space above it.
        val atTop = LocalLook.current.clean && !wide
        val rack: @Composable (Modifier) -> Unit = { m ->
            BoxWithConstraints(m) {
                val pad = ((maxHeight - medium.spine) / 2).coerceAtLeast(0.dp)
                val top = if (atTop) 10.dp else pad
                val bottom = if (atTop) (maxHeight - medium.spine - 10.dp).coerceAtLeast(0.dp) else pad
                if (medium == Medium.Ember) EmberFrame(Modifier.fillMaxSize(), atTop) else RackFrame(Modifier.fillMaxSize(), atTop)
                LazyColumn(
                    state = state,
                    flingBehavior = rememberSnapFlingBehavior(state, if (atTop) SnapPosition.Start else SnapPosition.Center),
                    contentPadding = PaddingValues(top = top, bottom = bottom),
                    verticalArrangement = Arrangement.spacedBy(medium.gap),
                    modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                ) {
                    itemsIndexed(albums, key = { _, a -> a.key }) { i, a ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(medium.spine)
                                .graphicsLayer {
                                    val d = offsetFromCenter(state, i) / pitch
                                    val f = (1f - abs(d)).coerceIn(0f, 1f)
                                    // The rack curves away above and below: spines get narrower and
                                    // flatter away from the middle. (Flat scaling, not a 3D tilt:
                                    // perspective makes every rounded spine costly to draw.)
                                    val far = abs(d)
                                    scaleX = 1f - (far * 0.012f).coerceAtMost(0.12f) + 0.035f * f
                                    scaleY = 1f - (far * 0.035f).coerceAtMost(0.3f) + 0.12f * f
                                    alpha = (1.25f - abs(d) * 0.07f).coerceIn(0.35f, 1f)
                                    // Fade each drawing directly instead of rendering the faded
                                    // spine into its own offscreen buffer every frame (slow on
                                    // the M500's GPU).
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                }
                                .clickable { tap(i) },
                        ) {
                            // Each spine is drawn once into its own texture and then only moved,
                            // scaled and faded while the rack scrolls; redrawing every gradient,
                            // ridge and label each frame was too much for the M500's GPU.
                            Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                                when (medium) {
                                    Medium.CD, Medium.Sleeve -> CdSpine(a)
                                    Medium.Tape -> TapeSpine(a)
                                    Medium.Ember -> EmberSpine(a)
                                }
                            }
                        }
                    }
                }
            }
        }
        val pulled: @Composable (Modifier, Dp) -> Unit = { m, caseSize ->
            FocusedCase(focused, scrolling, albums, medium, caseSize, onOpen, onPlay, m)
        }

        val sideWidth = maxWidth * 0.42f
        val sideCase = minOf(maxHeight * 0.5f, 180.dp)
        val topCase = minOf(maxHeight * 0.3f, 210.dp)
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                rack(Modifier.weight(1f).fillMaxHeight())
                pulled(Modifier.width(sideWidth).fillMaxHeight().padding(12.dp), sideCase)
            }
        } else if (LocalLook.current.clean) {
            // Cleaner look: the pulled-out album large on top, the rack below it, so the
            // screen isn't half empty at the start of the list.
            Column(Modifier.fillMaxSize()) {
                pulled(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), topCase)
                rack(Modifier.weight(1f).fillMaxWidth())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                rack(Modifier.weight(1f).fillMaxWidth())
                pulled(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), 84.dp)
            }
        }
    }
}

/**
 * CD style: a tower of jewel cases lying flat beside a dark column. Scrolling thumbs
 * through them: the case at the flip line stands up to show its cover, the ones already
 * flipped lean back behind it, and the rest wait flat below, edges out.
 */
@Composable
private fun CdTower(
    albums: List<Album>,
    onOpen: (Album) -> Unit,
    onPlay: (Album) -> Unit,
    modifier: Modifier,
    rewind: Boolean,
) {
    if (albums.isEmpty()) return
    val keys = remember(albums) { albums.map { it.key } }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = startIndex(keys, rewind))
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val edge = 22.dp
    val gap = 3.dp
    val pitch = with(LocalDensity.current) { (edge + gap).toPx() }
    val focused = remember(state) { derivedStateOf { centeredIndex(state) } }
    val scrolling = remember(state) { derivedStateOf { state.isScrollInProgress } }
    RememberFront(keys, focused, rewind)

    if (rewind) LaunchedEffect(keys) {
        state.scrollToItem(minOf(3, albums.lastIndex))
        state.animateScrollToItem(0)
    }
    LaunchedEffect(state) {
        snapshotFlow { focused.value }.distinctUntilChanged().collect {
            if (state.isScrollInProgress) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    fun tap(i: Int) {
        if (i == focused.value) onOpen(albums[i]) else scope.launch { state.animateScrollToItem(i) }
    }

    BoxWithConstraints(modifier) {
        val wide = maxWidth > maxHeight * 1.15f
        val tower: @Composable (Modifier) -> Unit = { m ->
            BoxWithConstraints(m) {
                val caseW = minOf(maxWidth - 56.dp, 330.dp)
                // the standing case must fit above the line, so in a short rack (landscape) it is
                // smaller than the flat ones and stands in the middle of the stack
                val faceW = minOf(caseW, (maxHeight * 0.72f - 24.dp) / 0.88f).coerceAtLeast(60.dp)
                val faceH = faceW * 0.88f // a jewel case is a little wider than tall
                // the flip line, with room above it for the standing case and the fan behind it
                val line = minOf(faceH + 64.dp, maxHeight * 0.72f)
                TowerFrame(Modifier.fillMaxSize(), line)
                LazyColumn(
                    state = state,
                    flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
                    contentPadding = PaddingValues(top = (line - edge).coerceAtLeast(0.dp), bottom = (maxHeight - line).coerceAtLeast(0.dp)),
                    verticalArrangement = Arrangement.spacedBy(gap),
                    modifier = Modifier.fillMaxSize().padding(start = 44.dp, end = 12.dp),
                ) {
                    itemsIndexed(albums, key = { _, a -> a.key }) { i, a ->
                        TowerCase(a, i, state, pitch, caseW, faceW, faceH, edge) { tap(i) }
                    }
                }
            }
        }
        val pulled: @Composable (Modifier, Dp) -> Unit = { m, caseSize ->
            FocusedCase(focused, scrolling, albums, Medium.CD, caseSize, onOpen, onPlay, m)
        }
        val sideWidth = maxWidth * 0.42f
        val sideCase = minOf(maxHeight * 0.5f, 180.dp)
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                tower(Modifier.weight(1f).fillMaxHeight())
                pulled(Modifier.width(sideWidth).fillMaxHeight().padding(12.dp), sideCase)
            }
        } else {
            // the cover is already standing in the tower, so only the small row goes below
            Column(Modifier.fillMaxSize()) {
                tower(Modifier.weight(1f).fillMaxWidth())
                pulled(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), 84.dp)
            }
        }
    }
}

/** One case in the tower: its edge while it lies flat, its cover once it stands up. */
@Composable
private fun TowerCase(
    a: Album,
    i: Int,
    state: LazyListState,
    pitch: Float,
    caseW: Dp,
    faceW: Dp,
    faceH: Dp,
    edge: Dp,
    onTap: () -> Unit,
) {
    // where the case is, in cases from the flip line: 0 standing, 1+ flat below, <0 flipped
    fun at() = offsetFromCenter(state, i) / pitch
    // the cover is only built for the few cases near the line, not every flat one
    val standing by remember(state, i) { derivedStateOf { at().let { it > -3.5f && it < 1f } } }
    Box(Modifier.fillMaxWidth().height(edge)) {
        Box(
            Modifier
                .width(caseW)
                .fillMaxHeight()
                .graphicsLayer {
                    val d = at()
                    // lit near the line, dimmer further down the stack
                    alpha = if (d <= 0f) 0f else if (d < 1f) d else (1.15f - d * 0.04f).coerceIn(0.45f, 1f)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .clickable(onClick = onTap),
        ) {
            Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { CdSpine(a) }
        }
        if (standing) {
            val density = LocalDensity.current
            val rise = with(density) { 18.dp.toPx() }
            Box(
                Modifier
                    .padding(start = (caseW - faceW) / 2)
                    .width(faceW)
                    .wrapContentHeight(Alignment.Bottom, unbounded = true)
                    .height(faceH)
                    .graphicsLayer {
                        val d = at()
                        transformOrigin = TransformOrigin(0.5f, 1f) // hinged at its bottom edge
                        cameraDistance = 14f * density.density
                        // 90° lies flat; coming up to the line it stands to a slight lean,
                        // and the flipped ones lean further back and rise behind it
                        val lean = if (d >= 0f) 12f + 78f * d else (12f - 10f * d).coerceAtMost(48f)
                        rotationX = TILT * lean
                        val back = (-d).coerceAtLeast(0f)
                        translationY = -rise * back
                        val s = 1f - 0.05f * back
                        scaleX = s
                        scaleY = s
                        alpha = when {
                            d > 0.85f -> (1f - d) / 0.15f
                            d < -2f -> ((3.5f + d) / 1.5f).coerceIn(0f, 1f)
                            else -> 1f
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        // the further back it leans, the less light reaches the cover
                        val d = at()
                        val dark = if (d >= 0f) d * 0.5f else (-d * 0.16f).coerceAtMost(0.55f)
                        if (dark > 0f) drawRect(Color.Black.copy(alpha = dark.coerceAtMost(0.6f)))
                    }
                    .clickable(onClick = onTap),
            ) {
                // cached, and without a shadow: a shadow under a tilting case is recomputed
                // every frame, which the M500 could not keep up with
                CaseFront(a, Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }, hinge = true, shadow = false)
            }
        }
    }
}

private val WoodLight = Color(0xFFCB8C4E)
private val WoodMid = Color(0xFFA2622F)
private val WoodDark = Color(0xFF6A391A)
private val Cavity = Color(0xFF1C110A)

/**
 * A round wooden carousel. Swipe sideways to spin it; the album at the front is the selected
 * one and the others turn away round the sides. The slatted door slides open when the rack
 * first appears.
 *  - Cassette style: tapes stand upright, spines out.
 *  - Vinyl style: record sleeves face out around the drum, and the record at the front
 *    slides part way out of its sleeve.
 */
@Composable
private fun Carousel(
    albums: List<Album>,
    records: Boolean,
    onOpen: (Album) -> Unit,
    onPlay: (Album) -> Unit,
    modifier: Modifier,
    rewind: Boolean,
) {
    if (albums.isEmpty()) return
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val keys = remember(albums) { albums.map { it.key } }
    val count = albums.size

    // where the carousel is turned to, in albums (fractional while it spins)
    var position by remember { mutableFloatStateOf(startIndex(keys, rewind).toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    var gliding by remember { mutableStateOf(false) }
    // pitch: px of swipe per album at the front, set once the carousel knows its size
    val run = remember { object { var job: Job? = null; var token = 0; var pitch = 100f } }
    val decay = remember(density) { splineBasedDecay<Float>(density) }
    val focused = remember(count) { derivedStateOf { position.roundToInt().coerceIn(0, count - 1) } }
    val scrolling = remember { derivedStateOf { dragging || gliding } }
    RememberFront(keys, focused, rewind)

    suspend fun glide(target: Float, velocity: Float = 0f) {
        val mine = ++run.token
        gliding = true
        try {
            animate(position, target, velocity, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)) { v, _ -> position = v }
        } finally {
            if (run.token == mine) gliding = false
        }
    }
    fun turnTo(i: Int) {
        run.job?.cancel()
        run.job = scope.launch { glide(i.toFloat()) }
    }
    fun tap(i: Int) {
        if (i == focused.value) onOpen(albums[i]) else turnTo(i)
    }

    LaunchedEffect(keys) {
        if (rewind) {
            position = minOf(3, count - 1).toFloat()
            glide(0f)
        } else position = position.coerceIn(0f, (count - 1).toFloat())
    }
    LaunchedEffect(Unit) {
        snapshotFlow { focused.value }.distinctUntilChanged().collect {
            if (scrolling.value) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val drag = rememberDraggableState { dx ->
        position = (position - dx / run.pitch).coerceIn(-0.4f, count - 1 + 0.4f)
    }
    // the door slides open once, when the rack appears
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, tween(900, delayMillis = 120, easing = FastOutSlowInEasing)) }

    BoxWithConstraints(modifier) {
        val wide = maxWidth > maxHeight * 1.15f
        val carousel: @Composable (Modifier) -> Unit = { m ->
            BoxWithConstraints(
                m.draggable(
                    drag, Orientation.Horizontal,
                    onDragStarted = { run.job?.cancel(); dragging = true },
                    onDragStopped = { v ->
                        dragging = false
                        val vel = -v / run.pitch
                        val target = decay.calculateTargetValue(position, vel).roundToInt().coerceIn(0, count - 1)
                        run.job = scope.launch { glide(target.toFloat(), vel) }
                    },
                ),
            ) {
                if (records) RecordDrum(albums, { position }, focused.value, { run.pitch = it }, ::tap, { open.value })
                else TapeDrum(albums, { position }, focused.value, { run.pitch = it }, ::tap, { open.value })
            }
        }
        val pulled: @Composable (Modifier, Dp) -> Unit = { m, caseSize ->
            FocusedCase(focused, scrolling, albums, if (records) Medium.Sleeve else Medium.Tape, caseSize, onOpen, onPlay, m)
        }
        val sideWidth = maxWidth * 0.42f
        val sideCase = minOf(maxHeight * 0.5f, 180.dp)
        val topCase = minOf(maxHeight * 0.3f, 210.dp)
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                carousel(Modifier.weight(1f).fillMaxHeight())
                pulled(Modifier.width(sideWidth).fillMaxHeight().padding(12.dp), sideCase)
            }
        } else if (LocalLook.current.clean && !records) {
            // tapes only show spines, so the cleaner look shows the cover large on top;
            // records already show their covers, so they keep the small row below
            Column(Modifier.fillMaxSize()) {
                pulled(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), topCase)
                carousel(Modifier.weight(1f).fillMaxWidth())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                carousel(Modifier.weight(1f).fillMaxWidth())
                pulled(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), 84.dp)
            }
        }
    }
}

/** Cassettes standing upright round the drum, spines out. */
@Composable
private fun androidx.compose.foundation.layout.BoxWithConstraintsScope.TapeDrum(
    albums: List<Album>,
    position: () -> Float,
    center: Int,
    setPitch: (Float) -> Unit,
    tap: (Int) -> Unit,
    open: () -> Float,
) {
    val density = LocalDensity.current
    val spineW = 34.dp
    val pitch = with(density) { (spineW + 3.dp).toPx() }
    setPitch(pitch)
    val spineH = (maxHeight - 90.dp).coerceIn(90.dp, 190.dp)
    // the drum's radius, so tapes fill the opening and turn away just before the doors
    val reach = Math.toRadians(80.0).toFloat()
    val radius = with(density) { (maxWidth / 2 - 30.dp).toPx() } / sin(reach)
    val step = pitch / radius // radians between neighbouring tapes
    val span = ceil(reach / step).toInt() + 1
    val lift = with(density) { 6.dp.toPx() }

    CarouselBack(Modifier.fillMaxSize(), spineH)
    for (i in (center - span).coerceAtLeast(0)..(center + span).coerceAtMost(albums.lastIndex)) {
        val a = albums[i]
        key(a.key) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(spineW, spineH)
                    .graphicsLayer {
                        val th = (i - position()) * step
                        if (abs(th) > reach + 0.15f) { alpha = 0f; return@graphicsLayer }
                        alpha = 1f
                        // round the drum: closer together and narrower toward the sides
                        translationX = radius * sin(th)
                        scaleX = cos(th)
                        val f = (1f - abs(i - position())).coerceIn(0f, 1f)
                        translationY = -lift * f
                        scaleY = 1f + 0.03f * f
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .drawWithContent {
                        drawContent()
                        // tapes turning away fall into the cabinet's shadow
                        val th = (i - position()) * step
                        val dark = ((1f - cos(th)) * 1.6f).coerceIn(0f, 0.8f)
                        if (dark > 0.01f) drawRect(Color.Black.copy(alpha = dark))
                    }
                    .clickable { tap(i) },
            ) {
                Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                    // a tape spine stood on end, read top to bottom
                    Box(Modifier.align(Alignment.Center).requiredSize(spineH, spineW).graphicsLayer { rotationZ = 90f }) {
                        TapeSpine(a, titleOnly = spineH < 140.dp)
                    }
                }
            }
        }
    }
    CarouselFront(Modifier.fillMaxSize(), spineH, open)
}

/** Record sleeves facing out round the drum; the front record slides part way out. */
@Composable
private fun androidx.compose.foundation.layout.BoxWithConstraintsScope.RecordDrum(
    albums: List<Album>,
    position: () -> Float,
    center: Int,
    setPitch: (Float) -> Unit,
    tap: (Int) -> Unit,
    open: () -> Float,
) {
    val density = LocalDensity.current
    // as big as fits under the lid and above the rim (the opening is 1.2 sleeves tall)
    val sleeve = minOf((maxHeight - 80.dp) / 1.2f, maxWidth * 0.6f, 260.dp).coerceAtLeast(80.dp)
    val sleevePx = with(density) { sleeve.toPx() }
    val reach = Math.toRadians(98.0).toFloat()
    // When the rack is short and wide (landscape), the drum grows to fill the width and
    // packs the small sleeves closer, instead of a little drum lost in the middle.
    val widthRadius = with(density) { (maxWidth / 2 - 30.dp).toPx() } / sin(reach) * 0.85f
    val radius = maxOf(sleevePx * 0.95f, widthRadius)
    val step = minOf(Math.toRadians(34.0).toFloat(), sleevePx * 0.62f / radius) // radians between neighbouring sleeves
    setPitch(radius * step)
    val span = ceil(reach / step).toInt() + 1
    // the opening is a little taller than a sleeve, so the record has room to rise
    val openingH = sleeve * 1.2f
    val drop = sleeve * 0.1f

    CarouselBack(Modifier.fillMaxSize(), openingH)
    // far sleeves first, so the ones nearer the front are drawn over them
    val order = ((center - span).coerceAtLeast(0)..(center + span).coerceAtMost(albums.lastIndex))
        .sortedByDescending { abs(it - center) }
    for (i in order) {
        val a = albums[i]
        key(a.key) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .offset(y = drop)
                    .size(sleeve)
                    .graphicsLayer {
                        val th = (i - position()) * step
                        if (abs(th) > reach) { alpha = 0f; return@graphicsLayer }
                        alpha = 1f
                        // each sleeve faces straight out from the drum's middle
                        translationX = radius * sin(th)
                        rotationY = SPIN * Math.toDegrees(th.toDouble()).toFloat()
                        cameraDistance = 16f * density.density
                        val s = 0.8f + 0.2f * cos(th) // further round is further away
                        scaleX = s
                        scaleY = s
                    }
                    .clickable { tap(i) },
            ) {
                // the record, rising out of the top of the sleeve when this one is at the front
                // (only the sleeves next to the front have one: the rest never show it)
                if (abs(i - center) <= 1) Box(
                    Modifier
                        .fillMaxSize()
                        .padding(sleeve * 0.04f)
                        .graphicsLayer {
                            val f = (1f - abs(i - position())).coerceIn(0f, 1f)
                            translationY = -sleevePx * 0.3f * f
                            alpha = if (f > 0f) 1f else 0f
                            compositingStrategy = CompositingStrategy.Offscreen
                        },
                ) { RecordDisc(a) }
                Box(
                    Modifier
                        .fillMaxSize()
                        // no shadow: a shadow under a sleeve turning in 3D is redrawn every frame
                        // The shade is drawn over the cached sleeve, not inside it: it changes
                        // every frame, and inside the cache it forced every cover to be
                        // redrawn every frame.
                        .drawWithContent {
                            drawContent()
                            // sleeves turning away fall into the cabinet's shadow
                            val th = (i - position()) * step
                            val dark = ((1f - cos(th)) * 0.9f).coerceIn(0f, 0.85f)
                            if (dark > 0.01f) drawRect(Color.Black.copy(alpha = dark))
                        }
                        .clip(RoundedCornerShape(2.dp))
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
                ) {
                    // decoded at the size it is shown, not the full cover
                    SpineArt(a, small = false, px = sleevePx.toInt())
                    // worn cardboard: a soft sheen and the opening along the top edge
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent, Color.Black.copy(alpha = 0.18f)), Offset.Zero, Offset(size.width, size.height)))
                        drawLine(Color.Black.copy(alpha = 0.5f), Offset(0f, 1f), Offset(size.width, 1f), 2f)
                    }
                }
            }
        }
    }
    CarouselFront(Modifier.fillMaxSize(), openingH, open)
}

/** Which way rotationY turns a sleeve's face toward the side of the drum it is on. */
private const val SPIN = 1f

/** A black record with grooves and a label in the album's colour. */
@Composable
private fun RecordDisc(a: Album) {
    val label = spineColor(a.key)
    Canvas(Modifier.fillMaxSize()) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2
        drawCircle(Color(0xFF0E0E10), r, c)
        var g = r * 0.96f
        while (g > r * 0.4f) {
            drawCircle(Color.White.copy(alpha = 0.09f), g, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
            g -= r * 0.035f
        }
        // the light catching the grooves
        drawCircle(Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent, Color.White.copy(alpha = 0.18f), Color.Transparent), c), r, c)
        // a bright rim, so the black disc stands out against the dark cabinet
        drawCircle(Color.White.copy(alpha = 0.35f), r - 1.5f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
        drawCircle(label, r * 0.33f, c)
        drawCircle(Color.White.copy(alpha = 0.18f), r * 0.33f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
        drawCircle(Color(0xFF0E0E10), r * 0.035f, c)
    }
}

/** Behind the tapes: the dark inside of the cabinet, the lid above and the turntable below. */
@Composable
private fun CarouselBack(modifier: Modifier, spineH: Dp) {
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val w = size.width
        val cy = size.height / 2
        val top = cy - spineH.toPx() / 2
        val bottom = cy + spineH.toPx() / 2
        val lidH = 22.dp.toPx()
        // the inside of the drum, darker toward the sides where it curves away
        drawRect(
            Brush.horizontalGradient(listOf(Color.Black, Cavity, Color(0xFF3A2414), Cavity, Color.Black)),
            Offset(0f, top - 12.dp.toPx()), Size(w, bottom - top + 24.dp.toPx()),
        )
        // the lid above the opening
        val lidTop = top - 12.dp.toPx() - lidH
        drawRoundRect(
            Brush.horizontalGradient(listOf(WoodDark, WoodMid, WoodLight, WoodMid, WoodDark)),
            Offset(0f, lidTop), Size(w, lidH), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()),
        )
        for (k in 1..4) { // a little grain
            val y = lidTop + lidH * k / 5f
            drawLine(WoodDark.copy(alpha = 0.25f), Offset(w * 0.06f * k, y), Offset(w - w * 0.05f * k, y), 1f)
        }
        drawLine(Color.White.copy(alpha = 0.25f), Offset(8.dp.toPx(), lidTop + 2.dp.toPx()), Offset(w - 8.dp.toPx(), lidTop + 2.dp.toPx()), 1.5f)
        // the lid's shadow falling into the drum
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent), startY = top - 12.dp.toPx(), endY = top + 18.dp.toPx()), Offset(0f, top - 12.dp.toPx()), Size(w, 30.dp.toPx()))
        // the turntable the tapes stand on
        drawOval(
            Brush.verticalGradient(listOf(WoodLight, WoodMid), startY = bottom - 12.dp.toPx(), endY = bottom + 14.dp.toPx()),
            Offset(10.dp.toPx(), bottom - 12.dp.toPx()), Size(w - 20.dp.toPx(), 26.dp.toPx()),
        )
    }
}

/** In front of the tapes: the turntable's curved rim, shadow at the sides and the door. */
@Composable
private fun CarouselFront(modifier: Modifier, spineH: Dp, open: () -> Float) {
    // cached in its own texture: it only changes while the door slides open, and redrawing
    // its gradients over the spinning carousel every frame was too much for the M500's GPU
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val w = size.width
        val cy = size.height / 2
        val top = cy - spineH.toPx() / 2
        val bottom = cy + spineH.toPx() / 2
        // the rim bows toward you in the middle, like the front of a round table
        val rim = Path().apply {
            moveTo(0f, bottom + 2.dp.toPx())
            quadraticTo(w / 2, bottom + 16.dp.toPx(), w, bottom + 2.dp.toPx())
            lineTo(w, bottom + 30.dp.toPx())
            quadraticTo(w / 2, bottom + 44.dp.toPx(), 0f, bottom + 30.dp.toPx())
            close()
        }
        drawPath(rim, Brush.horizontalGradient(listOf(WoodDark, WoodMid, WoodLight, WoodMid, WoodDark)))
        drawPath(
            Path().apply {
                moveTo(0f, bottom + 2.dp.toPx())
                quadraticTo(w / 2, bottom + 16.dp.toPx(), w, bottom + 2.dp.toPx())
            },
            Color.White.copy(alpha = 0.3f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f),
        )
        // the sides of the opening sink into shadow
        val openTop = top - 12.dp.toPx()
        val openH = bottom - top + 24.dp.toPx()
        drawRect(
            Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.75f), 0.22f to Color.Transparent, 0.78f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f)),
            Offset(0f, openTop), Size(w, openH),
        )
        // the slatted door, slid back to the posts at each side once open
        val post = 16.dp.toPx()
        val cover = post + (w / 2 - post) * (1f - open())
        val slat = 7.dp.toPx()
        for (side in 0..1) {
            val x0 = if (side == 0) 0f else w - cover
            drawRect(
                Brush.horizontalGradient(listOf(WoodDark, WoodMid, WoodDark), startX = x0, endX = x0 + cover),
                Offset(x0, openTop), Size(cover, openH),
            )
            var x = x0 + slat
            while (x < x0 + cover - 1f) {
                drawLine(Color.Black.copy(alpha = 0.45f), Offset(x, openTop), Offset(x, openTop + openH), 1.5f)
                drawLine(Color.White.copy(alpha = 0.1f), Offset(x + 1.5f, openTop), Offset(x + 1.5f, openTop + openH), 1f)
                x += slat
            }
            // the door's leading edge: a finger pull
            val edgeX = if (side == 0) cover else w - cover
            drawLine(Color.Black.copy(alpha = 0.6f), Offset(edgeX, openTop), Offset(edgeX, openTop + openH), 2.5f)
        }
    }
}

/** Which way rotationX tips a case's top edge away from you. */
private const val TILT = 1f

/** The tower: a dark wall, the black column on the left and its orange lights at the flip line. */
@Composable
private fun TowerFrame(modifier: Modifier, line: Dp) {
    Canvas(modifier.clip(RoundedCornerShape(10.dp)).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF2A1C16), Color(0xFF1C1411), Color(0xFF120D0B))))
        val x = 12.dp.toPx()
        val w = 22.dp.toPx()
        val y = line.toPx()
        // the column, rounded like moulded plastic, with a highlight down one side
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color(0xFF0B0B0D), Color(0xFF2B2B30), Color(0xFF111114)), startX = x, endX = x + w),
            Offset(x, 6.dp.toPx()), Size(w, size.height - 12.dp.toPx()),
            androidx.compose.ui.geometry.CornerRadius(w / 2),
        )
        drawLine(Color.White.copy(alpha = 0.18f), Offset(x + w * 0.32f, 14.dp.toPx()), Offset(x + w * 0.32f, size.height - 14.dp.toPx()), 1.5f)
        // two lights where the cases flip, glowing onto the wall
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFF8A1E).copy(alpha = 0.45f), Color.Transparent), center = Offset(x + w / 2, y), radius = 40.dp.toPx()), 40.dp.toPx(), Offset(x + w / 2, y))
        for (dy in listOf(-5.dp.toPx(), 5.dp.toPx())) {
            drawCircle(Color(0xFFFFB347), 3.dp.toPx(), Offset(x + w / 2, y + dy))
            drawCircle(Color(0xFFFFE2B0), 1.2.dp.toPx(), Offset(x + w / 2, y + dy))
        }
        // light falls off toward the floor
        drawRect(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.5f)))
    }
}

/**
 * Modern style: a row of large covers. Swipe sideways and one settles in the middle; the
 * ones beside it step back. The album's name and a play button sit underneath.
 */
@Composable
private fun CoverShelf(
    albums: List<Album>,
    onOpen: (Album) -> Unit,
    onPlay: (Album) -> Unit,
    modifier: Modifier,
    rewind: Boolean,
) {
    if (albums.isEmpty()) return
    val keys = remember(albums) { albums.map { it.key } }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = startIndex(keys, rewind))
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val focused = remember(state) { derivedStateOf { centeredIndex(state) } }
    val scrolling = remember(state) { derivedStateOf { state.isScrollInProgress } }
    RememberFront(keys, focused, rewind)

    if (rewind) LaunchedEffect(keys) {
        state.scrollToItem(minOf(3, albums.lastIndex))
        state.animateScrollToItem(0)
    }
    LaunchedEffect(state) {
        snapshotFlow { focused.value }.distinctUntilChanged().collect {
            if (state.isScrollInProgress) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    fun tap(i: Int) {
        if (i == focused.value) onOpen(albums[i]) else scope.launch { state.animateScrollToItem(i) }
    }

    BoxWithConstraints(modifier) {
        val wide = maxWidth > maxHeight * 1.15f
        val cover = (if (wide) minOf(maxHeight - 120.dp, 280.dp) else minOf(maxWidth * 0.76f, maxHeight - 150.dp, 360.dp)).coerceAtLeast(96.dp)
        val gap = 14.dp
        val pitch = with(density) { (cover + gap).toPx() }
        val coverPx = with(density) { cover.toPx() }.toInt()
        val side = ((maxWidth - cover) / 2).coerceAtLeast(0.dp)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            LazyRow(
                state = state,
                flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
                contentPadding = PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier.fillMaxWidth().height(cover + 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(albums, key = { _, a -> a.key }) { i, a ->
                    Box(
                        Modifier
                            .size(cover)
                            .graphicsLayer {
                                // the middle cover in front, its neighbours stepping back
                                val d = (abs(offsetFromCenter(state, i)) / pitch).coerceAtMost(1.5f)
                                val s = 1f - 0.16f * d
                                scaleX = s
                                scaleY = s
                                alpha = 1f - 0.4f * (d / 1.5f)
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            }
                            .clickable { tap(i) },
                    ) {
                        // cached: scrolling only moves, scales and fades it
                        Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))) { SpineArt(a, small = false, px = coverPx) }
                            Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)))
                        }
                    }
                }
            }
            ShelfCaption(focused, scrolling, albums, onOpen, onPlay, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
        }
    }
}

/** Name, artist and play button of the album in the middle, updated once the row settles. */
@Composable
private fun ShelfCaption(
    focused: androidx.compose.runtime.State<Int>,
    scrolling: androidx.compose.runtime.State<Boolean>,
    albums: List<Album>,
    onOpen: (Album) -> Unit,
    onPlay: (Album) -> Unit,
    modifier: Modifier,
) {
    var shown by remember { mutableIntStateOf(focused.value) }
    LaunchedEffect(focused, scrolling) {
        snapshotFlow { if (scrolling.value) null else focused.value }.filterNotNull().collect { shown = it }
    }
    val i = shown.coerceIn(0, albums.lastIndex)
    val a = albums[i]
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            targetState = a, contentKey = { it.key },
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
            label = "caption", modifier = Modifier.weight(1f).clickable { onOpen(a) },
        ) { x ->
            Column {
                Text(x.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(x.artist, x.year.takeIf { it > 0 }?.toString()).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${i + 1} of ${albums.size}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
        }
        PlayAlbumButton { onPlay(a) }
    }
}

/**
 * The album in the selected spot. Offsets count from the end of the top content padding,
 * and the padding puts the selected spine exactly there (in the middle of the rack, or at
 * its top in the cleaner look), so the selected album is the one nearest offset 0.
 */
private fun centeredIndex(state: LazyListState): Int =
    state.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset) }?.index ?: 0

private fun offsetFromCenter(state: LazyListState, index: Int): Float {
    val info = state.layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return 0f
    return item.offset.toFloat()
}

/** Black plastic rack: side rails with ridges, a dark back wall and a light falloff. */
@Composable
private fun RackFrame(modifier: Modifier, litTop: Boolean = false) {
    // drawn once into a texture: it never changes while the spines scroll over it
    Canvas(modifier.clip(RoundedCornerShape(10.dp)).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        drawRect(Brush.horizontalGradient(listOf(RackDark, Color(0xFF1E1C22), RackDark)))
        val rail = 14.dp.toPx()
        for (x in listOf(0f, size.width - rail)) {
            drawRect(Brush.horizontalGradient(listOf(RackEdge, RackDark), startX = x, endX = x + rail), Offset(x, 0f), Size(rail, size.height))
            var y = 0f
            while (y < size.height) {
                drawLine(Color.Black.copy(alpha = 0.55f), Offset(x + 2f, y), Offset(x + rail - 2f, y), 2f)
                y += 9.dp.toPx()
            }
        }
        // the middle of the rack catches the light, the ends fall into shadow
        drawRect(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = if (litTop) 0f else 0.55f), 0.3f to Color.Transparent,
                0.7f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f),
            )
        )
    }
}

/** The Phoenix rack: a dark hearth with heat rising from below and ash drifting in it. */
@Composable
private fun EmberFrame(modifier: Modifier, litTop: Boolean = false) {
    Canvas(modifier.clip(RoundedCornerShape(18.dp)).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0B0504), Coal, Color(0xFF2A0D06))))
        // the glow of the fire under the column
        drawRect(Brush.radialGradient(
            listOf(Molten.copy(alpha = 0.35f), Blood.copy(alpha = 0.15f), Color.Transparent),
            center = Offset(size.width / 2, size.height * 1.05f), radius = size.height * 0.75f,
        ))
        // drifting ash and sparks (fixed: the rack is drawn once)
        for (i in 0 until 60) {
            val h = (i * 2654435761L).toInt() and 0x7fffffff
            val x = (h % 1000) / 1000f * size.width
            val y = ((h / 1000) % 1000) / 1000f * size.height
            val spark = i % 4 == 0
            drawCircle(
                if (spark) Flame.copy(alpha = 0.25f + 0.5f * y / size.height) else Color.White.copy(alpha = 0.06f),
                radius = if (spark) 1.6.dp.toPx() else 1.dp.toPx(), center = Offset(x, y),
            )
        }
        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = if (litTop) 0f else 0.6f), 0.3f to Color.Transparent, 0.75f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.25f)))
    }
}

/** One ember: a coal-dark pill with the cover smouldering through and a molten rim. */
@Composable
private fun EmberSpine(a: Album) {
    val shape = RoundedCornerShape(50)
    Box(Modifier.fillMaxSize().padding(horizontal = 6.dp).clip(shape).background(Coal)) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f }) { SpineArt(a) }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Coal.copy(alpha = 0.92f), Coal.copy(alpha = 0.5f), Blood.copy(alpha = 0.55f)))))
        Row(
            Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                a.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Flame),
                modifier = Modifier.weight(0.6f, fill = false),
            )
            Text("  ·  ", style = TextStyle(fontSize = 11.sp, color = Molten.copy(alpha = 0.7f)))
            Text(
                a.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 11.sp, color = Color(0xFFF2D7B8).copy(alpha = 0.85f)),
                modifier = Modifier.weight(0.4f, fill = false),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            // molten rim: hot along the bottom edge, a thin bright line on top
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Molten.copy(alpha = 0.55f)), startY = 0f, endY = size.height))
            drawLine(Flame.copy(alpha = 0.55f), Offset(size.height / 2, 0.8f), Offset(size.width - size.height / 2, 0.8f), 1.2f)
        }
        Box(Modifier.fillMaxSize().border(1.dp, Brush.horizontalGradient(listOf(Blood, Molten, Flame, Molten, Blood)), shape))
    }
}

/** The pulled-out ember: the cover as a glowing orb. */
@Composable
private fun EmberOrb(a: Album, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(listOf(Molten.copy(alpha = 0.7f), Blood.copy(alpha = 0.35f), Color.Transparent)), radius = size.minDimension / 2)
        }
        Box(
            Modifier.fillMaxSize(0.8f).clip(androidx.compose.foundation.shape.CircleShape)
                .border(2.dp, Brush.sweepGradient(listOf(Flame, Molten, Blood, Molten, Flame)), androidx.compose.foundation.shape.CircleShape),
        ) { SpineArt(a, small = false) }
    }
}

/** A slice of the cover, as if the spine were printed from it. */
@Composable
private fun SpineArt(a: Album, small: Boolean = true, px: Int = 0) {
    val context = LocalContext.current
    // A spine only shows a thin, softened strip of the cover, so decode a small copy:
    // much cheaper than the full 600 px cover for every spine scrolling past.
    val request = remember(a.artPath, small, px) {
        a.artPath?.let { ImageRequest.Builder(context).data(it).apply { if (small) size(160) else if (px > 0) size(px) }.build() }
    }
    Box(Modifier.fillMaxSize().background(spineColor(a.key))) {
        if (request != null) AsyncImage(request, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun CdSpine(a: Album) {
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(2.dp))) {
        SpineArt(a)
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.2f)))
            )
        )
        Row(
            Modifier.fillMaxSize().padding(start = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                a.artist.uppercase(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.8.sp, color = Color.White),
                modifier = Modifier.weight(0.42f, fill = false),
            )
            Text(
                "  ·  ", style = TextStyle(fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f)),
            )
            Text(
                a.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontSize = 12.sp, color = Color.White.copy(alpha = 0.88f)),
                modifier = Modifier.weight(0.58f, fill = false),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // clear hinge at the left end, with its little ridges
            drawRect(Color.White.copy(alpha = 0.16f), Offset.Zero, Size(9.dp.toPx(), h))
            var x = 2.dp.toPx()
            while (x < 9.dp.toPx()) {
                drawLine(Color.White.copy(alpha = 0.25f), Offset(x, 0f), Offset(x, h), 1f)
                x += 2.dp.toPx()
            }
            // glossy plastic: bright top edge, dark tray line at the bottom
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent), endY = h * 0.45f))
            drawLine(Color.White.copy(alpha = 0.45f), Offset(0f, 0.5f), Offset(w, 0.5f), 1f)
            drawRect(Color.Black.copy(alpha = 0.6f), Offset(0f, h - 3.dp.toPx()), Size(w, 3.dp.toPx()))
        }
    }
}

@Composable
private fun TapeSpine(a: Album, titleOnly: Boolean = false) {
    val mono = FontFamily.Monospace
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)).background(Color(0xFF26242B))) {
        // the J-card spine shows through the clear case
        Box(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(1.dp))) {
            SpineArt(a)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.15f)))
            // typed label strip
            Row(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.88f)
                    .fillMaxHeight(0.72f)
                    .background(Paper, RoundedCornerShape(1.dp))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // a short label only has room for the title
                if (!titleOnly) {
                    Text(
                        a.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = mono, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF2A2230)),
                        modifier = Modifier.weight(0.42f, fill = false),
                    )
                    Text(" — ", style = TextStyle(fontFamily = mono, fontSize = 11.sp, color = Color(0xFF6C5763)))
                }
                Text(
                    a.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = mono, fontSize = 11.sp, color = Color(0xFF3A2C35)),
                    modifier = Modifier.weight(0.58f, fill = false),
                )
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // ridged ends of the case
            for (x0 in listOf(0f, w - 10.dp.toPx())) {
                var x = x0 + 2.dp.toPx()
                while (x < x0 + 9.dp.toPx()) {
                    drawLine(Color.White.copy(alpha = 0.12f), Offset(x, 3f), Offset(x, h - 3f), 1.5f)
                    x += 2.5f.dp.toPx()
                }
            }
            // smoky plastic sheen
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Black.copy(alpha = 0.3f))))
            drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, 0.5f), Offset(w, 0.5f), 1f)
        }
    }
}

/** Reads the centered album here, so only this part recomposes as the rack scrolls. */
@Composable
private fun FocusedCase(
    focused: androidx.compose.runtime.State<Int>,
    scrolling: androidx.compose.runtime.State<Boolean>,
    albums: List<Album>,
    medium: Medium,
    caseSize: Dp,
    onOpen: (Album) -> Unit,
    onPlay: (Album) -> Unit,
    modifier: Modifier,
) {
    // The case is pulled out once the rack comes to rest, not for every spine flying past:
    // swapping in a new cover each time made fast scrolls stutter.
    var shown by remember { mutableIntStateOf(focused.value) }
    LaunchedEffect(focused, scrolling) {
        snapshotFlow { if (scrolling.value) null else focused.value }
            .filterNotNull()
            .collect { shown = it }
    }
    val i = shown.coerceIn(0, albums.lastIndex)
    PulledOut(albums[i], i, albums.size, medium, caseSize, onOpen, onPlay, modifier)
}

/** The case pulled out of the rack: the cover, the album and a play button. */
@Composable
private fun PulledOut(
    album: Album,
    index: Int,
    count: Int,
    medium: Medium,
    caseSize: Dp,
    onOpen: (Album) -> Unit,
    onPlay: (Album) -> Unit,
    modifier: Modifier,
) {
    val vertical = caseSize > 120.dp
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedContent(
            targetState = album,
            transitionSpec = {
                (slideInHorizontally(tween(260)) { -it / 3 } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(200)) { it / 4 } + fadeOut(tween(160)))
            },
            contentKey = { it.key },
            label = "pulled",
        ) { a ->
            val case: @Composable () -> Unit = {
                Box(Modifier.clickable { onOpen(a) }) {
                    when (medium) {
                        Medium.CD -> CaseFront(a, Modifier.size(caseSize), hinge = true)
                        Medium.Tape -> CaseFront(a, Modifier.height(caseSize).aspectRatio(0.82f), hinge = false)
                        Medium.Ember -> EmberOrb(a, Modifier.size(caseSize))
                        Medium.Sleeve -> Box(Modifier.size(caseSize).shadow(10.dp, RoundedCornerShape(2.dp)).clip(RoundedCornerShape(2.dp))) { SpineArt(a, small = false) }
                    }
                }
            }
            val text: @Composable (Modifier) -> Unit = { m ->
                Column(m, horizontalAlignment = if (vertical) Alignment.CenterHorizontally else Alignment.Start) {
                    Text(
                        a.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textAlign = if (vertical) TextAlign.Center else TextAlign.Start,
                    )
                    Text(
                        listOfNotNull(a.artist, a.year.takeIf { it > 0 }?.toString()).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${index + 1} of $count",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
            }
            if (vertical) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    case()
                    Spacer(Modifier.height(12.dp))
                    text(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    PlayAlbumButton { onPlay(a) }
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    case()
                    Spacer(Modifier.width(14.dp))
                    text(Modifier.weight(1f))
                    PlayAlbumButton { onPlay(a) }
                }
            }
        }
        if (!LocalLook.current.clean) Text(
            if (medium == Medium.Ember) "Scroll the embers · tap the orb to open it" else if (medium == Medium.Tape || medium == Medium.Sleeve) "Spin the carousel · tap the ${medium.noun} to open it" else "Scroll the rack · tap the ${medium.noun} to open it",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}

/** Front of a jewel case (with hinge) or a cassette case (J-card behind smoky plastic). */
@Composable
private fun CaseFront(a: Album, modifier: Modifier, hinge: Boolean, shadow: Boolean = true) {
    Box(
        modifier
            .then(if (shadow) Modifier.shadow(10.dp, RoundedCornerShape(3.dp)) else Modifier)
            .clip(RoundedCornerShape(3.dp))
            .background(if (hinge) Color(0xFF1A1A1E) else Color(0xFF26242B)),
    ) {
        Box(Modifier.fillMaxSize().padding(if (hinge) 0.dp else 5.dp).clip(RoundedCornerShape(1.dp))) {
            SpineArt(a, small = false)
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (hinge) {
                drawRect(Color.White.copy(alpha = 0.16f), Offset.Zero, Size(w * 0.08f, h))
                var x = w * 0.012f
                while (x < w * 0.08f) {
                    drawLine(Color.White.copy(alpha = 0.22f), Offset(x, 0f), Offset(x, h), 1f)
                    x += w * 0.016f
                }
                drawLine(Color.Black.copy(alpha = 0.35f), Offset(w * 0.08f, 0f), Offset(w * 0.08f, h), 2f)
            }
            drawRect(
                Brush.linearGradient(
                    0f to Color.Transparent, 0.38f to Color.Transparent,
                    0.46f to Color.White.copy(alpha = 0.2f), 0.56f to Color.Transparent,
                    start = Offset.Zero, end = Offset(w, h),
                )
            )
        }
        Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(3.dp)))
    }
}

/**
 * Play button for the album in front. In the cleaner look it's a quieter tonal button, so it
 * doesn't compete with the mini player's play button just below it.
 */
@Composable
internal fun PlayAlbumButton(onClick: () -> Unit) {
    if (LocalLook.current.clean) androidx.compose.material3.FilledTonalIconButton(onClick = onClick) { Icon(Icons.Rounded.PlayArrow, "Play album") }
    else FilledIconButton(onClick = onClick) { Icon(Icons.Rounded.PlayArrow, "Play album") }
}

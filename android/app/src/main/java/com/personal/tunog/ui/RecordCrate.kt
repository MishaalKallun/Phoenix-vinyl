package com.personal.tunog.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.personal.tunog.library.Album
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Albums standing in a record crate. Drag down to pull the front record toward you and
 * reveal the next one; drag up to put records back. When the albums change (a new search),
 * the crate flips back through to the first match.
 */
@Composable
fun RecordCrate(
    albums: List<Album>,
    onOpen: (Album) -> Unit,
    onPlay: (Album) -> Unit,
    modifier: Modifier = Modifier,
    rewind: Boolean = true,
) {
    if (albums.isEmpty()) return
    val pos = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val last = albums.lastIndex
    val keys = remember(albums) { albums.map { it.key } }
    val frontKey = remember { arrayOfNulls<String>(1) }
    val current = rememberUpdatedState(albums)
    val open = rememberUpdatedState(onOpen)

    LaunchedEffect(keys) {
        if (rewind) {
            // a short flip back: every record it passes has to be drawn, so only a few
            val start = minOf(3, last).toFloat()
            pos.snapTo(start)
            pos.animateTo(0f, tween(durationMillis = 420 + 60 * start.toInt(), easing = FastOutSlowInEasing))
        } else {
            // the library changed underneath (tags arriving): stay on the same record
            val i = frontKey[0]?.let { keys.indexOf(it) } ?: -1
            pos.snapTo((if (i >= 0) i.toFloat() else pos.value).coerceIn(0f, last.toFloat()))
        }
    }

    fun settle(velocity: Float, step: Float) = scope.launch {
        val target = (pos.value + velocity / (step * 5f)).roundToInt().coerceIn(0, last)
        pos.animateTo(target.toFloat(), spring(dampingRatio = 0.85f, stiffness = 260f), initialVelocity = velocity / step)
    }

    BoxWithConstraints(modifier) {
    // Landscape: the crate on the left, the front record's details beside it, so the
    // records get the full height instead of sharing it with the info row.
    val wide = maxWidth > maxHeight * 1.3f
    val infoWidth = maxWidth * 0.36f
    val crate: @Composable (Modifier) -> Unit = { m ->
        BoxWithConstraints(m.clipToBounds()) {
            // With little height, the records stand taller and peek out less.
            val card = if (wide) minOf(maxWidth * 0.85f, maxHeight * 0.74f) else minOf(maxWidth * 0.8f, maxHeight * 0.58f)
            val lip = card * (if (wide) 0.16f else 0.2f)
            val density = LocalDensity.current
            val step = with(density) { (card * 0.42f).toPx() }
            val peek = with(density) { (card * (if (wide) 0.055f else 0.085f)).toPx() }
            val drag = rememberDraggableState { delta ->
                scope.launch { pos.snapTo((pos.value + delta / step).coerceIn(-0.35f, last + 0.35f)) }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .draggable(drag, Orientation.Vertical, onDragStopped = { v -> settle(v, step) })
                    // One tap handler for the whole crate: it always opens the record at the
                    // front. (Per-record handlers let the invisible, tipped-forward records
                    // catch taps and scroll back instead.)
                    .pointerInput(Unit) {
                        detectTapGestures {
                            val list = current.value
                            if (list.isNotEmpty()) open.value(list[pos.value.roundToInt().coerceIn(0, list.lastIndex)])
                        }
                    },
            ) {
                val p = pos.value
                val base = floor(p).toInt()
                for (i in (base - 1)..(base + 7)) {
                    if (i !in albums.indices) continue
                    val a = albums[i]
                    val d = i - p
                    if (d < -0.9f) continue // already out of view
                    val z = if (d < 0) 1f - d else -d
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = lip * 0.45f)
                            .size(card)
                            .zIndex(z)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0.5f, 1f)
                                cameraDistance = 12f * density.density
                                if (d >= 0f) {
                                    // Standing in the crate: each one further back peeks out above.
                                    translationY = -d * peek
                                    val s = 1f - 0.045f * d
                                    scaleX = s; scaleY = s
                                    rotationX = 7f
                                    alpha = (7f - d).coerceIn(0f, 1f)
                                } else {
                                    // Pulled forward: tips toward you and drops out of view.
                                    val t = -d
                                    rotationX = 7f - 80f * t.coerceAtMost(1.2f)
                                    translationY = t * size.height * 0.22f
                                    alpha = (2f - t * 2.2f).coerceIn(0f, 1f)
                                }
                            }
                            .shadow(10.dp, RoundedCornerShape(3.dp)),
                    ) {
                        Artwork(a.artPath, Modifier.fillMaxSize(), corner = 3)
                        // Sleeves further back sit in the crate's shadow.
                        if (d > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (d * 0.13f).coerceAtMost(0.6f))))
                        Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(3.dp)))
                    }
                }
                // Front panel of the crate.
                val wood = MaterialTheme.colorScheme.surfaceContainerHighest
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(0.94f)
                        .height(lip)
                        .zIndex(0.5f)
                        .shadow(6.dp, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(
                            Brush.verticalGradient(listOf(wood, wood.copy(alpha = 0.92f), Color.Black.copy(alpha = 0.35f))),
                            RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp),
                        ),
                ) {
                    Box(
                        Modifier.align(Alignment.Center).fillMaxWidth(0.3f).height(lip * 0.22f)
                            .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(50)),
                    )
                }
            }
        }
    }

    val index = pos.value.roundToInt().coerceIn(0, last)
    val front = albums[index]
    frontKey[0] = front.key
    val clean = com.personal.tunog.ui.theme.LocalLook.current.clean
    val hint: @Composable (Modifier) -> Unit = { m ->
        if (!clean) Text(
            "Drag down to flip through · tap a record to open it",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = m,
        )
    }
    if (wide) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            crate(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.width(infoWidth).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(front.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(
                    front.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
                Text(
                    "${index + 1} of ${albums.size}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
                Spacer(Modifier.height(12.dp))
                PlayAlbumButton { onPlay(front) }
                Spacer(Modifier.height(12.dp))
                hint(Modifier.fillMaxWidth())
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            crate(Modifier.fillMaxWidth().weight(1f))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(front.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${front.artist} · ${index + 1} of ${albums.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                PlayAlbumButton { onPlay(front) }
            }
            hint(Modifier.fillMaxWidth().padding(bottom = 4.dp))
        }
    }
    }
}

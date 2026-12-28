package com.personal.tunog.ui

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.personal.tunog.library.durationLabel

/*
 * "Modern": no imitation hardware. The cover is the player — large, rounded, with a soft glow
 * in its own colours — on quiet neutral surfaces, with the accent taken from the artwork.
 */

/** Blur needs Android 12; older phones get a plain soft glow instead. */
private val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** The cover, rounded, or a calm placeholder when there's no artwork. */
@Composable
fun ModernArt(art: Any?, corner: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), MaterialTheme.colorScheme.surfaceContainerHighest),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) AsyncImage(cover(art), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.fillMaxSize(0.32f))
        // a hairline edge, so light covers don't melt into a light background
        Box(Modifier.fillMaxSize().border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), shape))
    }
}

/**
 * Now Playing: the cover with a glow of its own colours behind it. It settles back a little
 * when paused and comes forward when the music plays.
 */
@Composable
fun ModernCover(art: Any?, playing: Boolean, modifier: Modifier = Modifier) {
    val scale by animateFloatAsState(
        if (playing) 1f else 0.88f,
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow), label = "coverScale",
    )
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        // the blur scales with the cover, so a small cover's halo still fades out inside its layer
        val blurRadius = maxWidth * 0.09f
        // the glow: the cover itself, blurred and spread out behind (drawn once, then only faded)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = 0.35f + 0.5f * ((scale - 0.88f) / 0.12f).coerceIn(0f, 1f)
                    translationY = 18.dp.toPx()
                    // drawn small with room around it, then enlarged: the blur fades out inside
                    // its own layer instead of being cut off at the layer's edge
                    scaleX = 1.45f
                    scaleY = 1.45f
                },
            contentAlignment = Alignment.Center,
        ) {
            if (canBlur && art != null) {
                AsyncImage(
                    cover(art), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(0.5f).blur(blurRadius, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded),
                )
            } else {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent)), size.minDimension * 0.6f)
                }
            }
        }
        ModernArt(
            art, 20.dp,
            Modifier
                .fillMaxSize(0.86f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    // cached: the cover is only moved while it scales, never redrawn
                    compositingStrategy = CompositingStrategy.Offscreen
                },
        )
    }
}

/** Mini player, empty states and the style picker: a small rounded cover. */
@Composable
fun ModernMini(art: Any?, height: Dp) {
    ModernArt(art, height * 0.2f, Modifier.size(height))
}

/** Album and playlist headers: the cover with its glow, a little smaller than Now Playing's. */
@Composable
fun ModernHero(art: Any?, spinning: Boolean, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // a little inset on a phone-width header; a small header (landscape) uses all of its room
        ModernCover(art, true, Modifier.fillMaxWidth(if (maxWidth < 260.dp) 1f else 0.82f))
    }
}

// ------------------------------------------------------------------ immersion

/** Immersion for Modern: the cover over a blurred, dimmed copy of itself, and plain controls. */
@Composable
fun ModernFace(
    art: Any?,
    info: NowInfo,
    playing: Boolean,
    landscape: Boolean,
    prev: () -> Unit,
    toggle: () -> Unit,
    next: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0D))) {
        if (art != null) {
            AsyncImage(
                cover(art), null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(if (canBlur) Modifier.blur(60.dp) else Modifier).graphicsLayer { alpha = 0.75f },
            )
        }
        // dim it enough that white text always reads
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.7f)))))
        if (landscape) {
            Row(Modifier.fillMaxSize().padding(28.dp), verticalAlignment = Alignment.CenterVertically) {
                ModernArt(art, 22.dp, Modifier.fillMaxHeight().aspectRatio(1f))
                Spacer(Modifier.width(32.dp))
                ModernControls(info, playing, prev, toggle, next, Modifier.weight(1f))
            }
        } else {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                ModernArt(art, 22.dp, Modifier.fillMaxWidth().widthIn(max = 460.dp).aspectRatio(1f))
                Spacer(Modifier.height(32.dp))
                ModernControls(info, playing, prev, toggle, next, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ModernControls(info: NowInfo, playing: Boolean, prev: () -> Unit, toggle: () -> Unit, next: () -> Unit, modifier: Modifier) {
    val white = Color.White
    Column(modifier) {
        Text(
            info.title, color = white, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        )
        Spacer(Modifier.height(4.dp))
        Text(info.artist, color = white.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(24.dp))
        // a slim progress line with a round end
        Canvas(Modifier.fillMaxWidth().height(4.dp)) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(white.copy(alpha = 0.22f), cornerRadius = r)
            drawRoundRect(white, size = Size(size.width * info.progress, size.height), cornerRadius = r)
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(durationLabel(info.positionMs), color = white.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            Text(durationLabel(info.durationMs), color = white.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End)
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            RoundKey(Icons.Rounded.SkipPrevious, "Previous", 56.dp, filled = false, onClick = prev)
            RoundKey(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", 76.dp, filled = true, onClick = toggle)
            RoundKey(Icons.Rounded.SkipNext, "Next", 56.dp, filled = false, onClick = next)
        }
    }
}

@Composable
private fun RoundKey(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, size: Dp, filled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (filled) Color.White else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (filled) Color(0xFF0B0B0D) else Color.White, modifier = Modifier.size(size * 0.5f))
    }
}

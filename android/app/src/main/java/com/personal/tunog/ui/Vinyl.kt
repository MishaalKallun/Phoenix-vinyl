package com.personal.tunog.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

private val Vinyl = Color(0xFF0E0D0C)
private val VinylRim = Color(0xFF2A2724)

/**
 * A vinyl record. The artwork is printed on the centre label; it turns at 33⅓ rpm
 * while [spinning] and coasts to a stop where it is when paused.
 */
@Composable
fun VinylRecord(label: Any?, spinning: Boolean, modifier: Modifier = Modifier) {
    val rotation = rememberSpin(spinning, 1800)
    val labelColor = MaterialTheme.colorScheme.primary
    val hole = MaterialTheme.colorScheme.background

    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Box(
            // drawn once into a texture that only turns (cheap at full-screen sizes)
            Modifier.fillMaxSize().graphicsLayer {
                rotationZ = rotation.value
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                drawCircle(Vinyl, r)
                var g = r * 0.95f
                while (g > r * 0.42f) {
                    drawCircle(Color.White.copy(alpha = 0.04f), g, style = Stroke(width = 1f))
                    g -= r * 0.028f
                }
                // run-out groove and lead-in band
                drawCircle(Color.White.copy(alpha = 0.07f), r * 0.41f, style = Stroke(width = r * 0.01f))
                drawCircle(Color.White.copy(alpha = 0.06f), r * 0.96f, style = Stroke(width = r * 0.012f))
                drawCircle(VinylRim, r, style = Stroke(width = r * 0.02f))
            }
            Box(
                Modifier.fillMaxSize(0.38f).clip(CircleShape).background(labelColor),
                contentAlignment = Alignment.Center,
            ) {
                if (label != null) {
                    AsyncImage(cover(label), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Box(Modifier.fillMaxSize(0.035f).clip(CircleShape).background(hole))
        }
        // Light sheen stays still while the record turns underneath it.
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(
                brush = Brush.sweepGradient(
                    0f to Color.Transparent,
                    0.12f to Color.White.copy(alpha = 0.09f),
                    0.25f to Color.Transparent,
                    0.62f to Color.Transparent,
                    0.75f to Color.White.copy(alpha = 0.07f),
                    0.88f to Color.Transparent,
                    center = Offset(size.width / 2, size.height / 2),
                ),
                radius = r,
            )
        }
    }
}

/**
 * Album sleeve with the record sliding out of it while it plays.
 * Used on Now Playing and album pages.
 */
@Composable
fun SleeveWithRecord(art: Any?, spinning: Boolean, modifier: Modifier = Modifier, progress: Float = 0f, tonearm: Boolean = false) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val sleeve = maxWidth * 0.74f
        val travel = maxWidth - sleeve
        val out by animateFloatAsState(
            if (spinning) 1f else 0.45f,
            animationSpec = spring(dampingRatio = 0.8f, stiffness = 120f),
            label = "recordOut",
        )
        Box(Modifier.fillMaxWidth().height(sleeve)) {
            VinylRecord(
                art,
                spinning,
                Modifier
                    .size(sleeve * 0.96f)
                    .align(Alignment.CenterStart)
                    .offset(x = travel * out + sleeve * 0.02f),
            )
            Artwork(
                art,
                Modifier
                    .size(sleeve)
                    .align(Alignment.CenterStart)
                    .shadow(18.dp, RoundedCornerShape(3.dp)),
                corner = 3,
            )
            if (tonearm) Tonearm(spinning, progress, Modifier.fillMaxSize())
        }
    }
}

/** Small placeholder record, shown when a song has no artwork. */
@Composable
fun RecordPlaceholder(modifier: Modifier = Modifier) {
    val label = MaterialTheme.colorScheme.primary
    Canvas(modifier.aspectRatio(1f).padding(4.dp)) {
        val r = size.minDimension / 2
        drawCircle(Vinyl, r)
        drawCircle(Color.White.copy(alpha = 0.06f), r * 0.75f, style = Stroke(width = 1f))
        drawCircle(Color.White.copy(alpha = 0.06f), r * 0.6f, style = Stroke(width = 1f))
        drawCircle(label, r * 0.34f)
        drawCircle(Vinyl, r * 0.05f)
    }
}

/** Outlined, monospaced badge like a catalogue number: "FLAC · 24-bit · 96 kHz". */
@Composable
fun FormatBadge(text: String, highlight: Boolean = false) {
    val color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = color,
        modifier = Modifier
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

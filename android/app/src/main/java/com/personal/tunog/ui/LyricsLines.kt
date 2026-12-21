package com.personal.tunog.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.personal.tunog.lyrics.Lyrics
import com.personal.tunog.lyrics.LyricLine
import com.personal.tunog.lyrics.RomajiMode

/**
 * Synced lyrics that follow the song. Every line keeps the same size and weight (so nothing
 * reflows); the current one is simply brighter, a touch larger and in the accent colour, and
 * the change fades in. The list glides so the current line sits a third of the way down.
 */
@Composable
fun SyncedLyrics(l: Lyrics, positionMs: Long, romaji: RomajiMode, onSeek: (Long) -> Unit) {
    val listState = rememberLazyListState()
    val current = l.lines.indexOfLast { it.timeMs <= positionMs + 250 }

    LaunchedEffect(current) {
        if (current < 0) return@LaunchedEffect
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == current }
        if (item != null) {
            // already on screen: one smooth glide to the reading position
            val target = (info.viewportEndOffset - info.viewportStartOffset) / 3
            val delta = (item.offset + item.size / 2 - target).toFloat()
            listState.animateScrollBy(delta, tween(700, easing = FastOutSlowInEasing))
        } else {
            // jumped (seek): bring it into view without a long fast scroll
            listState.scrollToItem(current, -(info.viewportEndOffset - info.viewportStartOffset) / 3)
        }
    }

    LazyColumn(state = listState, contentPadding = PaddingValues(vertical = 64.dp, horizontal = 20.dp), modifier = Modifier.fillMaxSize()) {
        itemsIndexed(l.lines) { i, line ->
            LyricRow(line, state = when { i == current -> 0; i < current -> -1; else -> 1 }, romaji = romaji) { onSeek(line.timeMs) }
        }
    }
}

/** [state]: -1 sung, 0 now, 1 still to come. */
@Composable
private fun LyricRow(line: LyricLine, state: Int, romaji: RomajiMode, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val now = state == 0
    val spec = tween<Float>(600, easing = FastOutSlowInEasing)
    val scale by animateFloatAsState(if (now) 1.06f else 1f, spec, label = "lineScale")
    val alpha by animateFloatAsState(when (state) { 0 -> 1f; -1 -> 0.38f; else -> 0.62f }, spec, label = "lineAlpha")
    val color by animateColorAsState(if (now) colors.primary else colors.onSurface, tween(600), label = "lineColor")

    val main = when {
        romaji == RomajiMode.Only && !line.romaji.isNullOrBlank() -> line.romaji
        else -> line.text
    }.ifBlank { "♪" }
    val sub = if (romaji == RomajiMode.Under && !line.romaji.isNullOrBlank() && line.romaji != line.text) line.romaji else null

    Column(
        Modifier
            .fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(vertical = 7.dp)
            .graphicsLayer {
                scaleX = scale; scaleY = scale
                this.alpha = alpha
                transformOrigin = TransformOrigin.Center
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(main, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = color, textAlign = TextAlign.Center)
        if (sub != null) {
            Text(
                sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                color = color.copy(alpha = 0.75f), modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** Unsynced lyrics: plain text, with the romaji under each line when shown. */
@Composable
fun PlainLyrics(l: Lyrics, romaji: RomajiMode) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        l.lines.forEach { line ->
            val main = if (romaji == RomajiMode.Only && !line.romaji.isNullOrBlank()) line.romaji else line.text
            Text(main, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            if (romaji == RomajiMode.Under && !line.romaji.isNullOrBlank()) {
                Text(
                    line.romaji, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
    }
}

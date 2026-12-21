package com.personal.tunog.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.PlaybackParameters
import com.personal.tunog.app
import com.personal.tunog.library.durationLabel
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

private val SPEEDS = listOf(0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f)

/** Semitones a pitch factor stands for (rounded). */
internal fun semitones(pitch: Float) = (12 * log2(pitch)).roundToInt()

/**
 * Playback options: speed, pitch, A–B repeat, crossfeed and album shuffle. Anything that
 * changes the samples (speed, pitch, crossfeed) ends bit-perfect output while it's on.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaybackOptionsDialog(p: PlayerUi, positionMs: Long, params: PlaybackParameters, onDismiss: () -> Unit) {
    val app = LocalContext.current.app
    val c = p.controller
    val ab by app.abLoop.state.collectAsStateWithLifecycle()
    val eq by app.eq.state.collectAsStateWithLifecycle()
    val id = p.item?.mediaId
    val mine = ab.mediaId == id
    val semis = semitones(params.pitch)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Speed, null) },
        title = { Text("Playback") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Speed", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SPEEDS.forEach { s ->
                        FilterChip(
                            selected = kotlin.math.abs(params.speed - s) < 0.001f,
                            onClick = { c.playbackParameters = PlaybackParameters(s, params.pitch) },
                            label = { Text(if (s == 1f) "Normal" else "${s}×") },
                        )
                    }
                }
                Text("Pitch", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { setSemis(p, params, semis - 1) }, enabled = semis > -6) { Text("−") }
                    Text(
                        if (semis == 0) "Original key" else "%+d semitone%s".format(semis, if (kotlin.math.abs(semis) == 1) "" else "s"),
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = { setSemis(p, params, semis + 1) }, enabled = semis < 6) { Text("+") }
                }
                if (params.speed != 1f || semis != 0) {
                    TextButton(onClick = { c.playbackParameters = PlaybackParameters.DEFAULT }) { Text("Back to normal speed and key") }
                }

                Text("A–B repeat", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { app.abLoop.tap(id, positionMs) }, enabled = !p.isRadio) {
                        Text(
                            when {
                                !mine || !ab.hasA -> "Set A here"
                                !ab.active -> "Set B here"
                                else -> "Stop looping"
                            }
                        )
                    }
                    Text(
                        when {
                            !mine || !ab.hasA -> "Loop part of this song"
                            !ab.active -> "From ${durationLabel(ab.a)} to…"
                            else -> "Looping ${durationLabel(ab.a)} – ${durationLabel(ab.b)}"
                        },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    Modifier.fillMaxWidth().clickable { app.eq.setCrossfeed(!eq.crossfeed) }.padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Headphone crossfeed")
                        Text(
                            "Blends a little of each side into the other, like speakers. Easier on old hard-panned stereo.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(eq.crossfeed, { app.eq.setCrossfeed(it) })
                }
                Text(
                    "Speed, pitch and crossfeed change the sound, so output isn't bit-perfect while they're on.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )

                TextButton(
                    onClick = { p.shuffleQueueByAlbum(); onDismiss() },
                    enabled = !p.isRadio && p.queue.size > 1,
                    modifier = Modifier.padding(top = 4.dp),
                ) { Text("Shuffle the queue by album") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

private fun setSemis(p: PlayerUi, params: PlaybackParameters, semis: Int) {
    p.controller.playbackParameters = PlaybackParameters(params.speed, 2f.pow(semis / 12f))
}

package com.personal.tunog.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.tunog.app
import com.personal.tunog.playback.EQ_BANDS
import com.personal.tunog.playback.EQ_MAX_DB
import com.personal.tunog.playback.EqProfile
import com.personal.tunog.playback.eqResponseDb
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The equalizer: on/off, profiles (presets and your own), a curve of what it does to the
 * sound, ten band sliders and the preamp. Changes are heard straight away.
 */
@Composable
fun EqualizerSheet(onDismiss: () -> Unit) {
    val app = LocalContext.current.app
    val eq = app.eq
    val s by eq.state.collectAsStateWithLifecycle()
    val hiby by app.hiby.status.collectAsStateWithLifecycle()
    var naming by remember { mutableStateOf<String?>(null) }      // "new" or a profile id to rename
    var confirmDelete by remember { mutableStateOf<EqProfile?>(null) }
    val colors = MaterialTheme.colorScheme
    val selected = s.selected

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        HideStatusBarHere()
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            // ---- header
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Equalizer", style = MaterialTheme.typography.titleLarge)
                    Text(
                        when {
                            !s.enabled -> "Off: music plays exactly as recorded"
                            s.working.isFlat -> "On, but flat: nothing is changed"
                            else -> (selected?.name ?: "Custom") + if (s.dirty) " (edited)" else ""
                        },
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    )
                }
                Switch(checked = s.enabled, onCheckedChange = eq::setEnabled)
            }
            if (s.enabled && !s.working.isFlat && hiby.listed) {
                Text(
                    "While the EQ shapes the sound, playback isn't bit-perfect. Turn it off for untouched Direct output.",
                    style = MaterialTheme.typography.bodySmall, color = colors.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Volume levelling", style = MaterialTheme.typography.titleSmall)
                    Text("Evens out loud and quiet songs", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Switch(checked = s.levelling, onCheckedChange = eq::setLevelling)
            }

            // ---- profiles
            Spacer(Modifier.height(8.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(s.all, key = { it.id }) { p ->
                    FilterChip(
                        selected = p.id == s.selectedId,
                        onClick = { eq.select(p); if (!s.enabled) eq.setEnabled(true) },
                        label = { Text(p.name) },
                    )
                }
                item(key = "new") {
                    FilterChip(selected = false, onClick = { naming = "new" }, label = { Text("Save as new") },
                        leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) })
                }
            }

            // ---- curve
            Spacer(Modifier.height(12.dp))
            ResponseCurve(s.working, s.enabled, Modifier.fillMaxWidth().height(110.dp).padding(horizontal = 16.dp))

            // ---- bands
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                EQ_BANDS.forEachIndexed { i, f ->
                    BandSlider(
                        freq = f, db = s.working.gains[i], enabled = s.enabled,
                        onChange = { v -> eq.setBand(i, v) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // ---- preamp
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Preamp", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(64.dp))
                Slider(
                    value = s.working.preamp, onValueChange = { eq.setPreamp((it * 2).roundToInt() / 2f) },
                    valueRange = -EQ_MAX_DB..6f, enabled = s.enabled, modifier = Modifier.weight(1f),
                )
                Text(if (abs(s.working.preamp) < 0.05f) "0 dB" else "%+.1f dB".format(s.working.preamp), style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(64.dp), textAlign = TextAlign.End)
            }
            val peak = (s.working.gains.maxOrNull() ?: 0f) + s.working.preamp
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (s.enabled && peak > 0.05f) {
                    Text(
                        "Loud boosts may clip.", style = MaterialTheme.typography.bodySmall, color = colors.error,
                        modifier = Modifier.padding(start = 8.dp).weight(1f),
                    )
                    TextButton(onClick = eq::autoPreamp) { Text("Fix with preamp") }
                } else Spacer(Modifier.weight(1f))
            }

            // ---- actions
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                if (s.dirty) TextButton(onClick = eq::revert) {
                    Icon(Icons.Rounded.Undo, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Undo changes")
                }
                if (selected != null && !selected.builtIn) {
                    TextButton(onClick = { naming = selected.id }) {
                        Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Rename")
                    }
                    TextButton(onClick = { confirmDelete = selected }) {
                        Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Delete")
                    }
                }
                if (s.dirty) TextButton(onClick = { if (selected == null || selected.builtIn) naming = "new" else eq.save() }) {
                    Text(if (selected == null || selected.builtIn) "Save as new…" else "Save")
                }
            }
            Text(
                "Drag a band up or down; double-tap it to reset. Presets can't be changed: edit one and save it as your own.",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }

    naming?.let { target ->
        val existing = s.all.firstOrNull { it.id == target }
        var name by remember(target) { mutableStateOf(existing?.name ?: suggestName(s.working, s.all)) }
        AlertDialog(
            onDismissRequest = { naming = null },
            title = { Text(if (existing == null) "Save profile" else "Rename profile") },
            text = {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name, e.g. your headphones") })
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    if (existing == null) eq.saveAs(name) else eq.rename(existing.id, name)
                    naming = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { naming = null }) { Text("Cancel") } },
        )
    }
    confirmDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete “${p.name}”?") },
            text = { Text("This profile will be gone. The EQ switches back to Flat if it was in use.") },
            confirmButton = { TextButton(onClick = { eq.delete(p.id); confirmDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

private fun suggestName(p: EqProfile, all: List<EqProfile>): String {
    val base = if (p.id.startsWith("preset:")) "My ${p.name}" else p.name
    var n = base
    var k = 2
    while (all.any { it.name.equals(n, ignoreCase = true) }) n = "$base ${k++}"
    return n
}

/** What the EQ does to the sound, from 20 Hz to 20 kHz on a log scale, ±12 dB. */
@Composable
private fun ResponseCurve(p: EqProfile, enabled: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val line = if (enabled) colors.primary else colors.outline
    val points = remember(p) {
        val n = 120
        List(n) { i ->
            val f = 20.0 * 1000.0.pow(i / (n - 1.0)) // 20 Hz … 20 kHz
            f to eqResponseDb(p, f) - p.preamp // the shape; the preamp only moves it all down
        }
    }
    Canvas(modifier.background(colors.surfaceContainer, RoundedCornerShape(12.dp))) {
        val w = size.width
        val h = size.height
        fun x(f: Double) = (log10(f / 20.0) / 3.0 * w).toFloat()
        fun y(db: Double) = (h / 2 - (db.coerceIn(-15.0, 15.0) / 15.0) * (h / 2 - 6)).toFloat()
        // grid: 0 dB and ±6 dB, and the band centres
        for (db in listOf(-6.0, 0.0, 6.0)) {
            drawLine(colors.outlineVariant.copy(alpha = if (db == 0.0) 0.9f else 0.4f), Offset(0f, y(db)), Offset(w, y(db)), 1f)
        }
        EQ_BANDS.forEach { f -> drawLine(colors.outlineVariant.copy(alpha = 0.25f), Offset(x(f.toDouble()), 0f), Offset(x(f.toDouble()), h), 1f) }
        val path = Path()
        points.forEachIndexed { i, (f, db) -> if (i == 0) path.moveTo(x(f), y(db)) else path.lineTo(x(f), y(db)) }
        val fill = Path().apply { addPath(path); lineTo(w, y(0.0)); lineTo(0f, y(0.0)); close() }
        drawPath(fill, Brush.verticalGradient(listOf(line.copy(alpha = 0.25f), line.copy(alpha = 0.02f))))
        drawPath(path, line, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** A vertical fader for one band: drag to set ±12 dB in half-dB steps; double-tap for 0. */
@Composable
private fun BandSlider(freq: Float, db: Float, enabled: Boolean, onChange: (Float) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val current by rememberUpdatedState(db)
    val change by rememberUpdatedState(onChange)
    val accent = if (enabled) colors.primary else colors.outline
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (db == 0f) "0" else "%+.1f".format(db).removeSuffix(".0"),
            style = MaterialTheme.typography.labelSmall, color = if (db == 0f) colors.onSurfaceVariant else accent,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .width(36.dp)
                .height(170.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(onDoubleTap = { change(0f) })
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    var start = 0f
                    var travelled = 0f
                    detectVerticalDragGestures(
                        onDragStart = { start = current; travelled = 0f },
                        onVerticalDrag = { ch, dy ->
                            ch.consume()
                            travelled += dy
                            val perDb = size.height / (2 * EQ_MAX_DB)
                            val v = (start - travelled / perDb).coerceIn(-EQ_MAX_DB, EQ_MAX_DB)
                            change((v * 2).roundToInt() / 2f)
                        },
                    )
                },
        ) {
            Canvas(Modifier.matchParentSize()) {
                val cx = size.width / 2
                val top = 10.dp.toPx()
                val bottom = size.height - 10.dp.toPx()
                fun y(v: Float) = bottom - (v + EQ_MAX_DB) / (2 * EQ_MAX_DB) * (bottom - top)
                // track and centre mark
                drawRoundRect(colors.surfaceContainerHighest, Offset(cx - 2.dp.toPx(), top), Size(4.dp.toPx(), bottom - top), CornerRadius(2.dp.toPx()))
                drawLine(colors.outline, Offset(cx - 9.dp.toPx(), y(0f)), Offset(cx + 9.dp.toPx(), y(0f)), 1.5f)
                // filled part from 0 to the value
                val yv = y(db)
                drawLine(accent, Offset(cx, y(0f)), Offset(cx, yv), 4.dp.toPx(), cap = StrokeCap.Round)
                // fader cap
                drawRoundRect(colors.surfaceContainerHigh, Offset(cx - 13.dp.toPx(), yv - 7.dp.toPx()), Size(26.dp.toPx(), 14.dp.toPx()), CornerRadius(4.dp.toPx()))
                drawRoundRect(accent, Offset(cx - 13.dp.toPx(), yv - 7.dp.toPx()), Size(26.dp.toPx(), 14.dp.toPx()), CornerRadius(4.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                drawLine(accent, Offset(cx - 7.dp.toPx(), yv), Offset(cx + 7.dp.toPx(), yv), 1.5.dp.toPx())
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            if (freq >= 1000) "${(freq / 1000).roundToInt()}k" else "${freq.roundToInt()}",
            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
        )
    }
}

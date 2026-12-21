package com.personal.tunog.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils

private val presets = listOf(
    0xFFE8A33D, 0xFFFF7043, 0xFFE53935, 0xFFD81B60, 0xFFAB47BC, 0xFF7E57C2,
    0xFF5C6BC0, 0xFF1E88E5, 0xFF00ACC1, 0xFF26A69A, 0xFF43A047, 0xFF7CB342,
    0xFFC0CA33, 0xFFFDD835, 0xFF8D6E63, 0xFF78909C, 0xFF7CFF4F, 0xFFFF80AB,
).map { it.toInt() }

/** A settings row: a colour swatch that opens the picker, and "Style's own" to undo. */
@Composable
fun ColorSetting(label: String, hint: String, value: Int?, onChange: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(if (value == null) "$hint · style's own" else hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (value != null) TextButton(onClick = { onChange(null) }) { Text("Reset") }
        Swatch(value?.let { Color(it) }, selected = false, size = 36) { open = true }
    }
    if (open) ColorPickerDialog(label, value, onDismiss = { open = false }) { onChange(it); open = false }
}

@Composable
private fun Swatch(c: Color?, selected: Boolean, size: Int = 40, onClick: () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
    Box(
        Modifier.size(size.dp).clip(CircleShape)
            .background(c ?: Color.Transparent)
            .then(if (c == null) Modifier.background(Brush.sweepGradient(listOf(Color(0xFFE8A33D), Color(0xFF5CC8F5), Color(0xFFFF8A4C), Color(0xFF7CFF4F), Color(0xFFE8A33D)))) else Modifier)
            .border(if (selected) 3.dp else 1.dp, ring, CircleShape)
            .clickable(onClick = onClick),
    )
}

/** Pick a colour from the swatches, or fine-tune its hue, colourfulness and brightness. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerDialog(title: String, initial: Int?, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val start = FloatArray(3).also { ColorUtils.colorToHSL(initial ?: presets.first(), it) }
    var h by remember { mutableFloatStateOf(start[0]) }
    var s by remember { mutableFloatStateOf(start[1]) }
    var l by remember { mutableFloatStateOf(start[2]) }
    val color = Color(ColorUtils.HSLToColor(floatArrayOf(h, s, l)))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(color))
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { argb ->
                        Swatch(Color(argb), selected = color.toArgb() == argb) {
                            val hsl = FloatArray(3).also { ColorUtils.colorToHSL(argb, it) }
                            h = hsl[0]; s = hsl[1]; l = hsl[2]
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Hue", style = MaterialTheme.typography.labelMedium)
                Box {
                    Canvas(Modifier.fillMaxWidth().height(10.dp).padding(horizontal = 10.dp).align(Alignment.Center)) {
                        drawRoundRect(Brush.horizontalGradient((0..6).map { Color(ColorUtils.HSLToColor(floatArrayOf(it * 60f, 0.8f, 0.5f))) }),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()))
                    }
                    Slider(h, { h = it }, valueRange = 0f..359f)
                }
                Text("Colourful", style = MaterialTheme.typography.labelMedium)
                Slider(s, { s = it }, valueRange = 0f..1f)
                Text("Brightness", style = MaterialTheme.typography.labelMedium)
                Slider(l, { l = it }, valueRange = 0.15f..0.85f)
            }
        },
        confirmButton = { TextButton(onClick = { onPick(color.toArgb()) }) { Text("Use") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}


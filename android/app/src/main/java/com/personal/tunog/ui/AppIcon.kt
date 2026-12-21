package com.personal.tunog.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.personal.tunog.R

/** The launcher icons you can pick, each a launcher entry in the manifest. */
enum class AppIcon(val alias: String, val label: String, val bg: Long, val fg: Int) {
    // bg matches each launcher icon's background colour (res/drawable/icon_*_bg.xml)
    Vinyl("IconVinyl", "Vinyl", 0xFF3B2A20, R.drawable.icon_vinyl_fg),
    Cd("IconCd", "CD", 0xFF0D1A2B, R.drawable.icon_cd_fg),
    Tape("IconTape", "Tape", 0xFF3A2347, R.drawable.icon_tape_fg),
    Retro("IconRetro", "Desktop", 0xFF0E4D57, R.drawable.icon_retro_fg),
    Phoenix("IconPhoenix", "Phoenix", 0xFF1A0F0A, R.drawable.icon_phoenix_fg);

    fun component(ctx: Context) = ComponentName(ctx.packageName, "${ctx.packageName}.$alias")

    companion object {
        fun current(ctx: Context): AppIcon = entries.firstOrNull {
            when (ctx.packageManager.getComponentEnabledSetting(it.component(ctx))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> it == Vinyl // as declared in the manifest
                else -> false
            }
        } ?: Vinyl

        /** Switches the launcher icon: the new one on first, so there's always one. */
        fun set(ctx: Context, icon: AppIcon) {
            val pm = ctx.packageManager
            pm.setComponentEnabledSetting(icon.component(ctx), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            entries.filter { it != icon }.forEach {
                pm.setComponentEnabledSetting(it.component(ctx), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
        }
    }
}

/** Settings row: the five icons; tap one to use it on the home screen. */
@Composable
fun AppIconPicker() {
    val ctx = LocalContext.current
    var current by remember { mutableStateOf(AppIcon.current(ctx)) }
    Column {
        Text("App icon", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            AppIcon.entries.forEach { icon ->
                val selected = icon == current
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { if (!selected) { AppIcon.set(ctx, icon); current = icon } },
                ) {
                    Box(
                        Modifier.size(54.dp).clip(RoundedCornerShape(16.dp))
                            .background(androidx.compose.ui.graphics.Color(icon.bg))
                            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                    ) {
                        // the foreground is drawn for a 108 dp canvas; show its middle
                        Image(painterResource(icon.fg), icon.label, Modifier.size(54.dp))
                    }
                    Text(icon.label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Text(
            "Your launcher may take a moment to update, and a shortcut you placed on the home screen may need adding again.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

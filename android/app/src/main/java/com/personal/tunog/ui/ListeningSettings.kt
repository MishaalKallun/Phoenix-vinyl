package com.personal.tunog.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.tunog.app
import kotlinx.coroutines.launch

/** Settings › Listening: scrobbling to ListenBrainz, and resuming when headphones go in. */
@Composable
fun ListeningSection() {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    val status by app.scrobbler.status.collectAsStateWithLifecycle()
    var token by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val clear = ListItemDefaults.colors(containerColor = Color.Transparent)

    Column(Modifier.fillMaxWidth()) {
        if (status.user != null) {
            ListItem(
                headlineContent = { Text("ListenBrainz: ${status.user}") },
                supportingContent = {
                    Text(
                        buildString {
                            append("Every song you hear for 30 seconds is sent to your ListenBrainz profile.")
                            if (status.sent > 0) append(" ${status.sent} sent this session.")
                            if (status.waiting > 0) append(" ${status.waiting} waiting for the internet.")
                            status.error?.let { append(" Last try: $it") }
                        }
                    )
                },
                colors = clear,
            )
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (status.waiting > 0) OutlinedButton(onClick = { app.scrobbler.flush() }) { Text("Send now") }
                TextButton(onClick = { app.scrobbler.disconnect() }) { Text("Disconnect") }
            }
        } else {
            Text(
                "Keep a record of what you listen to on ListenBrainz (free, open). Paste your user token from your ListenBrainz settings page.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            OutlinedTextField(
                token, { token = it; problem = null },
                label = { Text("ListenBrainz user token") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                isError = problem != null,
                supportingText = problem?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        checking = true
                        scope.launch {
                            app.scrobbler.connect(token).onSuccess { token = "" }.onFailure { problem = it.message ?: "Couldn't reach ListenBrainz" }
                            checking = false
                        }
                    },
                    enabled = token.isNotBlank() && !checking,
                ) { Text(if (checking) "Checking…" else "Connect") }
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://listenbrainz.org/settings/"))) }
                }) { Text("Get my token") }
            }
        }

        var resume by remember { mutableStateOf(app.prefs.resumeOnConnect) }
        ListItem(
            headlineContent = { Text("Resume when headphones connect") },
            supportingContent = {
                Text("Unplugging pauses the music; plugging headphones back in (or a Bluetooth headset connecting) within an hour carries on where you were.")
            },
            trailingContent = { Switch(resume, { resume = it; app.prefs.resumeOnConnect = it }) },
            colors = clear,
        )
        var lockArt by remember { mutableStateOf(app.prefs.styledLockArt) }
        ListItem(
            headlineContent = { Text("Styled lock-screen picture") },
            supportingContent = {
                Text("The lock screen and notification show the cover set into your player style — on a record, a disc, a tape… Takes effect from the next song.")
            },
            trailingContent = { Switch(lockArt, { lockArt = it; app.prefs.styledLockArt = it }) },
            colors = clear,
        )
        Text(
            "Player buttons: press ⏭ / ⏮ to skip, hold them to fast-forward or rewind — works with the screen off too.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

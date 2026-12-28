package com.personal.tunog.ui

import androidx.compose.material.icons.rounded.GraphicEq

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.tunog.TunogApp
import com.personal.tunog.app
import com.personal.tunog.drive.DriveAuth
import com.personal.tunog.drive.DriveClient
import com.personal.tunog.drive.DriveFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.ui.draw.clip
import com.personal.tunog.ui.theme.PlayerStyle
import com.personal.tunog.ui.theme.ThemeMode

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val app = ctx.app
    val scope = rememberCoroutineScope()
    val connected by app.driveAuth.connected.collectAsStateWithLifecycle()
    val status by app.library.status.collectAsStateWithLifecycle()
    val tracks by app.library.tracks.collectAsStateWithLifecycle()
    val hiby by app.hiby.status.collectAsStateWithLifecycle()

    val signIn by app.driveAuth.signIn.collectAsStateWithLifecycle()
    var showPicker by remember { mutableStateOf(false) }
    var rootName by remember { mutableStateOf(app.prefs.rootFolderName) }
    var cacheGb by remember { mutableIntStateOf(app.prefs.cacheLimitGb) }
    var cacheUsed by remember { mutableLongStateOf(-1L) }

    val ytConnected by app.ytAuth.connected.collectAsStateWithLifecycle()
    val pins by app.offline.pins.collectAsStateWithLifecycle()
    var pinnedUsed by remember { mutableLongStateOf(-1L) }

    LaunchedEffect(Unit) {
        cacheUsed = withContext(Dispatchers.IO) { app.mediaCache.cacheSpace }
    }
    LaunchedEffect(pins.size, pins.values.count { it.done }) {
        pinnedUsed = withContext(Dispatchers.IO) { app.offline.cache.cacheSpace }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        // Everything you sign in to or pick music from, together
        Section("Music sources")
        Sub("Google Drive", first = true)
        if (!connected) {
            Text("Stream your music from a folder in your Google Drive.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { app.driveAuth.startSignIn() },
                enabled = app.driveAuth.isConfigured,
            ) { Text(if (signIn is DriveAuth.SignIn.Waiting) "Open sign-in again" else "Connect Google Drive") }
            if (signIn is DriveAuth.SignIn.Waiting) {
                Text(
                    "Finish signing in in the browser, then come back here.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (!app.driveAuth.isConfigured) {
                Text("This build has no Google client ID (google.clientId in local.properties).", color = MaterialTheme.colorScheme.error)
            }
        } else {
            StatusRow("Connected", true)
            Text("Music folder: ${rootName ?: "not chosen"}", modifier = Modifier.padding(vertical = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showPicker = true }) { Text("Choose folder") }
                OutlinedButton(
                    onClick = { app.library.rescan() },
                    enabled = rootName != null && !status.scanning,
                ) { Text("Rescan") }
            }
            Spacer(Modifier.height(6.dp))
            val driveSongs = tracks.count { !com.personal.tunog.library.LocalLibrary.isLocal(it.id) }
            Text(
                when {
                    status.scanning -> "Scanning… ${status.foldersScanned} folders, ${status.filesFound} songs"
                    status.enriching -> "${songs(driveSongs)} · reading tags ${status.enriched}/${status.toEnrich}"
                    else -> "${songs(driveSongs)} in library"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            status.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { app.driveAuth.disconnect() }) { Text("Disconnect") }
        }
        (signIn as? DriveAuth.SignIn.Failed)?.let {
            SelectionContainer { Text(it.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }

        Sub("On this device")
        LocalFolderSettings()

        Sub("YouTube")
        if (ytConnected) {
            StatusRow("Signed in (read-only access to playlists)", true)
            TextButton(onClick = { app.ytAuth.disconnect() }) { Text("Sign out of YouTube") }
        } else {
            Text("Play your own YouTube playlists and likes.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { app.ytAuth.startSignIn() }, modifier = Modifier.padding(top = 6.dp)) { Text("Sign in to YouTube") }
        }

        LookSection()

        Section("Sound")
        run {
            val eqState by app.eq.state.collectAsStateWithLifecycle()
            var showEq by remember { mutableStateOf(false) }
            androidx.compose.material3.ListItem(
                headlineContent = { Text("Equalizer") },
                supportingContent = {
                    Text(
                        when {
                            !eqState.enabled -> "Off — music plays exactly as recorded"
                            eqState.working.isFlat -> "On, flat — nothing is changed"
                            else -> "On · " + (eqState.selected?.name ?: "Custom") + (if (eqState.dirty) " (edited)" else "")
                        }
                    )
                },
                leadingContent = { Icon(androidx.compose.material.icons.Icons.Rounded.GraphicEq, null) },
                trailingContent = { androidx.compose.material3.Switch(checked = eqState.enabled, onCheckedChange = app.eq::setEnabled) },
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                modifier = Modifier.clickable { showEq = true },
            )
            if (showEq) EqualizerSheet { showEq = false }
            androidx.compose.material3.ListItem(
                headlineContent = { Text("Volume levelling") },
                supportingContent = {
                    Text(
                        "Evens out loud and quiet songs. Uses ReplayGain tags when a song has them; otherwise " +
                            "it learns each song's loudness the first time you play it (${app.eq.loudness.count()} learned so far). " +
                            "Not bit-perfect while it adjusts a song."
                    )
                },
                trailingContent = { androidx.compose.material3.Switch(checked = eqState.levelling, onCheckedChange = app.eq::setLevelling) },
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
            androidx.compose.material3.ListItem(
                headlineContent = { Text("Headphone crossfeed") },
                supportingContent = {
                    Text("Blends a little of each side into the other, like listening on speakers. Easier on old hard-panned stereo. Not bit-perfect while on.")
                },
                trailingContent = { androidx.compose.material3.Switch(checked = eqState.crossfeed, onCheckedChange = app.eq::setCrossfeed) },
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
            var fade by remember { mutableStateOf(app.prefs.fadeTransitions) }
            androidx.compose.material3.ListItem(
                headlineContent = { Text("Fade between songs") },
                supportingContent = {
                    Text("Each song fades out over its last 4 seconds and the next fades in, like a radio DJ. Leave off for albums that flow without gaps.")
                },
                trailingContent = { androidx.compose.material3.Switch(checked = fade, onCheckedChange = { fade = it; app.prefs.fadeTransitions = it }) },
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
            Text(
                "The sleep timer always fades out over its last 30 seconds. Swipe the record, disc or tape left or right to skip.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        Section("Driving")
        val vehicle by app.vehicle.collectAsStateWithLifecycle()
        androidx.compose.material3.ListItem(
            headlineContent = { Text("Driving mode") },
            supportingContent = {
                Text("For the road, with the phone on a stand: big controls, swipes for songs and volume, a GPS minimap, and voice commands through your headset or the phone (hold the screen for 2 seconds).")
            },
            leadingContent = { androidx.compose.material3.Icon(vehicle.icon, null) },
            modifier = Modifier.clickable { app.riding.value = true },
            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        )
        Sub("Your vehicle", first = true)
        com.personal.tunog.riding.Vehicle.entries.forEach { v ->
            androidx.compose.material3.ListItem(
                headlineContent = { Text(v.title) },
                supportingContent = { Text(v.about) },
                leadingContent = { androidx.compose.material3.RadioButton(selected = vehicle == v, onClick = null) },
                modifier = Modifier.clickable { app.setVehicle(v) },
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
        }
        Text(
            "Directions keep to the roads your vehicle is allowed on. A change counts from the next route.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Section("Listening")
        ListeningSection()

        Section("Storage")
        Sub("Download cache", first = true)
        Text(
            if (cacheUsed < 0) "Used: …" else "Used: ${gb(cacheUsed)} of $cacheGb GB",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            listOf(4, 8, 16, 32).forEach { size ->
                FilterChip(
                    selected = cacheGb == size,
                    onClick = { cacheGb = size; app.prefs.cacheLimitGb = size },
                    label = { Text("$size GB") },
                )
            }
        }
        Text(
            "Songs you play are kept on the player so they start instantly and work offline. A new limit applies the next time the app starts.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Sub("Saved offline")
        val done = pins.values.count { it.done }
        Text(
            "$done song${if (done == 1) "" else "s"}" + (if (pinnedUsed >= 0) " · ${gb(pinnedUsed)}" else "") +
                (pins.size - done).let { if (it > 0) " · $it still downloading" else "" },
        )
        run {
            val auto by app.autoOffline.enabled.collectAsStateWithLifecycle()
            androidx.compose.material3.ListItem(
                headlineContent = { Text("Keep liked songs offline") },
                supportingContent = {
                    Text("Songs you ♥ are saved automatically whenever the player is on Wi-Fi and charging. Unliking removes the copy this made.")
                },
                trailingContent = { androidx.compose.material3.Switch(checked = auto, onCheckedChange = app.autoOffline::setEnabled) },
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
        }
        Text(
            "Albums, playlists and songs you save with the download button. They aren't counted in the cache limit and are never cleared automatically. " +
                "Manage them in Library › Playlists › Saved offline.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Section("Damaged files")
        DamagedFilesSection()

        Section("Library care & backup")
        MaintenanceSection()

        Section("Bit-perfect (HiBy direct output)")
        if (!hiby.isHiby) {
            Text("This isn't a HiBy device, so HiBy's direct output isn't available. Playback uses Android's normal audio path.")
        } else {
            StatusRow("Permission to manage HiBy's direct list", hiby.canWrite)
            StatusRow("Phoenix Vinyl is on the direct list", hiby.listed)
            if (!hiby.canWrite) {
                Text("One-time setup from a computer with the player connected:", style = MaterialTheme.typography.bodySmall)
                SelectionContainer {
                    Text(
                        "adb shell pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { app.hiby.ensure() }) { Text("Check again") }
            Text(
                "With headphones on the 3.5 mm or 4.4 mm output, music plays at its original sample rate without Android's resampler. " +
                    "Use the player's hardware volume; the app applies no digital volume. Keep the Equalizer off for bit-perfect playback.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        Section("Updates")
        val update by com.personal.tunog.update.Updater.state.collectAsStateWithLifecycle()
        val updScope = androidx.compose.runtime.rememberCoroutineScope()
        Text("Phoenix Vinyl build ${com.personal.tunog.update.Updater.current}")
        Text(
            update.message ?: "Checks GitHub for a newer build every few hours. It downloads in the background and installs when the app is closed and nothing is playing.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            OutlinedButton(enabled = !update.checking, onClick = { updScope.launch { com.personal.tunog.update.Updater.check(ctx, force = true) } }) {
                Text(if (update.checking) "Checking…" else "Check now")
            }
            if (update.ready != null) androidx.compose.material3.Button(onClick = { com.personal.tunog.update.Updater.install(ctx) }) {
                Text("Install build ${update.ready} now")
            }
        }
    }

    if (showPicker) {
        FolderPicker(app.drive, onDismiss = { showPicker = false }) { id, name ->
            showPicker = false
            app.prefs.rootFolderId = id
            app.prefs.rootFolderName = name
            rootName = name
            app.library.rescan()
        }
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(20.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    HorizontalDivider(Modifier.padding(top = 4.dp, bottom = 8.dp))
}

/** A heading inside a section (e.g. "Google Drive" under "Music sources"). */
@Composable
private fun Sub(title: String, first: Boolean = false) {
    if (!first) Spacer(Modifier.height(14.dp))
    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 4.dp))
}

/** Picks a music folder on the device with Android's own folder picker. */
@Composable
private fun LocalFolderSettings() {
    val app = LocalContext.current.app
    val local = app.library.local
    val songs by local.tracks.collectAsStateWithLifecycle()
    val st by local.status.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf(local.folderName) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> if (uri != null) { local.choose(uri); name = local.folderName } }
    if (name == null) {
        Text("Play music stored on this phone or player too, next to your Drive library.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { pick.launch(null) }, modifier = Modifier.padding(top = 6.dp)) { Text("Choose a folder") }
    } else {
        Text("Folder: $name", modifier = Modifier.padding(vertical = 4.dp))
        Text(
            when {
                st.scanning -> "Looking for songs… ${st.found} found"
                st.toRead > 0 -> "${songs(songs.size)} · reading tags ${st.reading}/${st.toRead}"
                else -> "${songs(songs.size)} from this folder"
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        st.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            OutlinedButton(onClick = { pick.launch(null) }) { Text("Change") }
            OutlinedButton(onClick = { local.rescan() }, enabled = !st.scanning) { Text("Rescan") }
            TextButton(onClick = { local.remove(); name = null }) { Text("Remove") }
        }
        Text(
            "These songs play straight from the device, so they don't use the download cache. Removing the folder only takes them out of the library; the files stay.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun StatusRow(label: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Icon(
            if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
            contentDescription = null,
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun FolderPicker(drive: DriveClient, onDismiss: () -> Unit, onPick: (String, String) -> Unit) {
    val stack = remember { mutableStateListOf("root" to "My Drive") }
    var folders by remember { mutableStateOf<List<DriveFile>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val current = stack.last()

    LaunchedEffect(current) {
        folders = null
        error = null
        try {
            folders = withContext(Dispatchers.IO) { drive.listChildren(current.first).filter { it.isFolder } }
        } catch (e: Exception) {
            error = e.message ?: e.toString()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stack.joinToString(" / ") { it.second }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Box(Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 420.dp)) {
                val list = folders
                when {
                    error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
                    list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    else -> LazyColumn {
                        if (stack.size > 1) item {
                            ListItem(
                                headlineContent = { Text("Back") },
                                leadingContent = { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) },
                                modifier = Modifier.clickable { stack.removeAt(stack.lastIndex) },
                            )
                        }
                        items(list, key = { it.id }) { f ->
                            ListItem(
                                headlineContent = { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingContent = { Icon(Icons.Rounded.Folder, null) },
                                modifier = Modifier.clickable { stack.add(f.id to f.name) },
                            )
                        }
                        if (list.isEmpty()) item { Text("No subfolders", modifier = Modifier.padding(8.dp)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(current.first, current.second) }) { Text("Use this folder") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun gb(bytes: Long): String = String.format(Locale.ROOT, "%.1f GB", bytes / TunogApp.GB.toDouble())

@Composable
private fun LookSection() {
    val app = LocalContext.current.app
    val look by app.look.collectAsStateWithLifecycle()
    val orientation by app.orientation.collectAsStateWithLifecycle()

    Section("Look")
    // two styles per row, so the names fit
    PlayerStyle.entries.chunked(2).forEach { pair ->
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        pair.forEach { s ->
            val selected = look.style == s
            val border by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, label = "styleBorder",
            )
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .border(if (selected) 2.dp else 1.dp, border, RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { app.setLook(look.copy(style = s)) }
                    .padding(vertical = 12.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.height(56.dp), contentAlignment = Alignment.Center) {
                    SpinningMedium(null, spinning = selected, height = 52.dp, style = s)
                }
                Spacer(Modifier.height(8.dp))
                Text(s.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
        if (pair.size == 1) Spacer(Modifier.weight(1f)) // odd one out keeps its half width
    }
    }
    Text(
        look.style.blurb,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
    )
    Spacer(Modifier.height(10.dp))
    Text("Brightness", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeMode.entries.forEach { m ->
            FilterChip(
                selected = look.mode == m,
                onClick = { app.setLook(look.copy(mode = m)) },
                label = { Text(when (m) { ThemeMode.System -> "Follow system"; ThemeMode.Dark -> "Dark"; ThemeMode.Light -> "Light" }) },
            )
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Colors from album art", style = MaterialTheme.typography.bodyLarge)
            Text("The accent color follows the cover of the song that's playing.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = look.artColors, onCheckedChange = { app.setLook(look.copy(artColors = it)) })
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Cleaner look", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Quieter tabs, the album cover above the rack, no hint lines, tidier YouTube titles, and a narrower font in the CD style.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = look.clean, onCheckedChange = { app.setLook(look.copy(clean = it)) })
    }
    Text("Font", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
    // each chip is written in its own font, so you can see it before picking
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().then(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())),
    ) {
        com.personal.tunog.ui.theme.AppFont.entries.forEach { f ->
            FilterChip(
                selected = look.font == f,
                onClick = { app.setLook(look.copy(font = f)) },
                label = { Text(f.label, fontFamily = f.family) },
            )
        }
    }
    Text(
        if (look.font == com.personal.tunog.ui.theme.AppFont.Style) "Each player style uses its own font for titles."
        else "Used for all text. The player's displays (LCD, labels) keep their own.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp),
    )
    ColorSetting("Main color", "Tints backgrounds and panels", look.mainColor) { app.setLook(look.copy(mainColor = it)) }
    ColorSetting(
        "Accent color",
        if (look.accentColor != null) "Buttons and highlights (overrides album-art colors)" else "Buttons and highlights",
        look.accentColor,
    ) { app.setLook(look.copy(accentColor = it)) }
    AppIconPicker()
    val romajiOn by app.showRomaji.collectAsStateWithLifecycle()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Romaji for Japanese titles", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Shows the reading under Japanese song titles. Search finds them by romaji either way.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = romajiOn, onCheckedChange = app::setShowRomaji)
    }
    Text("Screen rotation", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("System" to "Follow system", "Portrait" to "Portrait", "Landscape" to "Landscape").forEach { (k, label) ->
            FilterChip(selected = orientation == k, onClick = { app.setOrientation(k) }, label = { Text(label) })
        }
    }
}
package com.personal.tunog.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.Player
import com.personal.tunog.app
import com.personal.tunog.library.EXTRA_BITS
import com.personal.tunog.library.EXTRA_FORMAT
import com.personal.tunog.library.EXTRA_RATE
import com.personal.tunog.library.durationLabel
import com.personal.tunog.library.qualityLabel
import kotlinx.coroutines.delay
import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.foundation.shape.RoundedCornerShape as Rounded
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.media3.common.MediaItem
import com.personal.tunog.lyrics.Lyrics
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.personal.tunog.playback.SleepTimer

@Composable
fun NowPlayingSheet(p: PlayerUi, onImmersion: () -> Unit, onVideoFullscreen: () -> Unit, onDismiss: () -> Unit) {
    val app = LocalContext.current.app
    val hiby by app.hiby.status.collectAsStateWithLifecycle()
    val sleepAt by app.sleepTimer.endsAt.collectAsStateWithLifecycle()
    val sleepEndOfSong by app.sleepTimer.endOfSong.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showSleep by remember { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showEq by remember { mutableStateOf(false) }
    var showPlayback by remember { mutableStateOf(false) }
    val eqState by app.eq.state.collectAsStateWithLifecycle()
    val ab by app.abLoop.state.collectAsStateWithLifecycle()
    val output by app.output.output.collectAsStateWithLifecycle()
    val askBluetooth = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { app.output.permissionChanged() }
    val md = p.item?.mediaMetadata ?: return
    val c = p.controller

    var position by remember { mutableLongStateOf(c.currentPosition) }
    var duration by remember { mutableLongStateOf(c.duration) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    var params by remember { mutableStateOf(c.playbackParameters) }

    LaunchedEffect(c) {
        while (true) {
            if (!dragging) position = c.currentPosition
            duration = c.duration
            params = c.playbackParameters
            // the Bluetooth codec can change while connected; check every few seconds
            if (System.currentTimeMillis() / 500 % 6 == 0L) app.output.refresh()
            // the clock is only shown for the sleep timer; ticking it otherwise redrew the sheet for nothing
            if (sleepAt != null) now = System.currentTimeMillis()
            delay(if (showLyrics) 200 else 500)
        }
    }

    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val item = p.item
    val extras = md.extras
    val info = NowInfo(
        title = p.titleText, artist = p.subtitleText,
        positionMs = position, durationMs = if (duration > 0) duration else 0L,
        track = p.currentIndex + 1, tracks = p.queue.size,
        quality = if (p.isRadio) "Internet radio" else qualityLabel(
            extras?.getString(EXTRA_FORMAT) ?: "", extras?.getInt(EXTRA_BITS) ?: 0, extras?.getInt(EXTRA_RATE) ?: 0,
        ),
    )

    // the lyrics take exactly the cover's place, so the sheet keeps its size when they open
    val density = androidx.compose.ui.platform.LocalDensity.current
    var artHeight by remember { mutableStateOf(0) }
    val centerpiece: @Composable (Modifier) -> Unit = { mod ->
        if (p.videoOn && !showLyrics) {
            // the music video takes the record's place
            VideoPanel(p, onFullscreen = onVideoFullscreen, modifier = mod.swipeToSkip(onNext = { c.seekToNext() }, onPrevious = { c.seekToPrevious() }))
        } else if (showLyrics && !p.isRadio && item != null) {
            LyricsView(
                item, position, if (duration > 0) duration else 0L, onSeek = { c.seekTo(it); position = it },
                modifier = if (artHeight > 0) mod.height(with(density) { artHeight.toDp() }) else mod.aspectRatio(1f / 0.74f),
            )
        } else {
            // A new song slides in from the side it lies on, the next from the right and the one
            // before from the left; the old one slides out the other way, with its own cover.
            AnimatedContent(
                targetState = ArtShown(item?.mediaId, md.artworkUri, p.playOrder.indexOf(p.currentIndex)),
                contentKey = { it.id },
                transitionSpec = {
                    val side = if (cameBack(initialState.place, targetState.place, p.playOrder.size)) -1 else 1
                    (slideInHorizontally(tween(420)) { side * it / 2 } + fadeIn(tween(420))) togetherWith
                        (slideOutHorizontally(tween(320)) { -side * it / 3 } + fadeOut(tween(260)))
                },
                label = "art",
                modifier = mod.swipeToSkip(onNext = { c.seekToNext() }, onPrevious = { c.seekToPrevious() })
                    .onSizeChanged { if (it.height > 0) artHeight = it.height },
            ) { shown ->
                PlayerArt(shown.art, p.isPlaying, info, Modifier.fillMaxWidth())
            }
        }
    }

    val titles: @Composable () -> Unit = {
        AnimatedContent(targetState = p.titleText to p.subtitleText, transitionSpec = {
            (fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 3 }) togetherWith fadeOut(tween(200))
        }, label = "titles") { (title, subtitle) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                rememberRomaji(title)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
                Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, textAlign = TextAlign.Center)
                if (!p.isRadio) md.albumTitle?.let {
                    Text(it.toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    val controls: @Composable () -> Unit = {
        Spacer(Modifier.height(12.dp))
        val format = extras?.getString(EXTRA_FORMAT) ?: ""
        val quality = if (p.isRadio) "Internet radio" else qualityLabel(format, extras?.getInt(EXTRA_BITS) ?: 0, extras?.getInt(EXTRA_RATE) ?: 0)
        val eqOn = eqState.enabled && !eqState.working.isFlat
        // Direct means bit-perfect here, which the EQ isn't
        val reshaped = params.speed != 1f || params.pitch != 1f
        // HiBy's direct path only covers the built-in output; Bluetooth and USB go through the mixer
        val builtIn = output is com.personal.tunog.playback.Output.BuiltIn
        val direct = !p.isRadio && hiby.listed && !eqOn && !eqState.crossfeed && !reshaped && builtIn
        val looping = ab.active && ab.mediaId == item?.mediaId
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormatBadge(quality)
            if (direct) FormatBadge("Direct", highlight = true)
            if (eqOn) FormatBadge("EQ · " + (eqState.selected?.name ?: "Custom"), highlight = true)
        }
        when (val o = output) {
            is com.personal.tunog.playback.Output.Bluetooth -> {
                Spacer(Modifier.height(6.dp))
                if (o.canReadCodec) FormatBadge(o.label)
                else Box(Modifier.clickable { askBluetooth.launch(android.Manifest.permission.BLUETOOTH_CONNECT) }) {
                    FormatBadge("Bluetooth · tap to show codec")
                }
            }
            is com.personal.tunog.playback.Output.Usb -> { Spacer(Modifier.height(6.dp)); FormatBadge("USB · " + o.name) }
            else -> {}
        }
        if (reshaped || looping || eqState.crossfeed) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.clickable { showPlayback = true }) {
                if (params.speed != 1f) FormatBadge("${params.speed}×", highlight = true)
                semitones(params.pitch).takeIf { it != 0 }?.let { FormatBadge("Key %+d".format(it), highlight = true) }
                if (looping) FormatBadge("A–B " + durationLabel(ab.a) + "–" + durationLabel(ab.b), highlight = true)
                if (eqState.crossfeed) FormatBadge("Crossfeed", highlight = true)
            }
        }
        // YouTube songs: switch the music video on or off
        if (item?.mediaId?.startsWith("yt:") == true) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.FilterChip(
                    selected = !p.videoOn, onClick = { if (p.videoOn) p.setVideo(false) },
                    label = { Text("♪ Audio") },
                )
                androidx.compose.material3.FilterChip(
                    selected = p.videoOn, onClick = { if (!p.videoOn) p.setVideo(true) },
                    label = { Text("▶ Video") },
                )
            }
        }
        p.error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }

        val live = p.isRadio || duration == C.TIME_UNSET || duration <= 0
        if (!live) {
            Spacer(Modifier.height(12.dp))
            Slider(
                value = if (dragging) dragValue else (position.toFloat() / duration).coerceIn(0f, 1f),
                onValueChange = { dragging = true; dragValue = it },
                onValueChangeFinished = {
                    c.seekTo((dragValue * duration).toLong())
                    position = (dragValue * duration).toLong()
                    dragging = false
                },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(durationLabel(if (dragging) (dragValue * duration).toLong() else position), style = MaterialTheme.typography.labelMedium)
                Text(durationLabel(duration), style = MaterialTheme.typography.labelMedium)
            }
        } else {
            Spacer(Modifier.height(24.dp))
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val off = MaterialTheme.colorScheme.onSurfaceVariant
            val on = MaterialTheme.colorScheme.primary
            IconButton(onClick = { c.shuffleModeEnabled = !c.shuffleModeEnabled }, enabled = !p.isRadio) {
                Icon(Icons.Rounded.Shuffle, "Shuffle", tint = if (p.shuffle) on else off)
            }
            IconButton(onClick = { c.seekToPrevious() }) { Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(36.dp)) }
            PlayPauseButton(p.isPlaying) { p.toggle() }
            IconButton(onClick = { c.seekToNext() }) { Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(36.dp)) }
            IconButton(onClick = { p.cycleRepeat() }, enabled = !p.isRadio) {
                Icon(
                    if (p.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    "Repeat",
                    tint = if (p.repeat == Player.REPEAT_MODE_OFF) off else on,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        val sleepActive = sleepAt != null || sleepEndOfSong
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { showQueue = true }) {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Queue", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { showEq = true }) {
                Icon(
                    Icons.Rounded.GraphicEq, "Equalizer",
                    tint = if (eqState.enabled && !eqState.working.isFlat) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { showLyrics = !showLyrics }, enabled = !p.isRadio) {
                Icon(
                    Icons.Rounded.FormatQuote, "Lyrics",
                    tint = if (showLyrics) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { showPlayback = true }) {
                Icon(
                    Icons.Rounded.Speed, "Playback options",
                    tint = if (reshaped || looping || eqState.crossfeed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { showSleep = true }) {
                Icon(
                    Icons.Rounded.Bedtime, "Sleep timer",
                    tint = if (sleepActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // only the time left while it runs, so the row fits beside the other buttons
                if (sleepActive) {
                    Spacer(Modifier.size(6.dp))
                    Text(
                        if (sleepAt != null) durationLabel((sleepAt!! - now).coerceAtLeast(0)) else "End",
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (!p.isRadio) {
                LikeButton(p.item)
                MoreMenu(items = { listOfNotNull(p.item) })
            } else Spacer(Modifier.size(48.dp))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        sheetMaxWidth = Dp.Unspecified,
        dragHandle = null,
    ) {
        HideStatusBarHere()
        // In landscape the navigation bar sits at the side: keep the controls out from under it.
        Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))) {
            // The cover, soft and faint, glows behind everything. Decoded tiny and stretched rather
            // than blurred: a live blur is redone every frame the sheet redraws, which a slow GPU feels.
            val ctx = LocalContext.current
            val glow = remember(md.artworkUri) { ImageRequest.Builder(ctx).data(md.artworkUri).size(24).memoryCachePolicy(coil.request.CachePolicy.READ_ONLY).build() }
            AsyncImage(
                model = glow,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                alpha = 0.28f,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.surfaceContainerLow))
                )
            )
            if (!landscape) BottomSheetDefaults.DragHandle(Modifier.align(Alignment.TopCenter))
            if (landscape) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        centerpiece(Modifier.fillMaxWidth())
                    }
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        titles()
                        controls()
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 44.dp, bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    centerpiece(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(24.dp))
                    titles()
                    controls()
                }
            }
            IconButton(
                onClick = onImmersion,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = if (landscape) 4.dp else 6.dp, end = 8.dp),
            ) {
                Icon(Icons.Rounded.Fullscreen, "Immersion mode", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(
                onClick = { app.riding.value = true; onDismiss() },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = if (landscape) 4.dp else 6.dp, end = 56.dp),
            ) {
                Icon(app.vehicle.collectAsStateWithLifecycle().value.icon, "Driving mode", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (showQueue) QueueSheet(p) { showQueue = false }
    if (showEq) EqualizerSheet { showEq = false }
    if (showPlayback) PlaybackOptionsDialog(p, position, params) { showPlayback = false; params = c.playbackParameters }
    if (showSleep) {
        SleepTimerDialog(
            timer = app.sleepTimer,
            active = sleepAt != null || sleepEndOfSong,
            allowEndOfSong = !p.isRadio,
            onDismiss = { showSleep = false },
        )
    }
}

@Composable
private fun SleepTimerDialog(timer: SleepTimer, active: Boolean, allowEndOfSong: Boolean, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Bedtime, null) },
        title = { Text("Sleep timer") },
        text = {
            Column {
                listOf(15, 30, 45, 60, 90).forEach { m ->
                    TextButton(onClick = { timer.start(m); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (m < 60) "$m minutes" else if (m == 60) "1 hour" else "1 hour 30 minutes")
                    }
                }
                if (allowEndOfSong) {
                    TextButton(onClick = { timer.pauseAtEndOfSong(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                        Text("End of this song")
                    }
                }
            }
        },
        confirmButton = {
            if (active) TextButton(onClick = { timer.cancel(); onDismiss() }) { Text("Turn off timer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

private sealed interface LyricsState {
    data object Loading : LyricsState
    data object None : LyricsState
    data class Loaded(val lyrics: Lyrics) : LyricsState
}

/**
 * Lyrics in place of the sleeve. Synced lyrics follow the song; tap a line to jump there.
 * The search button finds other lyrics by any keywords; ± shifts synced lyrics in time.
 */
@Composable
private fun LyricsView(item: MediaItem, positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    val app = LocalContext.current.app
    val changes by app.lyrics.changes.collectAsStateWithLifecycle()
    var state by remember(item.mediaId) { mutableStateOf<LyricsState>(LyricsState.Loading) }
    var showSearch by remember { mutableStateOf(false) }
    LaunchedEffect(item.mediaId, changes) {
        state = app.lyrics.load(item)?.let { LyricsState.Loaded(it) } ?: LyricsState.None
    }
    val offset = remember(item.mediaId, changes) { app.lyrics.offset(item) }
    val romajiMode = remember(changes) { app.lyrics.romajiMode }
    var findingRomaji by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(colors.surfaceContainer), contentAlignment = Alignment.Center) {
        when (val s = state) {
            LyricsState.Loading -> CircularProgressIndicator()
            LyricsState.None -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text("No lyrics found for this song.", color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.FilledTonalButton(onClick = { showSearch = true }) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Search lyrics")
                }
            }
            is LyricsState.Loaded -> {
                val l = s.lyrics
                val shown = if (l.hasRomaji) romajiMode else com.personal.tunog.lyrics.RomajiMode.Off
                when {
                    l.instrumental -> Text("♪  Instrumental  ♪", style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                    // offset > 0 shows each line later; seeking a line lands where it's shown
                    l.synced -> SyncedLyrics(l, positionMs - offset, shown) { onSeek(it + offset) }
                    else -> PlainLyrics(l, shown)
                }
                Text(
                    l.source,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                )
                // search for others · romaji · save as a file
                Row(
                    Modifier.align(Alignment.TopStart).padding(4.dp)
                        .background(colors.surfaceContainerHigh.copy(alpha = 0.85f), RoundedCornerShape(50)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { showSearch = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Search, "Search other lyrics", Modifier.size(20.dp))
                    }
                    if (!l.instrumental) {
                        // あ: off → under each line → romaji only; finds romaji first if there's none yet
                        TextButton(
                            onClick = {
                                if (!l.hasRomaji) scope.launch {
                                    findingRomaji = true
                                    val ok = app.lyrics.findRomaji(item, durationMs)
                                    findingRomaji = false
                                    if (ok) { if (app.lyrics.romajiMode == com.personal.tunog.lyrics.RomajiMode.Off) app.lyrics.romajiMode = com.personal.tunog.lyrics.RomajiMode.Under }
                                    else android.widget.Toast.makeText(context, "No romaji found for this song", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    app.lyrics.romajiMode = com.personal.tunog.lyrics.RomajiMode.entries[(romajiMode.ordinal + 1) % 3]
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.size(width = 52.dp, height = 36.dp),
                        ) {
                            if (findingRomaji) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            else Text(
                                when {
                                    !l.hasRomaji -> "あ→A"
                                    romajiMode == com.personal.tunog.lyrics.RomajiMode.Off -> "あ"
                                    romajiMode == com.personal.tunog.lyrics.RomajiMode.Under -> "あ+A"
                                    else -> "A"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (l.hasRomaji && romajiMode != com.personal.tunog.lyrics.RomajiMode.Off) colors.primary else colors.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val where = runCatching { app.lyrics.export(item) }.getOrNull()
                                    android.widget.Toast.makeText(
                                        context, if (where != null) "Saved to $where" else "Couldn't save the lyrics", android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            modifier = Modifier.size(36.dp),
                        ) { Icon(Icons.Rounded.Download, "Save lyrics as a file", Modifier.size(20.dp)) }
                    }
                }
                // early or late? nudge the timing half a second at a time
                if (l.synced) {
                    Row(
                        Modifier.align(Alignment.TopEnd).padding(4.dp)
                            .background(colors.surfaceContainerHigh.copy(alpha = 0.85f), RoundedCornerShape(50)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { app.lyrics.nudge(item, -500) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("−½s") }
                        Text(
                            if (offset == 0L) "in time" else "%+.1fs".format(offset / 1000f),
                            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                        )
                        TextButton(onClick = { app.lyrics.nudge(item, 500) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("+½s") }
                    }
                }
            }
        }
    }
    if (showSearch) LyricsSearchSheet(item, durationMs) { showSearch = false }
}

/** The cover on the player: whose it is, and where that song is in the order they play. */
private data class ArtShown(val id: String?, val art: android.net.Uri?, val place: Int)

/** Whether going from one [place][from] in the queue to another is a step back; round its ends too. */
internal fun cameBack(from: Int, to: Int, songs: Int): Boolean = when {
    from < 0 || to < 0 || from == to -> false
    songs > 2 && from == 0 && to == songs - 1 -> true // back past the first, to the last
    songs > 2 && from == songs - 1 && to == 0 -> false // on past the last, to the first
    else -> to < from
}

/** Round when paused, a softer square while playing: the shape morphs between the two. */
@Composable
private fun PlayPauseButton(playing: Boolean, onClick: () -> Unit) {
    val corner by animateDpAsState(if (playing) 22.dp else 36.dp, spring(dampingRatio = 0.6f, stiffness = 300f), label = "playShape")
    FilledIconButton(onClick = onClick, modifier = Modifier.size(72.dp), shape = Rounded(corner)) {
        AnimatedContent(
            targetState = playing,
            transitionSpec = { (fadeIn(tween(150)) + androidx.compose.animation.scaleIn(tween(200), 0.6f)) togetherWith fadeOut(tween(120)) },
            label = "playIcon",
        ) { isPlaying ->
            Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/pause", Modifier.size(40.dp))
        }
    }
}

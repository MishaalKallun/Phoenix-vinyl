package com.personal.tunog.ui

import androidx.compose.ui.draw.drawWithContent

import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.personal.tunog.ui.theme.AppTheme
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.NavigationRailItem
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.displayCutoutPadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.compose.runtime.CompositionLocalProvider
import android.Manifest
import android.content.pm.PackageManager
import com.personal.tunog.app
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import com.google.common.util.concurrent.ListenableFuture
import com.personal.tunog.playback.PlaybackService

class MainActivity : ComponentActivity() {

    private var future: ListenableFuture<MediaController>? = null
    private val player = mutableStateOf<PlayerUi?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.appBars()
        setContent {
            val p = player.value
            val look by app.look.collectAsStateWithLifecycle()
            val orientation by app.orientation.collectAsStateWithLifecycle()
            LaunchedEffect(orientation) {
                requestedOrientation = when (orientation) {
                    "Portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    "Landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
            AppTheme(look, artwork = p?.item?.mediaMetadata?.artworkUri) {
                CompositionLocalProvider(LocalPlayer provides p) { AppRoot(p) }
                // the first update needs a yes from you; after that they install silently
                val update by com.personal.tunog.update.Updater.state.collectAsStateWithLifecycle()
                if (update.needsTap) androidx.compose.material3.AlertDialog(
                    onDismissRequest = {},
                    title = { Text("Update ready") },
                    text = { Text("Build ${update.ready ?: ""} of Phoenix Vinyl is downloaded. This phone asks you before the app may update itself. Tap Install; your music, library and settings stay as they are.") },
                    confirmButton = { androidx.compose.material3.TextButton(onClick = { com.personal.tunog.update.Updater.confirm(this@MainActivity) }) { Text("Install") } },
                )
            }
        }
        // Progress notification for offline downloads.
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onStart() {
        super.onStart()
        app.offline.start()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val f = MediaController.Builder(this, token).buildAsync()
        future = f
        f.addListener({
            runCatching {
                val c = f.get()
                restoreIfEmpty(c)
                player.value = PlayerUi(c)
            }
        }, ContextCompat.getMainExecutor(this))
        // a newer build on GitHub? (looked for every few hours, downloaded in the background)
        com.personal.tunog.update.Updater.foreground = true
        app.appScope.launch { com.personal.tunog.update.Updater.check(applicationContext) }
    }

    /** After a restart the player is empty: put back the last queue, paused where it was. */
    private fun restoreIfEmpty(c: MediaController) {
        if (c.mediaItemCount > 0) return
        val r = com.personal.tunog.playback.Resume.load(app) ?: return
        val library = app.library.tracks.value.associateBy { it.id }
        val items = r.entries.map { it.toMediaItem(library) }
        c.shuffleModeEnabled = r.shuffle
        c.repeatMode = r.repeat
        c.setMediaItems(items, r.index, r.positionMs)
        c.prepare() // ready to go; it starts when you press play
    }

    override fun onStop() {
        // the app was closed with nothing playing: a good moment to put in a waiting update
        val playing = player.value?.controller?.isPlaying == true
        if (!isChangingConfigurations) com.personal.tunog.update.Updater.foreground = false
        if (!playing && !isChangingConfigurations && !app.riding.value) {
            val u = com.personal.tunog.update.Updater
            if (u.state.value.ready != null && !u.state.value.needsTap) u.install(this)
        }
        player.value?.release()
        player.value = null
        future?.let { MediaController.releaseFuture(it) }
        future = null
        super.onStop()
    }
}

/** Compose-observable view of the MediaController. */
class PlayerUi(val controller: MediaController) : Player.Listener {
    var isPlaying by mutableStateOf(false); private set
    var item by mutableStateOf<MediaItem?>(null); private set
    var metadata by mutableStateOf(MediaMetadata.EMPTY); private set
    var shuffle by mutableStateOf(false); private set
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF); private set
    var buffering by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    /** Every item in the player, in index order. */
    var queue by mutableStateOf<List<MediaItem>>(emptyList()); private set
    /** Indexes of [queue] in the order they will play (differs from index order when shuffled). */
    var playOrder by mutableStateOf<List<Int>>(emptyList()); private set
    var currentIndex by mutableIntStateOf(0); private set

    init {
        controller.addListener(this)
        sync()
        syncQueue()
    }

    override fun onEvents(player: Player, events: Player.Events) {
        sync()
        if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) syncQueue()
    }

    private fun syncQueue() {
        val tl = controller.currentTimeline
        val w = Timeline.Window()
        queue = List(tl.windowCount) { tl.getWindow(it, w).mediaItem }
        val order = ArrayList<Int>(tl.windowCount)
        var i = tl.getFirstWindowIndex(controller.shuffleModeEnabled)
        while (i != C.INDEX_UNSET && order.size < tl.windowCount) {
            order += i
            i = tl.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, controller.shuffleModeEnabled)
        }
        playOrder = order
    }

    /** Insert right after the current song (or start playing if nothing useful is loaded). */
    fun playNext(items: List<MediaItem>) {
        if (items.isEmpty()) return
        if (controller.mediaItemCount == 0 || isRadio) return playList(items, 0)
        controller.addMediaItems(controller.currentMediaItemIndex + 1, items)
    }

    fun addToQueue(items: List<MediaItem>) {
        if (items.isEmpty()) return
        if (controller.mediaItemCount == 0 || isRadio) return playList(items, 0)
        controller.addMediaItems(items)
    }

    private fun sync() {
        isPlaying = controller.isPlaying
        currentIndex = controller.currentMediaItemIndex
        item = controller.currentMediaItem
        metadata = controller.mediaMetadata
        shuffle = controller.shuffleModeEnabled
        repeat = controller.repeatMode
        buffering = controller.playbackState == Player.STATE_BUFFERING
        error = controller.playerError?.let { e ->
            val m = e.cause?.message ?: e.message ?: e.errorCodeName
            when {
                m.startsWith("Unexpected ") -> "Couldn't read this song. Tap play to try again."
                m == "Response code: 403" && controller.currentMediaItem?.mediaId?.startsWith("yt:") == true -> "YouTube refused this song. Tap play to try again."
                else -> m
            }
        }
    }

    fun playList(items: List<MediaItem>, start: Int, shuffled: Boolean = false) {
        if (items.isEmpty()) return
        controller.shuffleModeEnabled = shuffled
        controller.setMediaItems(items, start.coerceIn(0, items.lastIndex), 0L)
        controller.prepare()
        controller.play()
    }

    /**
     * Reorders the queue album by album: the playing song's album carries on first, then the
     * other albums in random order, each in track order. The playing song isn't interrupted.
     */
    fun shuffleQueueByAlbum() {
        val cur = controller.currentMediaItemIndex
        val all = queue
        if (all.size < 2 || cur !in all.indices || isRadio) return
        fun albumOf(m: MediaItem) = (m.mediaMetadata.albumTitle?.toString()?.lowercase() ?: "") + "\u0000" +
            (m.mediaMetadata.albumArtist ?: m.mediaMetadata.artist ?: "").toString().lowercase()
        val trackOrder = compareBy<Pair<Int, MediaItem>>(
            { it.second.mediaMetadata.discNumber ?: 0 }, { it.second.mediaMetadata.trackNumber ?: 0 }, { it.first },
        )
        val groups = all.withIndex().map { it.index to it.value }.groupBy { albumOf(it.second) }
        val mine = albumOf(all[cur])
        val ordered = (listOf(groups.getValue(mine)) + groups.filterKeys { it != mine }.values.shuffled())
            .flatMap { it.sortedWith(trackOrder) }
        val at = ordered.indexOfFirst { it.first == cur }
        val before = ordered.take(at).map { it.second }
        val after = ordered.drop(at + 1).map { it.second }
        controller.shuffleModeEnabled = false
        // keep only the playing song, then put the rest around it
        if (cur + 1 < controller.mediaItemCount) controller.removeMediaItems(cur + 1, controller.mediaItemCount)
        if (cur > 0) controller.removeMediaItems(0, cur)
        if (before.isNotEmpty()) controller.addMediaItems(0, before)
        if (after.isNotEmpty()) controller.addMediaItems(after)
    }

    fun toggle() {
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_IDLE) controller.prepare()
            controller.play()
        }
    }

    fun cycleRepeat() {
        controller.repeatMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    val isRadio: Boolean get() = item?.mediaId?.startsWith("radio:") == true

    // ---- music videos (YouTube songs)

    /** The video's picture size, once it's known. */
    var videoSize by mutableStateOf(androidx.media3.common.VideoSize.UNKNOWN); private set

    override fun onVideoSizeChanged(size: androidx.media3.common.VideoSize) { videoSize = size }

    /** Is the current YouTube song playing with its video? */
    val videoOn: Boolean get() = item?.let { it.mediaId.startsWith("yt:") && it.requestMetadata.extras?.getBoolean(com.personal.tunog.playback.EXTRA_VIDEO) == true } == true

    /** Switches the current YouTube song between audio only and audio + video, keeping its place. */
    fun setVideo(on: Boolean) {
        val cur = controller.currentMediaItem ?: return
        if (!cur.mediaId.startsWith("yt:")) return
        val idx = controller.currentMediaItemIndex
        val pos = controller.currentPosition
        val play = controller.playWhenReady
        val extras = android.os.Bundle(cur.requestMetadata.extras ?: android.os.Bundle()).apply { putBoolean(com.personal.tunog.playback.EXTRA_VIDEO, on) }
        controller.replaceMediaItem(idx, cur.buildUpon().setRequestMetadata(cur.requestMetadata.buildUpon().setExtras(extras).build()).build())
        controller.seekTo(idx, pos)
        controller.prepare()
        if (play) controller.play()
    }

    /** Title line: station name for radio, track title otherwise. */
    val titleText: String
        get() = if (isRadio) rawTitle else tidied().first

    /** Second line: "now playing" from the stream for radio, artist otherwise. */
    val subtitleText: String
        get() = if (isRadio) {
            metadata.title?.toString()?.takeIf { it != rawTitle } ?: item?.mediaMetadata?.artist?.toString() ?: ""
        } else {
            tidied().second
        }

    private val rawTitle: String get() = item?.mediaMetadata?.title?.toString() ?: ""
    private fun tidied() = com.personal.tunog.library.TidyTitle.of(
        rawTitle, item?.mediaMetadata?.artist?.toString() ?: "", item?.mediaId?.startsWith("yt:") == true,
    )

    fun release() = controller.removeListener(this)
}

private enum class Tab(val label: String, val icon: ImageVector) {
    Library("Library", Icons.Rounded.LibraryMusic),
    Radio("Radio", Icons.Rounded.Radio),
    YouTube("YouTube", Icons.Rounded.SmartDisplay),
    Settings("Settings", Icons.Rounded.Settings),
}

@Composable
private fun AppRoot(player: PlayerUi?) {
    var tab by rememberSaveable { mutableStateOf(Tab.Library) }
    var showNowPlaying by rememberSaveable { mutableStateOf(false) }
    var immersive by rememberSaveable { mutableStateOf(false) }
    var videoFull by rememberSaveable { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val colors = MaterialTheme.colorScheme
    // Immersion and the full-screen video cover the whole window: the app stays composed
    // underneath (so it keeps its place) but isn't drawn, so a slow GPU paints the screen once.
    val riding by LocalContext.current.app.riding.collectAsStateWithLifecycle()
    val covered = ((immersive || videoFull) && player?.item != null) || (riding && player != null)
    // Warm glow from the top in the current accent, over the dark "ink" background.
    Box(
        Modifier
            .fillMaxSize()
            .then(if (covered) Modifier.drawWithContent { } else Modifier)
            .background(colors.background)
            .background(Brush.verticalGradient(0f to colors.primary.copy(alpha = 0.16f), 0.45f to Color.Transparent))
    ) {
        if (landscape) {
            // Side rail instead of the bottom bar, so the content keeps the full height.
            CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
            Row(Modifier.fillMaxSize().displayCutoutPadding()) {
                NavigationRail(containerColor = colors.surfaceContainerLow, modifier = Modifier.fillMaxHeight()) {
                    Tab.entries.forEach { t ->
                        NavigationRailItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                        )
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().statusBarsPadding().navigationBarsPadding()) {
                    Crossfade(targetState = tab, animationSpec = tween(220), label = "tab", modifier = Modifier.weight(1f).fillMaxWidth()) { t ->
                        when (t) {
                            Tab.Library -> LibraryScreen(player, onOpenSettings = { tab = Tab.Settings })
                            Tab.Radio -> RadioScreen(player)
                            Tab.YouTube -> YouTubeScreen(player)
                            Tab.Settings -> SettingsScreen()
                        }
                    }
                    if (player?.item != null) MiniPlayer(player, still = showNowPlaying || covered) { showNowPlaying = true }
                }
            }
            }
        } else Scaffold(
            // the status bar is hidden, so keep the top clear of the camera instead
            contentWindowInsets = androidx.compose.material3.ScaffoldDefaults.contentWindowInsets
                .union(androidx.compose.foundation.layout.WindowInsets.displayCutout),
            containerColor = Color.Transparent,
            contentColor = colors.onBackground,
            bottomBar = {
                Column {
                    if (player?.item != null) MiniPlayer(player, still = showNowPlaying || covered) { showNowPlaying = true }
                    NavigationBar(containerColor = colors.surfaceContainerLow) {
                        Tab.entries.forEach { t ->
                            NavigationBarItem(
                                selected = tab == t,
                                onClick = { tab = t },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                }
            }
        ) { pad ->
            Crossfade(targetState = tab, animationSpec = tween(220), label = "tab", modifier = Modifier.padding(pad).fillMaxSize()) { t ->
                when (t) {
                    Tab.Library -> LibraryScreen(player, onOpenSettings = { tab = Tab.Settings })
                    Tab.Radio -> RadioScreen(player)
                    Tab.YouTube -> YouTubeScreen(player)
                    Tab.Settings -> SettingsScreen()
                }
            }
        }
    }

    if (showNowPlaying && player?.item != null) {
        NowPlayingSheet(
            player,
            onImmersion = { showNowPlaying = false; immersive = true },
            onVideoFullscreen = { showNowPlaying = false; videoFull = true },
            onDismiss = { showNowPlaying = false },
        )
    }
    // full-screen music video; leaving it returns to Now Playing
    if (videoFull && player?.item != null) {
        VideoFullscreen(player) { videoFull = false; showNowPlaying = true }
    }
    player?.let { LoadCoversAhead(it) }
    // Immersion mode draws over the whole app window; leaving it returns to Now Playing.
    if (immersive && player?.item != null) {
        ImmersionMode(player) { immersive = false; showNowPlaying = true }
    }
    // Driving mode covers everything, including immersion
    if (riding && player != null) {
        val app = LocalContext.current.app
        RideMode(player) { app.riding.value = false }
    }
}

@Composable
private fun MiniPlayer(p: PlayerUi, still: Boolean = false, onClick: () -> Unit) {
    val md = p.item?.mediaMetadata ?: return
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(p.controller) {
        while (true) {
            val d = p.controller.duration
            progress = if (d > 0) (p.controller.currentPosition.toFloat() / d).coerceIn(0f, 1f) else 0f
            delay(1000)
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column {
            if (p.buffering) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            else LinearProgressIndicator(
                progress = { if (p.isRadio) 0f else progress },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                trackColor = Color.Transparent,
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                // hidden under Now Playing: no need to keep spinning it every frame
                SpinningMedium(md.artworkUri, p.isPlaying && !still, 46.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(p.titleText, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text(
                        p.error ?: p.subtitleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (p.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { p.toggle() }) {
                    Icon(if (p.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = "Play/pause")
                }
                IconButton(onClick = { p.controller.seekToNext() }) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next")
                }
            }
        }
    }
}

@Composable
fun Artwork(model: Any?, modifier: Modifier = Modifier, corner: Int = 6) {
    Box(
        modifier
            .clip(RoundedCornerShape(corner.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        // The placeholder record is only drawn until the cover arrives (saves drawing it under
        // every cover while lists scroll).
        val context = LocalContext.current
        var loaded by remember(model) { mutableStateOf(Covers.inMemory(coil.Coil.imageLoader(context), model) != null) }
        // and not at once: most covers arrive before it would have been worth showing
        var late by remember(model) { mutableStateOf(model == null) }
        LaunchedEffect(model) { if (!late) { kotlinx.coroutines.delay(300); late = true } }
        if (!loaded && late) RecordPlaceholder(Modifier.fillMaxSize(0.8f))
        if (model != null) {
            AsyncImage(
                model = cover(model),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { loaded = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

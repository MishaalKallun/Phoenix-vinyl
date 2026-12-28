package com.personal.tunog.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.personal.tunog.TunogApp
import com.personal.tunog.drive.DriveClient
import com.personal.tunog.library.EXTRA_HLS
import com.personal.tunog.ui.MainActivity
import com.personal.tunog.playlist.toEntry
import kotlinx.coroutines.launch

class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private var retried401 = false
    /** The song already fetched again after unreadable data, so it's only tried once. */
    private var refetched: String? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private lateinit var fader: Fader
    private lateinit var styled: StyledArtPlayer
    /** When unplugging headphones last paused the music (0 = it didn't). */
    private var noisyPauseAt = 0L
    private var deviceCallback: android.media.AudioDeviceCallback? = null
    private val listens by lazy {
        val app = application as TunogApp
        com.personal.tunog.history.ListenTracker(app.history, onListen = { e, at -> app.scrobbler.listened(e, at) }, onNow = { app.scrobbler.playingNow(it) })
    }
    private val prefetch by lazy { Prefetcher(application as TunogApp, (application as TunogApp).appScope) }

    override fun onCreate() {
        super.onCreate()
        val app = application as TunogApp
        app.hiby.ensure()

        // Float output keeps 24-bit sources intact; ExoPlayer then opens the AudioTrack at the
        // file's own sample rate. No speed/pitch processing and the player volume stays at 1.0,
        // so HiBy's direct path receives the decoded samples unchanged.
        // The equalizer sits in front of the audio output; with it off (or flat) it passes
        // buffers through untouched.
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): androidx.media3.exoplayer.audio.AudioSink? =
                super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)?.let { EqAudioSink(it, app.eq) }
        }
            .setEnableAudioFloatOutput(true)
            .setEnableAudioTrackPlaybackParams(false)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(30_000, 120_000, 2_500, 5_000)
            .build()

        val player = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(VideoAwareMediaSourceFactory(app, DefaultMediaSourceFactory(MediaSources.playback(app))))
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // Unreadable data: throw the saved copy away and get the song again, once, from where it was.
                val item = player.currentMediaItem
                val key = item?.cacheKey
                val causes = generateSequence(error as Throwable) { it.cause }.toList()
                val garbled = causes.any { it is androidx.media3.exoplayer.upstream.Loader.UnexpectedLoaderException || it is StreamChangedException } ||
                    key?.startsWith("yt:") == true && (error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                        causes.any { it is androidx.media3.common.ParserException })
                if (garbled && key != null && refetched != key && !app.offline.cache.hasAll(key)) {
                    refetched = key
                    android.util.Log.w("Playback", "unreadable data in $key, fetching it again", error)
                    app.appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { MediaSources.forget(app, key) }
                        handler.post { if (session != null && player.currentMediaItem?.cacheKey == key && player.playerError != null) player.prepare() }
                    }
                    return
                }
                // A library file that isn't valid audio: set it aside as damaged and move on.
                val notAudio = generateSequence(error as Throwable) { it.cause }.any {
                    it is androidx.media3.exoplayer.source.UnrecognizedInputFormatException ||
                        (it is androidx.media3.common.ParserException && it.contentIsMalformed)
                }
                val id = player.currentMediaItem?.mediaId
                if (notAudio && id != null && id.startsWith("drive:")) {
                    val track = app.library.rawTracks().firstOrNull { it.id == id.removePrefix("drive:") }
                    if (track != null) {
                        app.library.damage.markFromPlayback(track)
                        android.widget.Toast.makeText(app, "“${track.title}” is a damaged file — skipped. See Settings › Damaged files.", android.widget.Toast.LENGTH_LONG).show()
                        val wasPlaying = player.playWhenReady
                        if (player.hasNextMediaItem()) {
                            player.removeMediaItem(player.currentMediaItemIndex)
                            player.prepare()
                            if (wasPlaying) player.play()
                        }
                        return
                    }
                }
                val cause = error.cause
                if (cause !is HttpDataSource.InvalidResponseCodeException) return
                val mediaId = player.currentMediaItem?.mediaId ?: return
                // whatever happens next, a refused link is never used again: pressing play gets a new one
                if (cause.responseCode == 403 && mediaId.startsWith("yt:")) app.youtube.invalidate(mediaId.removePrefix("yt:"))
                if (retried401) return
                val retry = when {
                    cause.responseCode == 401 && mediaId.startsWith("drive:") -> {
                        app.driveAuth.invalidate(); true
                    }
                    cause.responseCode == 403 && mediaId.startsWith("yt:") -> {
                        true // FreshLink has tried already; once more from the start
                    }
                    else -> false
                }
                if (retry) {
                    retried401 = true
                    player.prepare()
                    player.play()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // A new list was loaded while shuffling: shuffle it from the song it starts on.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && player.shuffleModeEnabled) shuffleFromCurrent(player)
                listens.switchTo(mediaItem?.toEntry(), mediaItem?.mediaMetadata?.durationMs ?: player.duration.coerceAtLeast(0), player.isPlaying)
                retried401 = false
                refetched = null
                refreshArt(app, player)
                app.hiby.ensure()
                Widget.update(app, player)
                prefetch.update(player)
                Resume.savePlace(app, player)
                if (::fader.isInitialized) fader.nudge()
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                prefetch.update(player)
                Resume.saveQueue(app, player)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (shuffleModeEnabled) shuffleFromCurrent(player)
                prefetch.update(player)
                Resume.saveQueue(app, player)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                prefetch.update(player)
                Resume.savePlace(app, player)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                listens.onPlaying(isPlaying)
                fader.onPlaying(isPlaying)
                Widget.update(app, player)
                if (isPlaying) app.hiby.ensure() else Resume.savePlace(app, player)
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) { Resume.savePlace(app, player); if (::fader.isInitialized) fader.nudge() }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                noisyPauseAt = if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) System.currentTimeMillis() else 0L
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    app.sleepTimer.onPausedAtEnd()
                }
            }
        })
        app.sleepTimer.player = player
        fader = Fader(app, player)
        Widget.player = player
        Widget.update(app, player)

        // remember the position every few seconds while playing, for resuming after a restart
        val saver = object : Runnable {
            override fun run() {
                if (player.isPlaying) Resume.savePlace(app, player)
                handler.postDelayed(this, 15_000)
            }
        }
        handler.postDelayed(saver, 15_000)

        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        styled = StyledArtPlayer(player)
        refreshArt(app, player)
        watchHeadphones(app, player)
        session = MediaSession.Builder(this, styled)
            .setCallback(SessionCallback)
            .setSessionActivity(openApp)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0 || p.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    /** Renders the lock-screen picture for the song now playing, in the current style. */
    private fun refreshArt(app: TunogApp, player: ExoPlayer) {
        if (!::styled.isInitialized) return
        val item = player.currentMediaItem
        if (!app.prefs.styledLockArt || item == null) { styled.setArt(null, null); return }
        val id = item.mediaId
        val uri = item.mediaMetadata.artworkUri
        app.appScope.launch {
            val jpeg = runCatching { LockArt.render(app, uri) }.getOrNull() ?: return@launch
            handler.post { if (player.currentMediaItem?.mediaId == id) styled.setArt(id, jpeg) }
        }
    }

    /** Headphones (or a Bluetooth headset) coming back within an hour of unplugging: play on. */
    private fun watchHeadphones(app: TunogApp, player: ExoPlayer) {
        val am = getSystemService(android.media.AudioManager::class.java) ?: return
        val kinds = setOf(
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET, android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, android.media.AudioDeviceInfo.TYPE_USB_HEADSET,
            android.media.AudioDeviceInfo.TYPE_BLE_HEADSET, android.media.AudioDeviceInfo.TYPE_USB_DEVICE,
            android.media.AudioDeviceInfo.TYPE_LINE_ANALOG,
        )
        val cb = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>) {
                if (!app.prefs.resumeOnConnect || noisyPauseAt == 0L) return
                if (System.currentTimeMillis() - noisyPauseAt > 3_600_000L) { noisyPauseAt = 0L; return }
                if (added.none { it.isSink && it.type in kinds }) return
                noisyPauseAt = 0L
                // give the new route a moment to settle before sound starts
                handler.postDelayed({ if (!player.playWhenReady && player.mediaItemCount > 0) { player.prepare(); player.play() } }, 1_200)
            }
        }
        am.registerAudioDeviceCallback(cb, handler)
        deviceCallback = cb
    }

    override fun onDestroy() {
        deviceCallback?.let { getSystemService(android.media.AudioManager::class.java)?.unregisterAudioDeviceCallback(it) }
        handler.removeCallbacksAndMessages(null)
        prefetch.cancel()
        listens.switchTo(null, 0, false)
        if (::fader.isInitialized) fader.stop()
        Widget.player = null
        Widget.update(application as TunogApp, null)
        (application as TunogApp).sleepTimer.run { cancel(); player = null }
        session?.run {
            Resume.flush(application as TunogApp, player)
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /** Controllers can't pass URIs across, so rebuild them from requestMetadata. */
    private object SessionCallback : MediaSession.Callback {
        // The player's ⏭ / ⏮ buttons: press to skip, hold to fast-forward / rewind.
        private val keys = android.os.Handler(android.os.Looper.getMainLooper())
        private var heldKey = 0
        private var lastSeek = 0L

        override fun onMediaButtonEvent(session: MediaSession, controllerInfo: MediaSession.ControllerInfo, intent: Intent): Boolean {
            @Suppress("DEPRECATION")
            val ev = intent.getParcelableExtra<android.view.KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
            val dir = when (ev.keyCode) {
                android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> 1
                android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> -1
                else -> return false
            }
            val p = session.player
            if (ev.action != android.view.KeyEvent.ACTION_DOWN) {
                if (ev.action == android.view.KeyEvent.ACTION_UP && heldKey == 0) {
                    keys.removeCallbacksAndMessages(null)
                    if (dir > 0) p.seekToNext() else p.seekToPrevious()
                }
                if (ev.action == android.view.KeyEvent.ACTION_UP) heldKey = 0
                return true
            }
            if (ev.repeatCount == 0) {
                heldKey = 0
                // a short press skips; if the key repeats (held) before this runs, it seeks instead
                keys.removeCallbacksAndMessages(null)
                keys.postDelayed({ if (heldKey == 0) { heldKey = -99; if (dir > 0) p.seekToNext() else p.seekToPrevious() } }, 550)
                return true
            }
            if (heldKey == -99) return true // already skipped
            keys.removeCallbacksAndMessages(null)
            heldKey = dir
            if (ev.eventTime - lastSeek >= 250) {
                lastSeek = ev.eventTime
                val d = p.duration
                val to = (p.currentPosition + dir * 10_000L).coerceAtLeast(0)
                if (d > 0 && to >= d - 1_000) p.seekToNext() else p.seekTo(to)
            }
            return true
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(mediaItems.map { resolve(it) }.toMutableList())

        private fun resolve(item: MediaItem): MediaItem {
            var uri = item.requestMetadata.mediaUri ?: return item
            // The video version gets a marked address so the player builds a new (audio + video)
            // source instead of reusing the audio-only one. The mark isn't part of the song's id.
            if (item.wantsVideo) uri = uri.buildUpon().fragment("video").build()
            val b = item.buildUpon().setUri(uri)
            item.cacheKey?.let { b.setCustomCacheKey(it) }
            if (item.requestMetadata.extras?.getBoolean(EXTRA_HLS) == true) b.setMimeType(MimeTypes.APPLICATION_M3U8)
            return b.build()
        }
    }
}

/**
 * Shuffles the queue so the current song comes first and every other song follows in random
 * order. The player's own shuffle order is drawn once for the whole list, and playback simply
 * carries on from wherever the current song happens to land in it: started on a random song,
 * it could be near the end of that order, so only a few songs (or just one) played before the
 * shuffle ran out.
 */
private fun shuffleFromCurrent(player: ExoPlayer) {
    val n = player.mediaItemCount
    if (n < 2) return
    val cur = player.currentMediaItemIndex.coerceIn(0, n - 1)
    val order = (listOf(cur) + (0 until n).filter { it != cur }.shuffled()).toIntArray()
    player.setShuffleOrder(androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(order, kotlin.random.Random.nextLong()))
}
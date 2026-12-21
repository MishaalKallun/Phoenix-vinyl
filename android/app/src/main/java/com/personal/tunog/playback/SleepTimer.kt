package com.personal.tunog.playback

import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Pauses playback after a delay, or at the end of the current song. Lives in the app process. */
class SleepTimer(private val scope: CoroutineScope) {

    /** Set by PlaybackService while it's running. */
    @Volatile var player: ExoPlayer? = null

    private val _endsAt = MutableStateFlow<Long?>(null)
    /** Wall-clock time the timer fires, or null. */
    val endsAt: StateFlow<Long?> = _endsAt.asStateFlow()

    private val _endOfSong = MutableStateFlow(false)
    val endOfSong: StateFlow<Boolean> = _endOfSong.asStateFlow()

    private var job: Job? = null

    fun start(minutes: Int) {
        cancel()
        val ms = minutes * 60_000L
        _endsAt.value = System.currentTimeMillis() + ms
        job = scope.launch(Dispatchers.Main) {
            delay(ms)
            player?.pause()
            _endsAt.value = null
            player?.volume = 1f // the fade-out is over; next time starts at full volume
        }
    }

    fun pauseAtEndOfSong() {
        cancel()
        player?.pauseAtEndOfMediaItems = true
        _endOfSong.value = true
    }

    fun cancel() {
        job?.cancel()
        job = null
        _endsAt.value = null
        scope.launch(Dispatchers.Main) { player?.volume = 1f } // undo a fade in progress
        if (_endOfSong.value) {
            scope.launch(Dispatchers.Main) { player?.pauseAtEndOfMediaItems = false }
            _endOfSong.value = false
        }
    }

    /** Called by the service when the player paused itself at the end of a song. */
    fun onPausedAtEnd() {
        if (_endOfSong.value) cancel()
    }
}

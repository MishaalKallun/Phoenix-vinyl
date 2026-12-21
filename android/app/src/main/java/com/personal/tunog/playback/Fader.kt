package com.personal.tunog.playback

import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import com.personal.tunog.TunogApp
import kotlinx.coroutines.launch

/**
 * Gentle volume changes:
 *  - the sleep timer fades the music out over its last 30 seconds instead of cutting it off;
 *  - optional "fade between songs": each song fades out over its last 4 s and the next fades in.
 * Whenever neither applies the volume is exactly 1.0, so normal playback is untouched.
 */
class Fader(private val app: TunogApp, private val player: ExoPlayer) {
    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    // driving mode's volume swipe takes effect straight away
    private val rideJob = app.appScope.launch(kotlinx.coroutines.Dispatchers.Main) { app.rideVolume.collect { nudge() } }

    private val tick = object : Runnable {
        override fun run() {
            val busy = apply()
            // 20 times a second only while something is (about to be) fading or A–B is on;
            // otherwise a glance once a second is enough, which spares a slow player's CPU
            if (running) handler.postDelayed(this, if (busy) 50 else 1000)
        }
    }

    fun onPlaying(playing: Boolean) {
        if (playing && !running) { running = true; handler.post(tick) }
        else if (!playing) { running = false; handler.removeCallbacks(tick); val base = app.rideVolume.value; if (player.volume != base && !sleepFading()) player.volume = base }
    }

    fun stop() { running = false; rideJob.cancel(); handler.removeCallbacksAndMessages(null) }

    private fun sleepFading(): Boolean {
        val end = app.sleepTimer.endsAt.value ?: return false
        return end - System.currentTimeMillis() < SLEEP_FADE_MS
    }

    /** Sets the volume for this moment; true when the next ~1.5 s needs close attention. */
    private fun apply(): Boolean {
        val pos = player.currentPosition
        var busy = app.abLoop.state.value.active
        // A–B repeat
        if (busy) app.abLoop.jumpFor(player.currentMediaItem?.mediaId, pos)?.let { player.seekTo(it) }
        var v = app.rideVolume.value
        // sleep timer: fade over the last 30 s
        app.sleepTimer.endsAt.value?.let { end ->
            val left = end - System.currentTimeMillis()
            if (left < SLEEP_FADE_MS + SOON_MS) busy = true
            if (left < SLEEP_FADE_MS) v *= (left.toFloat() / SLEEP_FADE_MS).coerceIn(0f, 1f)
        }
        val dur = player.duration
        val songLeft = if (dur != C.TIME_UNSET && dur > 0) dur - pos else Long.MAX_VALUE
        // "end of this song" sleep: fade over its last 10 s
        if (app.sleepTimer.endOfSong.value) {
            if (songLeft < 10_000 + SOON_MS) busy = true
            if (songLeft < 10_000) v *= (songLeft / 10_000f).coerceIn(0f, 1f)
        }
        // fade between songs (not for radio, which has no end)
        if (app.prefs.fadeTransitions && songLeft != Long.MAX_VALUE) {
            if (songLeft < FADE_OUT_MS + SOON_MS || pos < FADE_IN_MS + SOON_MS) busy = true
            if (songLeft < FADE_OUT_MS && player.hasNextMediaItem()) v *= (songLeft.toFloat() / FADE_OUT_MS).coerceIn(0.05f, 1f)
            if (pos < FADE_IN_MS) v *= (pos.toFloat() / FADE_IN_MS).coerceIn(0.05f, 1f)
        }
        if (player.volume != v) player.volume = v
        return busy
    }

    /** A new song or a seek: look again straight away rather than up to a second later. */
    fun nudge() {
        if (running) { handler.removeCallbacks(tick); handler.post(tick) }
    }

    companion object {
        const val SLEEP_FADE_MS = 30_000L
        const val FADE_OUT_MS = 4_000f
        const val FADE_IN_MS = 1_500f
        /** How far ahead of a fade the quick ticking starts (more than the slow tick's 1 s). */
        private const val SOON_MS = 1_500L
    }
}

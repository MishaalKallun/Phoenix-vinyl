package com.personal.tunog.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A–B repeat: loop one stretch of the current song. Set A, then B; the player jumps back to A
 * whenever it reaches B. It belongs to one song and clears itself when another one starts.
 * The service's 50 ms fader tick does the jumping (see [Fader]).
 */
class AbLoop {
    data class State(val mediaId: String? = null, val a: Long = -1, val b: Long = -1) {
        val hasA get() = a >= 0
        val active get() = a >= 0 && b > a
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Tap cycle: set A → set B → clear. */
    fun tap(mediaId: String?, positionMs: Long) {
        val s = _state.value
        _state.value = when {
            mediaId == null -> State()
            s.mediaId != mediaId || !s.hasA -> State(mediaId, positionMs.coerceAtLeast(0))
            !s.active -> if (positionMs > s.a + 500) s.copy(b = positionMs) else s // B must come after A
            else -> State()
        }
    }

    fun clear() { _state.value = State() }

    /** Called on the player thread; returns where to jump, or null. */
    fun jumpFor(mediaId: String?, positionMs: Long): Long? {
        val s = _state.value
        if (!s.active) return null
        if (s.mediaId != mediaId) { clear(); return null }
        return if (positionMs >= s.b) s.a else null
    }
}

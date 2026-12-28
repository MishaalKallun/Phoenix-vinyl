package com.personal.tunog.riding

/**
 * Decides which GPS positions to believe. Indoors a phone still gives them, but they can be
 * hundreds of metres off and come with a speed and direction that aren't real; it does say how
 * unsure it is, and that's what this goes by.
 */
class RideGps {
    /** Good positions are coming in. */
    var found = false; private set
    private var good = 0
    private var going = 0
    private var last = 0f
    private var missing = 0

    /**
     * One position's own estimates, null where it has none: how far off it may be ([within],
     * metres), its [speed] and how far off that may be ([speedWithin], metres a second).
     * Returns the speed to believe, 0 when standing still, or null when the position is no good.
     */
    fun fix(within: Float?, speed: Float?, speedWithin: Float?): Float? {
        val off = within ?: 999f
        // a good one has to come twice to begin with; between buildings it may get worse again
        good = if (off <= if (found) KEEP else FIND) good + 1 else 0
        // counted from the first good one, so opened while riding it knows at once that you're moving
        val real = speed != null && speed >= maxOf(SLOWEST, 1.5f * (speedWithin ?: 0f))
        if (speed != null) going = if (real && good > 0) going + 1 else 0
        if (good == 0 || (!found && good < 2)) return null
        found = true
        last = when {
            speed != null -> {
                missing = 0
                // one reading alone doesn't make you move, once you're standing still
                if (real && (last > 0f || going >= 2)) speed else 0f
            }
            // left out now and then: the last one holds for a moment
            last > 0f && missing < 1 -> { missing++; last }
            else -> { going = 0; 0f }
        }
        return last
    }

    /** Nothing good for a while: it has to be found again. */
    fun lost() { found = false; good = 0; going = 0; last = 0f; missing = 0 }

    private companion object {
        const val FIND = 40f
        const val KEEP = 80f
        const val SLOWEST = 1f // 3.6 km/h
    }
}

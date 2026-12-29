package com.personal.tunog.riding

/**
 * Decides when a spoken command is over by its words, not by silence: with an engine or wind in
 * the microphone it's never silent, but noise adds no words. Once the words stop changing for a
 * moment, the command is done. Times are in milliseconds, [start] being when listening began.
 */
class DoneTalking(private val start: Long) {
    /** The newest words heard, or null when there are none yet. */
    var words: String? = null
        private set
    private var changed = start

    /** The recogniser's words so far. It repeats them while nothing new is said. */
    fun heard(text: String, now: Long) {
        val t = text.trim()
        if (t.isEmpty() || t.equals(words, ignoreCase = true)) return
        words = t
        changed = now
    }

    fun isDone(now: Long): Boolean {
        val w = words ?: return now - start >= NO_WORDS
        val unfinished = w.substringAfterLast(' ').lowercase() in MORE_TO_COME
        return now - changed >= (if (unfinished) LONG_PAUSE else PAUSE) || now - start >= LONGEST
    }

    companion object {
        const val PAUSE = 1_600L
        /** After "play" or "navigate to", time to think of the name. */
        const val LONG_PAUSE = 3_500L
        const val NO_WORDS = 8_000L
        const val LONGEST = 14_000L
        private val MORE_TO_COME = setOf(
            "play", "shuffle", "album", "playlist", "song", "navigate", "go", "take", "follow", "save", "call",
            "to", "the", "my", "a", "an", "by", "as", "and", "of", "from", "it",
        )
    }
}

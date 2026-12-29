package com.personal.tunog.riding

import org.junit.Assert.*
import org.junit.Test

class DoneTalkingTest {
    /** Plays [said] (time to words) with the recogniser repeating itself every 200 ms, as over a running engine. Returns when it ended. */
    private fun endOf(vararg said: Pair<Long, String>): Pair<Long, String?> {
        val d = DoneTalking(0)
        var now = 0L
        while (!d.isDone(now)) {
            now += 100
            if (now % 200 == 0L) said.lastOrNull { it.first <= now }?.let { d.heard(it.second, now) }
            check(now < 60_000) { "never ended" }
        }
        return now to d.words
    }

    @Test fun endsSoonAfterTheLastWordThoughTheEngineRuns() =
        assertEquals(3_600L to "play perfect timing", endOf(1_000L to "play", 1_400L to "play perfect", 2_000L to "play perfect timing"))

    @Test fun waitsForTheNameAfterPlay() =
        assertEquals("play polaris", endOf(1_000L to "play", 4_000L to "play polaris").second)

    @Test fun waitsForThePlaceAfterNavigateTo() =
        assertEquals("navigate to Alabang", endOf(1_000L to "navigate to", 4_000L to "navigate to Alabang").second)

    @Test fun onlyNoiseGivesUp() = assertEquals(DoneTalking.NO_WORDS to null, endOf())

    @Test fun blankAndRecasedWordsAreNotNewOnes() {
        val d = DoneTalking(0)
        d.heard("next song please", 1_000)
        d.heard("", 2_000)
        d.heard("Next song please", 2_400)
        assertEquals("next song please", d.words)
        assertTrue(d.isDone(2_600))
    }

    @Test fun noiseHeardAsEndlessWordsStillEnds() =
        assertEquals(DoneTalking.LONGEST, endOf(*(1..100).map { it * 1_000L to "uh $it" }.toTypedArray()).first)
}

package com.personal.tunog.riding

import com.personal.tunog.ui.Covers
import org.junit.Assert.*
import org.junit.Test

class RideGpsTest {
    @Test fun indoorsNothingIsBelieved() {
        val g = RideGps()
        // readings like the phone's own, indoors
        for (v in listOf(0.77f, 0.84f, null, null, 1.58f, 2.3f, null)) assertNull(g.fix(211f, v, 3f))
        assertFalse(g.found)
    }

    @Test fun standingStillIsZero() {
        val g = RideGps()
        g.fix(12f, 0.3f, 0.5f)
        for (v in listOf(0.4f, 2.2f, 0.3f, null, 2.3f, 0.2f)) assertEquals(0f, g.fix(12f, v, 1.6f))
        assertEquals(0f, g.fix(12f, 2.5f, 0.4f)) // a single jump
        assertEquals(0f, g.fix(12f, 0.2f, 0.4f))
    }

    @Test fun ridingShowsTheRealSpeed() {
        val g = RideGps()
        g.fix(8f, 5f, 0.4f)
        assertEquals(6f, g.fix(8f, 6f, 0.4f))
        assertEquals(11f, g.fix(60f, 11f, 1.5f)) // worse between buildings, still riding
        assertEquals(11f, g.fix(10f, null, null)) // speed left out once
        assertEquals(1.4f, g.fix(10f, 1.4f, 0.3f)) // crawling in traffic
        assertEquals(0f, g.fix(10f, 0.2f, 0.3f))
        g.lost()
        assertNull(g.fix(60f, 11f, 1f)) // has to be found again first
    }

    @Test fun coversGetSharper() {
        assertEquals("https://yt3.googleusercontent.com/abc-D_e=w1080-h1080-l90-rj", Covers.sharp("https://yt3.googleusercontent.com/abc-D_e=w120-h120-l90-rj"))
        assertEquals("https://i.ytimg.com/vi/psuRGfAaju4/maxresdefault.jpg", Covers.sharp("https://i.ytimg.com/vi/psuRGfAaju4/hq720.jpg?sqp=x&rs=y"))
        assertNull(Covers.sharp("/data/user/0/app/files/art/1.jpg"))
        assertNull(Covers.sharp("https://radio.example/logo.png"))
    }
}

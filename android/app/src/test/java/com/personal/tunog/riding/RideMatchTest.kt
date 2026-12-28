package com.personal.tunog.riding

import com.personal.tunog.youtube.YtItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RideMatchTest {
    private fun s(said: String, name: String, by: String? = null, romaji: String? = null) =
        RideMatch.score(RideMatch.Query(said), RideMatch.Name(name, by, romaji))
    private fun yes(said: String, name: String, by: String? = null, romaji: String? = null) =
        s(said, name, by, romaji).let { assertTrue("'$said' should find '$name' ($it)", it >= RideMatch.ENOUGH) }
    private fun no(said: String, name: String, by: String? = null) =
        s(said, name, by).let { assertTrue("'$said' shouldn't find '$name' by $by ($it)", it < RideMatch.ENOUGH) }
    private fun play(said: String) = RideCommands.parse(listOf(said)) as RideCommand.Play

    @Test fun findsWhatWasMeant() {
        yes("let down by radiohead", "Let Down (Remastered)", "Radiohead")
        yes("radiohead let down", "Let Down", "Radiohead")
        yes("let down by radio head", "Let Down", "Radiohead")
        yes("bohemian rapsody", "Bohemian Rhapsody", "Queen")
        yes("radio head", "Radiohead")
        yes("dont stop me now", "Don't Stop Me Now", "Queen")
        yes("it had been a long day", "It had been a long day, all you wanted was to go home", "Sleepless Driver")
        yes("zankyo sanka", "残響散歌", "Aimer", "Zankyou Sanka")
        yes("stand by me", "Stand by Me", "Ben E. King")
        yes("roadtrip", "Road Trip")
    }

    @Test fun leavesOthersAlone() {
        no("radiohead", "Let Down", "Radiohead") // the artist, not each song
        no("hotel california by eagles", "Hotel California", "Gipsy Kings")
        no("shape of you", "Shape of My Heart", "Sting")
        no("hello by adele", "Hello", "Lionel Richie")
        no("the one", "The Other", "Someone")
        no("thunderstruck", "Thunder", "Imagine Dragons")
    }

    @Test fun exactBeatsClose() {
        assertTrue(s("let down by radiohead", "Let Down", "Radiohead") > s("let down by radiohead", "Let It Down", "Radiohead"))
        assertTrue(s("viva la vida", "Viva la Vida") > s("viva la vida", "Viva la Vida or Death and All His Friends"))
    }

    @Test fun understandsCommands() {
        assertEquals(RideCommand.Play("let down by radiohead", false, null), play("Play Let Down by Radiohead"))
        assertEquals(RideCommand.Play("let down", false, null, true), play("play Let Down on YouTube"))
        assertEquals(RideCommand.Play("let down", false, null, true), play("search YouTube for Let Down"))
        assertEquals(RideCommand.Play("road trip", true, RideCommand.Kind.Playlist), play("shuffle playlist road trip"))
        assertEquals(RideCommand.Play("road trip", true, RideCommand.Kind.Playlist, true), play("shuffle my YouTube playlist road trip"))
        assertEquals(RideCommand.Play("road trip", false, RideCommand.Kind.Playlist), play("play my road trip playlist"))
        assertEquals(RideCommand.Play("queen", false, RideCommand.Kind.Artist), play("play songs by Queen"))
        // a wrong first guess doesn't spoil it
        assertEquals(RideCommand.Play("queen", false, null), RideCommands.parse(listOf("lay queen", "play queen")))
    }

    @Test fun otherCommandsStillWork() {
        fun p(s: String) = RideCommands.parse(listOf(s))
        assertEquals(RideCommand.Navigate("mall of asia"), p("navigate to the Mall of Asia"))
        assertEquals(RideCommand.StopRoute, p("I'm done with the route"))
        assertEquals(RideCommand.Next, p("next song"))
        assertEquals(RideCommand.WhatsPlaying, p("what's playing"))
        assertEquals(RideCommand.Resume, p("play"))
        assertTrue(p("shuffle") is RideCommand.Play)
        assertTrue(p("good morning") is RideCommand.Unknown)
    }

    @Test fun avoidsOddVersions() {
        fun yt(t: String, c: String) = YtItem(t, t, c, 200, null)
        val found = listOf(yt("Let Down (Live)", "Radiohead"), yt("Let Down (Remastered)", "Radiohead"), yt("Let Down (Cover)", "Someone"))
        assertEquals("Let Down (Remastered)", RideMusic.pick("let down by radiohead", found).title)
        assertEquals("Let Down (Live)", RideMusic.pick("let down live by radiohead", found).title)
    }
}

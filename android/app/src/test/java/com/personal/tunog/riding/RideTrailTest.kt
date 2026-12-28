package com.personal.tunog.riding

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RideTrailTest {
    private fun text(f: String) = javaClass.getResource("/$f")!!.readText()
    private val trail = JSONObject(text("shaky_trail.json")).getJSONArray("shape").let { a -> (0 until a.length()).map { a.getJSONObject(it).run { LatLon(getDouble("lat"), getDouble("lon")) } } }
    private val turns = RideRoute.readMatch(text("matched_trail.json"), trail)
    private val office = SavedRoute("1", "Office", 1L, trail, turns, 3000.0, true)
    private fun tmp(): File = Files.createTempDirectory("routes").toFile().apply { deleteOnExit() }

    @Test fun aShakyTrailGetsItsTurns() {
        assertTrue("${turns.size}", turns.size in 12..18)
        assertEquals(office.whole.turnAt.sorted(), office.whole.turnAt.toList())
        assertEquals("arrive", turns.last().type)
        assertTrue(turns.any { it.road.isNotBlank() })
    }

    @Test fun savingLosesNothing() {
        val b = SavedRoute.of(JSONObject(office.toJson().toString()))
        assertEquals(office.path.size, b.path.size)
        assertTrue(office.path.indices.all { RideRoute.distance(office.path[it], b.path[it]) < 0.5 })
        assertEquals(office.turns.map { it.spoken() }, b.turns.map { it.spoken() })
        assertEquals(office.name, b.name)
    }

    @Test fun joinsInTheRightPlace() {
        assertEquals(0.0, office.join(trail.first()).along, 1.0)
        assertEquals("at the far end: ride to the start", 0.0, office.join(trail.last()).along, 1.0)
        val mid = trail[trail.size / 2]
        val spot = office.join(mid)
        assertTrue(spot.along in office.meters * 0.3..office.meters * 0.7)
        val r = office.from(mid, spot, null)
        assertEquals(office.meters - spot.along, r.length, 50.0)
        assertTrue(r.turns.size < office.turns.size)
        assertEquals(spot.along + 1000, r.ownAlong(1000.0), 50.0)
        // once ridden, it isn't sent back to an earlier part
        assertTrue(office.join(trail[trail.size / 4], after = spot.along).along >= spot.along)
    }

    @Test fun aRoundTripStartsAtItsStart() {
        val loop = SavedRoute("2", "Loop", 1L, trail + trail.reversed().drop(1), emptyList(), 100.0, false)
        val r = loop.from(trail.first(), loop.join(trail.first()), null)
        assertEquals(loop.meters, r.length, 20.0)
        assertTrue(r.spot(trail[5], 0.0)!!.along < 500)
        assertEquals("arrive", r.turns.single().type)
    }

    @Test fun recordsAndSurvivesACrash() {
        val f = File(tmp(), "recording.txt")
        val a = RideRecorder.start(f)
        var t = 0L
        for (p in trail) { a.add(p, 10f, t); t += 1500 }
        assertFalse(a.add(LatLon(0.0, 0.0), 80f, t)) // too vague to use
        assertFalse(a.add(a.path.last(), 5f, t)) // standing still
        f.appendText("14.5,12") // cut off in the middle of writing
        val b = RideRecorder.resume(f)!!
        assertEquals(a.size, b.size)
        assertEquals(a.meters, b.meters, 1.0)
        assertEquals(0, b.gaps)
    }

    @Test fun theBookKeepsNamesApart() = runBlocking {
        val dir = tmp()
        val book = RouteBook(dir)
        book.put(office)
        assertEquals("Office 2", book.free("Office"))
        assertEquals("Office", book.free("Office", except = "1"))
        assertEquals("1", book.find("office")?.id)
        assertNull(book.find("tagaytay"))
        assertNull(book.find("office depot makati", exactly = true))
        assertEquals("Office", RouteBook(dir).also { it.load() }.routes.value.single().name)
        book.delete("1")
        assertTrue(RouteBook(dir).also { it.load() }.routes.value.isEmpty())
    }

    @Test fun understandsRouteCommands() {
        fun p(s: String) = RideCommands.parse(listOf(s))
        for (s in listOf("record", "record this route", "start recording", "start recording my route", "record my ride")) assertEquals(s, RideCommand.Record, p(s))
        for (s in listOf("stop recording", "save route", "save this route", "stop recording the route", "finish recording")) assertEquals(s, RideCommand.SaveRoute(null), p(s))
        assertEquals(RideCommand.SaveRoute("office"), p("Save it as Office"))
        assertEquals(RideCommand.SaveRoute("coffee with mark"), p("stop recording and save it as coffee with Mark"))
        for (s in listOf("follow my office route", "take my route to the office", "my office route", "my route to the office", "ride the office route")) assertEquals(s, RideCommand.FollowRoute("office"), p(s))
        // what these meant before
        assertEquals(RideCommand.StopRoute, p("stop the route"))
        assertEquals(RideCommand.StopRoute, p("end route"))
        assertEquals(RideCommand.Navigate("office"), p("take me to the office"))
        assertEquals(RideCommand.Navigate("route 66 diner"), p("take me to Route 66 Diner"))
        assertEquals(RideCommand.Pause, p("stop"))
        assertEquals(RideCommand.Play("save your tears", false, null), p("play Save Your Tears"))
        assertEquals(RideCommand.Play("take on me", false, null), p("play Take On Me"))
    }
}

package com.personal.tunog.riding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RideRouteTest {
    private val end = Place("Alabang Town Center", "", LatLon(14.4236, 121.0290))
    private val r = RideRoute.read(javaClass.getResource("/scooter_route.json")!!.readText(), end, false)

    @Test fun theWayGoesFromStartToEnd() {
        assertTrue(RideRoute.distance(r.path.first(), LatLon(14.6566, 121.0300)) < 200)
        assertTrue(RideRoute.distance(r.path.last(), end.at) < 200)
        assertEquals(r.meters, r.length, r.meters * 0.01) // the line decoded right
    }

    @Test fun turnsLieOnTheWayInOrder() {
        for (t in r.turns) assertTrue("${t.at} is off the way", r.path.minOf { RideRoute.distance(it, t.at) } < 15)
        assertEquals(r.turnAt.sorted(), r.turnAt.toList())
        assertEquals("arrive", r.turns.last().type)
    }

    @Test fun turnsAreSaidClearly() {
        val said = r.turns.map { it.spoken() }
        assertFalse(r.turns.any { it.type.startsWith("exit r") })
        assertTrue(said.any { "EDSA" in it })
        assertFalse(said.any { "/" in it })
    }
}

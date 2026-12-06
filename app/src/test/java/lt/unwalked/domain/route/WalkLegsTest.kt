package lt.unwalked.domain.route

import lt.unwalked.domain.recommendation.PlaceCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkLegsTest {
    private val lat = 54.6872
    private val lon = 25.2797
    private val metresPerLat = 111_320.0

    private fun at(north: Double, east: Double = 0.0) = LatLon(lat + north / metresPerLat, lon + east / (metresPerLat * Math.cos(Math.toRadians(lat))))

    private fun place(id: Long, north: Double, east: Double = 10.0) = at(north, east).let { PlaceCandidate(id, "Place $id", "park", it.lat, it.lon, id) }

    private val out = (0..20).map { at(it * 50.0) }
    private val path = out + out.reversed().drop(1)
    private val far = place(1, 900.0)
    private val near = place(2, 400.0)

    private fun walk(stops: List<PlaceCandidate>) = WalkRoute(path, 2_000.0, 25, RouteShape.Loop, 0, 0, 0, stops, stops)

    @Test
    fun stopsFollowTheWalkingOrder() {
        assertEquals(listOf(near, far), WalkLegs.stops(path, listOf(far, near)))
    }

    @Test
    fun crowdedAndDistantPlacesAreLeftOut() {
        assertEquals(listOf(near), WalkLegs.stops(path, listOf(near, place(3, 420.0), place(4, 700.0, 100.0))))
    }

    @Test
    fun theFirstLegGoesOutAndNotBack() {
        val leg = WalkLegs.current(walk(listOf(near, far)))
        assertEquals(400.0, leg.metres, 2.0)
        assertEquals(near, leg.place)
        assertEquals(path.last(), leg.later.last())
    }

    @Test
    fun theWalkedPartIsDropped() {
        assertEquals(280.0, WalkLegs.current(WalkLegs.advance(walk(listOf(near)), at(120.0, 10.0))).metres, 2.0)
    }

    @Test
    fun aPositionFarFromTheLegKeepsTheWholeLeg() {
        assertEquals(400.0, WalkLegs.current(WalkLegs.advance(walk(listOf(near)), at(200.0, 300.0))).metres, 2.0)
    }

    @Test
    fun arrivingOpensTheNextLeg() {
        val arrived = WalkLegs.advance(walk(listOf(near, far)), at(385.0))
        val leg = WalkLegs.current(arrived)
        assertEquals(1, arrived.reached)
        assertEquals(far, leg.place)
        assertEquals(2, leg.number)
        assertEquals(500.0, leg.metres, 2.0)
    }

    @Test
    fun theWayBackIsNotMistakenForTheWayOut() {
        val walk = walk(listOf(near, far))
        assertSame(walk, WalkLegs.advance(walk, at(900.0)))
    }

    @Test
    fun theLastStretchLeadsToTheEnd() {
        val leg = WalkLegs.current(WalkLegs.next(WalkLegs.next(walk(listOf(near, far)))))
        assertNull(leg.place)
        assertEquals(1_100.0, leg.metres, 2.0)
        assertEquals(path.last(), leg.path.last())
    }

    @Test
    fun theLeftDistanceOnlyShrinksOnAnOutAndBackRoute() {
        var walk = walk(emptyList())
        var left = WalkLegs.current(walk).metres
        for (step in (0..1_000 step 20) + (980 downTo 0 step 20)) {
            walk = WalkLegs.advance(walk, at(step.toDouble(), 6.0))
            val now = WalkLegs.current(walk).metres
            assertTrue(now <= left + 0.1)
            left = now
        }
        assertTrue(left < 30)
    }
}

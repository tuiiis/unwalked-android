package lt.ehu.unwalked.domain.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleMapsLinkTest {
    private fun route(path: List<LatLon>) = WalkRoute(path, 1000.0, 12, RouteShape.OneWay, 0, 0, 0)

    @Test
    fun opensAWalkingRouteFromStartToEnd() {
        val link = GoogleMapsLink.of(route(listOf(LatLon(54.68, 25.28), LatLon(54.69, 25.29))))

        assertEquals("https://www.google.com/maps/dir/?api=1&origin=54.680000,25.280000&destination=54.690000,25.290000&travelmode=walking", link)
    }

    @Test
    fun keepsAtMostEightStopsAlongALongPath() {
        val path = List(200) { LatLon(54.68 + it * 0.0001, 25.28) }

        val stops = GoogleMapsLink.of(route(path))!!.substringAfter("waypoints=").substringBefore("&").split("%7C")

        assertEquals(GoogleMapsLink.MAX_STOPS, stops.size)
        assertTrue(stops.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun noLinkWithoutAPath() {
        assertNull(GoogleMapsLink.of(route(listOf(LatLon(54.68, 25.28)))))
    }
}

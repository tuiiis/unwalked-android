package lt.ehu.unwalked.core.ui.map

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import lt.ehu.unwalked.domain.route.LatLon
import lt.ehu.unwalked.domain.tracking.GeoMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteLineTest {
    private val metresPerLon = GeoMath.METRES_PER_LAT * 0.5781

    private fun at(east: Double, north: Double) = LatLon(54.6872 + north / GeoMath.METRES_PER_LAT, 25.2797 + east / metresPerLon)

    private val zigzag = listOf(at(0.0, 0.0), at(60.0, 0.0), at(60.0, 6.0), at(68.0, 6.0), at(68.0, 14.0), at(120.0, 14.0), at(120.0, 80.0))

    private fun sharpestTurn(line: List<LatLon>): Double =
        line.zipWithNext().map { (a, b) -> atan2((b.lat - a.lat) * GeoMath.METRES_PER_LAT, (b.lon - a.lon) * metresPerLon) }
            .zipWithNext()
            .maxOf { (a, b) -> abs(b - a).let { minOf(it, 2 * PI - it) } } * 180 / PI

    @Test
    fun shortSharpTurnsAreRounded() {
        assertEquals(90.0, sharpestTurn(zigzag), 1.0)
        val turn = sharpestTurn(StreetGlow.routeLine(zigzag))
        assertTrue("sharpest turn is $turn degrees", turn < 30.0)
    }

    @Test
    fun endsStayAndTheLineKeepsToThePath() {
        val line = StreetGlow.routeLine(zigzag)
        assertEquals(zigzag.first(), line.first())
        assertEquals(zigzag.last(), line.last())
        zigzag.forEach { corner -> assertTrue(line.minOf { GeoMath.distanceMeters(it.lat, it.lon, corner.lat, corner.lon) } < 12.0) }
    }
}

package lt.unwalked.core.ui.map

import lt.unwalked.domain.route.LatLon
import org.junit.Assert.assertEquals
import org.junit.Test

class MapAreaTest {
    private val vilnius = List(6) { LatLon(54.68 + it * 0.01, 25.28) }
    private val krakow = List(2) { LatLon(50.06, 19.94 + it * 0.01) }

    @Test
    fun aTripToAnotherCityDoesNotZoomTheMapOut() = assertEquals(vilnius, MapArea.main(krakow + vilnius))

    @Test
    fun nothingToShowStaysEmpty() = assertEquals(emptyList<LatLon>(), MapArea.main(emptyList()))
}

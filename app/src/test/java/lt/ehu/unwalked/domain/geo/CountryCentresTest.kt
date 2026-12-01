package lt.ehu.unwalked.domain.geo

import lt.ehu.unwalked.domain.route.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CountryCentresTest {
    @Test
    fun takesTheFirstCountryItKnows() {
        assertEquals(LatLon(52.2297, 21.0122), CountryCentres.first(listOf(null, "", "zz", "pl", "lt")))
    }

    @Test
    fun nothingWhenNoCountryIsKnown() {
        assertNull(CountryCentres.first(listOf(null, "", "ZZ")))
    }
}

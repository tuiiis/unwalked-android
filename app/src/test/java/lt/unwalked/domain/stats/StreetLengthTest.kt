package lt.unwalked.domain.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class StreetLengthTest {
    @Test
    fun cellsBecomeKilometresOfStreet() {
        assertEquals(100.3, StreetLength.kilometres(2711), 0.05)
        assertEquals("~1.6 km", StreetLength.about(42))
        assertEquals("~100 km", StreetLength.about(2711))
    }

    @Test
    fun onlyShortDistancesShowADecimal() {
        assertEquals("0.0 km", StreetLength.text(0.0))
        assertEquals("9.9 km", StreetLength.text(9.94))
        assertEquals("10 km", StreetLength.text(9.96))
    }

    @Test
    fun aShortNumberIsRoundedToWholeKilometresOrHundredsOfMetres() {
        assertEquals("~6" to "km", StreetLength.rounded(154))
        assertEquals("~200" to "m", StreetLength.rounded(6))
        assertEquals("~900" to "m", StreetLength.rounded(25))
        assertEquals("~1" to "km", StreetLength.rounded(26))
    }
}

package lt.unwalked.data.photos

import org.junit.Assert.assertEquals
import org.junit.Test

class SeasonTest {
    @Test
    fun readsTheMonthAPhotoWasTaken() {
        assertEquals(Season.Summer, Season.from("2019-07-14 12:30:05", VILNIUS))
        assertEquals(Season.Summer, Season.from("2019:06:14 12:30:05", VILNIUS))
        assertEquals(Season.Green, Season.from("2019-05-02", VILNIUS))
        assertEquals(Season.Unclear, Season.from("2019-10-02", VILNIUS))
        assertEquals(Season.Bare, Season.from("2019-01-02", VILNIUS))
    }

    @Test
    fun anUnknownDateIsUnclear() {
        listOf(null, "", "2014", "circa 1900", "2019-00-00").forEach { assertEquals(Season.Unclear, Season.from(it, VILNIUS)) }
    }

    @Test
    fun summerIsInJanuaryBelowTheEquator() {
        assertEquals(Season.Summer, Season.from("2019-01-14", SYDNEY))
        assertEquals(Season.Bare, Season.from("2019-07-14", SYDNEY))
    }

    @Test
    fun readsAWrittenDate() {
        assertEquals(Season.Summer, Season.from("Taken on 20 July 2024", VILNIUS))
        assertEquals(Season.Bare, Season.from("12 February 2010", VILNIUS))
    }

    private companion object {
        const val VILNIUS = 54.7
        const val SYDNEY = -33.9
    }
}

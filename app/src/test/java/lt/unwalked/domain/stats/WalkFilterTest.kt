package lt.unwalked.domain.stats

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkFilterTest {
    private val zone = ZoneId.of("Europe/Vilnius")

    private fun walk(day: Int, hour: Int, kilometres: Double = 1.0) = Walk(LocalDateTime.of(2026, 12, day, hour, 30).atZone(zone).toInstant().toEpochMilli(), kilometres)

    @Test
    fun aDayKeepsOnlyWalksStartedOnIt() {
        val wednesdays = WalkFilter(0, Long.MAX_VALUE, weekday = DayOfWeek.WEDNESDAY)
        assertTrue(wednesdays.keeps(walk(2, 0), zone))
        assertTrue(wednesdays.keeps(walk(9, 23), zone))
        assertFalse(wednesdays.keeps(walk(3, 0), zone))
    }

    @Test
    fun aPartOfTheDayKeepsItsHoursInLocalTime() {
        val morning = WalkFilter(0, Long.MAX_VALUE, hours = 6..11)
        assertEquals(listOf(false, true, true, false), listOf(5, 6, 11, 12).map { morning.keeps(walk(2, it), zone) })
    }

    @Test
    fun walksTooShortForTheChartsAreLeftOut() {
        assertFalse(WalkFilter(0, Long.MAX_VALUE).keeps(walk(2, 10, kilometres = 0.2), zone))
    }

    @Test
    fun partsCoverTheWholeDayOnce() = assertEquals((0..23).toList(), WalkFilter.dayParts.flatten())
}

package lt.unwalked.domain.stats

import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsCalculatorTest {
    private val zone = ZoneOffset.UTC
    private val now = LocalDateTime.of(2026, 11, 21, 12, 0).toInstant(zone).toEpochMilli()
    private val calculator = StatsCalculator(childrenPerArea = 10)
    private fun day(month: Int, day: Int) = LocalDateTime.of(2026, month, day, 10, 0).toInstant(zone).toEpochMilli()

    private fun midnight(year: Int, month: Int, day: Int) = LocalDateTime.of(year, month, day, 0, 0).toInstant(zone).toEpochMilli()

    @Test
    fun periodsCoverTheLastMonthsNotTheCalendarOnes() {
        val newYear = midnight(2027, 1, 1) + 1
        val month = Periods.range(Period.Month, newYear, zone, null)
        val quarter = Periods.range(Period.Quarter, newYear, zone, null)
        val year = Periods.range(Period.Year, newYear, zone, null)

        assertEquals(listOf(midnight(2026, 12, 1), midnight(2026, 10, 1), midnight(2026, 1, 1)), listOf(month.start, quarter.start, year.start))
        assertEquals(listOf(midnight(2026, 11, 1), midnight(2026, 7, 1), midnight(2025, 1, 1)), listOf(month.previousStart, quarter.previousStart, year.previousStart))
        assertEquals(listOf("Past month", "Past 3 months", "Past 12 months"), listOf(month.title, quarter.title, year.title))
        assertEquals("Since 1 December 2026", month.subtitle)
    }

    @Test
    fun aMonthBackFromTheEndOfMarchStartsOnTheLastDayOfFebruary() {
        assertEquals(midnight(2026, 2, 28), Periods.range(Period.Month, midnight(2026, 3, 31) + 1, zone, null).start)
    }

    @Test
    fun allTimeSubtitleNamesTheFirstDay() {
        assertEquals("Since 3 March 2026", Periods.range(Period.AllTime, now, zone, day(3, 3)).subtitle)
        assertEquals("No walks recorded yet", Periods.range(Period.AllTime, now, zone, null).subtitle)
    }

    @Test
    fun countsNewCellsAndPlacesOnlyInsideThePeriod() {
        val cells = listOf(
            CellVisit(1, 100, day(10, 5), day(11, 3)),
            CellVisit(2, 100, day(11, 4), day(11, 4)),
            CellVisit(3, 200, day(11, 10), day(11, 12)),
        )
        val stays = listOf(StayVisit(day(10, 5), 7), StayVisit(day(11, 2), 7), StayVisit(day(11, 3), 8))
        val stats = calculator.calculate(Periods.range(Period.Month, now, zone, null), cells, emptyList(), stays)
        assertEquals(2, stats.newCells)
        assertEquals(3, stats.visitedCells)
        assertEquals(1, stats.newPlaces)
        assertEquals(15, stats.exploredPercent)
        assertEquals(5, stats.exploredDelta)
    }

    @Test
    fun tripsFarFromHomeDoNotLowerTheExploredShare() {
        val home = (1L..3L).map { CellVisit(it, 100, 0, 0, passes = 5) }
        val trip = (4L..8L).map { CellVisit(it, 900, 0, 0) }
        val aroundHome = StatsCalculator(childrenPerArea = 10, nearby = { area, centre -> area == centre })
        assertEquals(30, aroundHome.explored(home + trip))
        assertEquals(40, calculator.explored(home + trip))
    }

    @Test
    fun walksSplitOnLongGapsAndVehicleSpeed() {
        val start = day(11, 5)
        val walk = (0..10).map { TimedPoint(start + it * 60_000L, 54.68 + it * 0.0007, 25.28) }
        val drive = (1..5).map { TimedPoint(walk.last().time + it * 60_000L, walk.last().lat + it * 0.01, 25.28) }
        val walks = calculator.walks(walk + drive)
        assertEquals(1, walks.size)
        assertEquals(0.78, walks.single().kilometres, 0.02)
    }

    @Test
    fun gpsJitterAtHomeIsNotWalking() {
        val start = day(11, 5)
        val random = java.util.Random(3)
        val jitter = (0 until 2_000).map {
            TimedPoint(start + it * 5_000L, 54.68 + random.nextGaussian() * 0.0002, 25.28 + random.nextGaussian() * 0.0003, 20f)
        }
        assertTrue(calculator.walks(jitter).isEmpty())
    }

    @Test
    fun inaccurateFixesDoNotCount() {
        val start = day(11, 5)
        val walk = (0..10).map { TimedPoint(start + it * 60_000L, 54.68 + it * 0.0007, 25.28, 80f) }
        assertTrue(calculator.walks(walk).isEmpty())
    }

    @Test
    fun shortWalksAreNotTheLongest() {
        val start = day(11, 5)
        val points = (0..2).map { TimedPoint(start + it * 60_000L, 54.68 + it * 0.0005, 25.28) }
        assertNull(calculator.calculate(Periods.range(Period.Month, now, zone, null), emptyList(), points, emptyList()).longestWalk)
    }

    @Test
    fun emptyHistoryIsEmpty() {
        assertTrue(calculator.calculate(Periods.range(Period.Year, now, zone, null), emptyList(), emptyList(), emptyList()).isEmpty)
    }
}

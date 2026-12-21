package lt.unwalked.domain.share

import lt.unwalked.data.history.Cells
import lt.unwalked.domain.stats.CellVisit
import lt.unwalked.domain.stats.PeriodRange
import lt.unwalked.domain.stats.PeriodStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCardsTest {
    private val h3 = Cells.h3
    private val cards = ShareCards(h3)
    private val range = PeriodRange(start = 1_000, end = 2_000, previousStart = null, title = "December 2026", subtitle = "")
    private val stats = PeriodStats(newCells = 42, visitedCells = 50, newPlaces = 3, walkedKm = 12.6, exploredPercent = 10, exploredDelta = null, longestWalk = null, totalCells = 900)

    private fun visit(lat: Double, lon: Double, first: Long, last: Long): CellVisit {
        val cell = h3.latLngToCell(lat, lon, Cells.RESOLUTION)
        return CellVisit(cell, h3.cellToParent(cell, Cells.AREA_RESOLUTION), first, last)
    }

    @Test
    fun streetsInOneHexagonBecomeOneHexagon() {
        val near = listOf(visit(54.6858, 25.2877, 1_100, 1_200), visit(54.68585, 25.28775, 1_100, 1_200))

        val card = cards.card(range, stats, near, null)

        assertEquals(1, card.hexes.size)
        assertEquals(6, card.hexes.single().size)
    }

    @Test
    fun onlyStreetsWalkedInThePeriodAreShown() {
        val before = visit(54.6858, 25.2877, 100, 900)
        val during = visit(54.6950, 25.2700, 100, 1_500)

        val card = cards.card(range, stats, listOf(before, during), null)

        val hex = h3.cellToParent(during.cell, ShareCards.HEX_RESOLUTION)
        assertEquals(h3.cellToBoundary(hex).size, card.hexes.single().size)
    }

    @Test
    fun homeIsTheCentreOfTheHomeArea() {
        val home = visit(54.6858, 25.2877, 1_100, 1_200)

        val card = cards.card(range, stats, listOf(home), home.areaCell)

        val centre = h3.cellToLatLng(home.areaCell)
        assertEquals(centre.lat, card.home!!.lat, 1e-9)
        assertEquals(centre.lng, card.home.lon, 1e-9)
        assertNull(cards.card(range, stats, listOf(home), null).home)
    }

    @Test
    fun achievementNamesThePeriodAndFitsTheServerLimit() {
        assertEquals("December 2026: 42 new streets", cards.card(range, stats, emptyList(), null).achievement)
        assertEquals("Year 2026: 1 new street", ShareCards.achievement("Year 2026", 1))
        assertTrue(ShareCards.achievement("x".repeat(100), 5).length <= ShareCards.MAX_NAME)
    }
}

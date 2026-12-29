package lt.unwalked.domain.share

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import lt.unwalked.data.history.Cells
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.stats.CellVisit
import lt.unwalked.domain.stats.City
import lt.unwalked.domain.stats.CityDays
import lt.unwalked.domain.stats.CountryDays
import lt.unwalked.domain.stats.DayBand
import lt.unwalked.domain.stats.FunFact
import lt.unwalked.domain.stats.Honeycomb
import lt.unwalked.domain.stats.Landmark
import lt.unwalked.domain.stats.PeriodRange
import lt.unwalked.domain.stats.PeriodStats
import lt.unwalked.domain.stats.Travel
import lt.unwalked.domain.stats.Walk
import org.junit.Assert.assertEquals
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

        val card = cards.area(range, stats, near)

        assertEquals(1, card.hexes.size)
        assertEquals(6, card.hexes.single().outline.size)
    }

    @Test
    fun onlyStreetsWalkedInThePeriodAreShown() {
        val before = visit(54.6858, 25.2877, 100, 900)
        val during = visit(54.6950, 25.2700, 100, 1_500)

        val card = cards.area(range, stats, listOf(before, during))

        val hex = h3.cellToParent(during.cell, ShareCards.HEX_RESOLUTION)
        assertEquals(h3.cellToBoundary(hex).size, card.hexes.single().outline.size)
    }

    @Test
    fun oftenVisitedHexagonsAreMoreOpaque() {
        val often = visit(54.6858, 25.2877, 1_100, 1_200).copy(passes = 40)
        val once = visit(54.6950, 25.2700, 1_100, 1_200)

        val card = cards.area(range, stats, listOf(often, once))

        val weights = card.hexes.map { it.weight }.sorted()
        assertEquals(listOf(0f, 1f), weights)
        assertEquals(0.5f, Honeycomb.weight(7, 49), 1e-6f)
        assertEquals(1f, Honeycomb.weight(1, 1))
    }

    @Test
    fun achievementNamesThePeriodAndFitsTheServerLimit() {
        assertEquals("December 2026: ~1.6 km of new streets", cards.area(range, stats, emptyList()).achievement)
        assertEquals("Year 2026: ~0.0 km of new streets", ShareCard.Area("Year 2026", 1, 0, 0.0, emptyList()).achievement)
        assertTrue(ShareCard.Streak("x".repeat(100), 5).achievement.length <= ShareCard.MAX_NAME)
    }

    @Test
    fun onlyAchievementsWithDataBecomeCards() {
        val bare = stats.copy(exploredPercent = 0)

        val kinds = cards.cards(range, bare, emptyList()).map { it::class }

        assertEquals(listOf(ShareCard.Area::class), kinds)
    }

    @Test
    fun aSummaryLeadsAndEveryAchievementFollowsInTheOrderOfTheStatsScreen() {
        val walk = Walk(start = 1_200, kilometres = 14.2, end = 1_200 + 190 * 60_000L)
        val vilnius = City("Vilnius", "LT", 54.68, 25.28, 540_000)
        val riga = City("Riga", "LV", 56.95, 24.1, 600_000)
        val travel = Travel(listOf(CityDays(vilnius, 120), CityDays(riga, 4)), listOf(CountryDays("LT", "Lithuania", 120), CountryDays("LV", "Latvia", 4)), vilnius, 97, 4)
        val facts = listOf(
            FunFact.Distance(612.0, Landmark("the road from Vilnius to Riga", 300.0), 2.04, null),
            FunFact.BestDay(LocalDate.of(2026, 5, 3), 48),
            FunFact.TimeOfDay(DayBand.Evening, 62, List(24) { 1.0 }),
            FunFact.FavouriteDay(DayOfWeek.SATURDAY, 30, List(7) { 1.0 }),
            FunFact.Streak(12),
            FunFact.Pace(5.3, 6.4, 2.1),
        )
        val full = stats.copy(exploredPercent = 18, exploredDelta = 4, longestWalk = walk, longestPath = listOf(LatLon(54.68, 25.28), LatLon(54.69, 25.29)), facts = facts, travel = travel)

        val all = ShareCards(h3, ZoneOffset.UTC).cards(range, full, emptyList())

        assertEquals(
            listOf(
                "December 2026: ~1.6 km of new streets, 13 km walked",
                "December 2026: ~1.6 km of new streets",
                "December 2026: 18% of my area explored",
                "December 2026: 2 cities, 2 countries",
                "December 2026: 612 km on foot",
                "December 2026: a 14.2 km walk",
                "December 2026: ~1.8 km of new streets on 3 May",
                "December 2026: 12 days in a row",
                "December 2026: Evening wanderer",
                "December 2026: 5.3 km/h on average",
            ),
            all.map { it.achievement },
        )
        assertEquals(all.drop(2), (all.first() as ShareCard.Summary).highlights)
        val adventure = all.filterIsInstance<ShareCard.Adventure>().single()
        assertEquals(190, adventure.minutes)
        assertEquals(LocalDate.of(1970, 1, 1), adventure.day)
        assertEquals(DayOfWeek.SATURDAY, all.filterIsInstance<ShareCard.Rhythm>().single().day)
    }
}

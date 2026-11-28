package lt.ehu.unwalked.domain.recommendation

import org.junit.Assert.assertEquals
import org.junit.Test

class NoveltyScorerTest {
    private val home = HabitualPoint(54.6872, 25.2797)
    private val day = 24 * 60 * 60_000L
    private val now = 400 * day
    private val scorer = NoveltyScorer(areaOf = { it / 100 }, areasAround = { setOf(it - 1, it, it + 1) }, cellsPerArea = 10)

    private fun place(id: Long, category: String, northMetres: Double, cell: Long) =
        PlaceCandidate(id, "Place $id", category, home.lat + northMetres / 111_320.0, home.lon, cell)

    private fun recommendation(place: PlaceCandidate, metres: Double) =
        Recommendation(place, CategoryGroup.of(place.category), metres, 1, Hook.JustBeyond)

    @Test
    fun levelsFollowTheThresholds() {
        assertEquals(listOf(NoveltyLevel.Low, NoveltyLevel.Medium, NoveltyLevel.High), listOf(100.0, 200.0, 400.0).map(NoveltyScorer::distance))
        assertEquals(listOf(NoveltyLevel.Low, NoveltyLevel.Medium, NoveltyLevel.High), listOf(0.5, 0.2, 0.0).map(NoveltyScorer::area))
        assertEquals(listOf(NoveltyLevel.Low, NoveltyLevel.Medium, NoveltyLevel.High, NoveltyLevel.High), listOf(day, 60 * day, 200 * day, null).map(NoveltyScorer::recency))
        assertEquals(listOf(NoveltyLevel.Low, NoveltyLevel.Medium, NoveltyLevel.High), listOf(5, 1, 0).map(NoveltyScorer::category))
    }

    @Test
    fun familiarPlaceScoresLowOnEveryMeasure() {
        val cafe = place(1, "cafe", 0.0, cell = 501)
        val known = (1..3).map { place(10L + it, "cafe", 5.0 * it, cell = 502) }
        val cells = (500L..504L).map { VisitedCell(it, now - day) }
        val stays = known.map { HabitualPoint(it.lat, it.lon) }

        val novelty = scorer.score(listOf(recommendation(cafe, 50.0)), listOf(cafe) + known, NoveltyHistory(cells, stays), now).single().novelty

        assertEquals(Novelty(NoveltyLevel.Low, NoveltyLevel.Low, NoveltyLevel.Low, NoveltyLevel.Low), novelty)
    }

    @Test
    fun placeInAnUntouchedAreaScoresHigh() {
        val museum = place(1, "museum", 600.0, cell = 901)
        val cells = listOf(VisitedCell(501, now - day))

        val novelty = scorer.score(listOf(recommendation(museum, 600.0)), listOf(museum), NoveltyHistory(cells, emptyList()), now).single().novelty

        assertEquals(Novelty(NoveltyLevel.High, NoveltyLevel.High, NoveltyLevel.High, NoveltyLevel.High), novelty)
    }

    @Test
    fun recencyLooksAtNeighbouringAreas() {
        val park = place(1, "park", 300.0, cell = 601)
        val cells = listOf(VisitedCell(705, now - 90 * day))

        val novelty = scorer.score(listOf(recommendation(park, 300.0)), listOf(park), NoveltyHistory(cells, emptyList()), now).single().novelty

        assertEquals(NoveltyLevel.Medium, novelty.recency)
        assertEquals(NoveltyLevel.High, novelty.area)
    }
}

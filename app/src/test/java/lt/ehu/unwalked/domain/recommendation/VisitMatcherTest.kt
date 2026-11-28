package lt.ehu.unwalked.domain.recommendation

import lt.ehu.unwalked.domain.tracking.Stay
import org.junit.Assert.assertEquals
import org.junit.Test

class VisitMatcherTest {
    private val day = 24 * 60 * 60_000L
    private val cafe = AcceptedPlace(1, 54.6872, 25.2797, acceptedAt = 10 * day)

    private fun stayAt(northMetres: Double, start: Long) = Stay(start, start + 10 * 60_000L, cafe.lat + northMetres / 111_320.0, cafe.lon, 12)

    @Test
    fun stayNearThePlaceAfterAcceptingCountsAsVisit() {
        val check = VisitMatcher.check(listOf(cafe), listOf(stayAt(30.0, 12 * day)), now = 13 * day)
        assertEquals(VisitCheck(listOf(1L), emptyList()), check)
    }

    @Test
    fun staysTooFarTooEarlyOrTooLateDoNotCount() {
        val stays = listOf(stayAt(200.0, 12 * day), stayAt(0.0, 9 * day), stayAt(0.0, 41 * day))
        val check = VisitMatcher.check(listOf(cafe), stays, now = 20 * day)
        assertEquals(VisitCheck(emptyList(), emptyList()), check)
    }

    @Test
    fun placesWithoutVisitExpireAfterThirtyDays() {
        val check = VisitMatcher.check(listOf(cafe), emptyList(), now = 41 * day)
        assertEquals(VisitCheck(emptyList(), listOf(1L)), check)
    }
}

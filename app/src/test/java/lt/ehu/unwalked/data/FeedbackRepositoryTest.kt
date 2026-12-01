package lt.ehu.unwalked.data

import java.io.IOException
import kotlinx.coroutines.test.runTest
import lt.ehu.unwalked.core.network.NetworkModule
import lt.ehu.unwalked.core.network.SafeApiCall
import lt.ehu.unwalked.data.feedback.FeedbackAction
import lt.ehu.unwalked.data.feedback.FeedbackRepository
import lt.ehu.unwalked.domain.recommendation.CategoryGroup
import lt.ehu.unwalked.domain.recommendation.Hook
import lt.ehu.unwalked.domain.recommendation.Novelty
import lt.ehu.unwalked.domain.recommendation.NoveltyLevel
import lt.ehu.unwalked.domain.recommendation.PlaceCandidate
import lt.ehu.unwalked.domain.recommendation.Recommendation
import lt.ehu.unwalked.domain.tracking.Stay
import lt.ehu.unwalked.testing.FakeApi
import lt.ehu.unwalked.testing.FakeOutboxDao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedbackRepositoryTest {
    private val outbox = FakeOutboxDao()
    private val api = FakeApi()
    private var consent = true
    private var clock = 1_000L
    private val asked = mutableListOf<lt.ehu.unwalked.data.local.GuessedVisitEntity>()
    private val repository = FeedbackRepository(outbox, api, SafeApiCall(NetworkModule.json), consent = { consent }, now = { clock }, ask = { asked += it })
    private val novelty = Novelty(NoveltyLevel.High, NoveltyLevel.Medium, null, NoveltyLevel.Low)
    private val cafe = Recommendation(PlaceCandidate(7, "Cat Cafe", "cafe", 54.6872, 25.2797, 1), CategoryGroup.Food, 400.0, 5, Hook.JustBeyond, novelty = novelty)

    private fun stayAtCafe(start: Long) = Stay(start, start + 600_000L, 54.6872, 25.2797, 10)

    @Test
    fun sentEventsLeaveTheOutbox() = runTest {
        repository.record("nearby_new_place", FeedbackAction.Accepted, "cafe")
        assertEquals(0, outbox.entries.size)
        assertEquals("accepted", api.feedback.single().action)
    }

    @Test
    fun offlineEventsStayAndAreRetriedWithTheSameId() = runTest {
        api.failWith = IOException("offline")
        repository.record("walking_route", FeedbackAction.Dismissed, null)
        val eventId = outbox.entries.keys.single()
        api.failWith = null
        assertEquals(1, repository.flush())
        assertEquals(eventId, api.feedback.single().eventId)
    }

    @Test
    fun repeatsAnsweredWithOkAreDone() = runTest {
        api.feedbackCode = 200
        repository.record("unvisited_cell", FeedbackAction.Visited, null)
        assertEquals(0, outbox.entries.size)
    }

    @Test
    fun serverErrorKeepsTheEvent() = runTest {
        api.feedbackCode = 503
        repository.record("unvisited_cell", FeedbackAction.Visited, null)
        assertEquals(1, outbox.entries.size)
    }

    @Test
    fun noveltyLevelsTravelWithTheEvent() = runTest {
        repository.record("nearby_new_place", FeedbackAction.Dismissed, "cafe", novelty)
        val sent = api.feedback.single().novelty!!
        assertEquals(listOf("high", "medium", null, "low"), listOf(sent.distance, sent.area, sent.recency, sent.category))
    }

    @Test
    fun eventsWithoutNoveltySendNoNoveltyObject() = runTest {
        repository.record("nearby_new_place", FeedbackAction.Dismissed, "cafe")
        assertNull(api.feedback.single().novelty)
    }

    @Test
    fun stayAtAnOpenedPlaceSendsOneVisit() = runTest {
        repository.opened("nearby_new_place", cafe)
        assertEquals(1, repository.checkVisits(listOf(stayAtCafe(5_000L))))
        assertEquals(0, repository.checkVisits(listOf(stayAtCafe(5_000L))))
        val visit = api.feedback.last()
        assertEquals(listOf("opened", "visited"), api.feedback.map { it.action })
        assertEquals("high", visit.novelty!!.distance)
        assertEquals("cafe", visit.category)
    }

    @Test
    fun withoutConsentNothingIsRememberedOrSent() = runTest {
        consent = false
        repository.opened("nearby_new_place", cafe)
        assertEquals(0, repository.checkVisits(listOf(stayAtCafe(5_000L))))
        assertEquals(0, outbox.visits.size)
        assertEquals(0, api.feedback.size)
    }

    @Test
    fun consentWithdrawnAfterOpeningDropsTheVisit() = runTest {
        repository.opened("nearby_new_place", cafe)
        consent = false
        repository.checkVisits(listOf(stayAtCafe(5_000L)))
        assertEquals(listOf("opened"), api.feedback.map { it.action })
        assertEquals(0, outbox.visits.size)
    }

    @Test
    fun aGuessedVisitIsAskedOnceAndItsAnswerIsSentWithTheRating() = runTest {
        repository.opened("popular_place", cafe)
        repository.checkVisits(listOf(stayAtCafe(5_000L)))

        assertEquals(listOf(cafe.place.name), asked.map { it.name })
        repository.answer(cafe.place.id, wasThere = true, rating = 4)

        val sent = api.feedback.last()
        assertEquals("confirmed", sent.action)
        assertEquals("popular_place", sent.recommendationType)
        assertEquals(4, sent.rating)
        assertEquals("confirmed", repository.guessedVisit(cafe.place.id)!!.answer)
    }

    @Test
    fun aRejectedVisitCarriesNoRating() = runTest {
        repository.opened("closest_place", cafe)
        repository.checkVisits(listOf(stayAtCafe(5_000L)))

        repository.answer(cafe.place.id, wasThere = false, rating = 5)

        assertEquals("rejected", api.feedback.last().action)
        assertNull(api.feedback.last().rating)
    }
}

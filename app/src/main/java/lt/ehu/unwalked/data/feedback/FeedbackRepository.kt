package lt.ehu.unwalked.data.feedback

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import lt.ehu.unwalked.core.error.Outcome
import lt.ehu.unwalked.core.network.FeedbackRequest
import lt.ehu.unwalked.core.network.NoveltyRequest
import lt.ehu.unwalked.core.network.SafeApiCall
import lt.ehu.unwalked.core.network.UnwalkedApi
import lt.ehu.unwalked.data.local.FeedbackOutboxDao
import lt.ehu.unwalked.data.local.FeedbackOutboxEntity
import lt.ehu.unwalked.data.local.GuessedVisitEntity
import lt.ehu.unwalked.data.local.PendingVisitEntity
import lt.ehu.unwalked.domain.recommendation.AcceptedPlace
import lt.ehu.unwalked.domain.recommendation.Novelty
import lt.ehu.unwalked.domain.recommendation.NoveltyLevel
import lt.ehu.unwalked.domain.recommendation.Recommendation
import lt.ehu.unwalked.domain.recommendation.VisitMatcher
import lt.ehu.unwalked.domain.tracking.Stay

enum class FeedbackAction(val wire: String) { Accepted("accepted"), Dismissed("dismissed"), Visited("visited"), Opened("opened"), Confirmed("confirmed"), Rejected("rejected") }

class FeedbackRepository(
    private val outbox: FeedbackOutboxDao,
    private val api: UnwalkedApi,
    private val call: SafeApiCall,
    private val consent: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
    private val ask: (List<GuessedVisitEntity>) -> Unit = {},
) {
    val guessedVisits: Flow<List<GuessedVisitEntity>> = outbox.guessedVisits()

    suspend fun record(recommendationType: String, action: FeedbackAction, category: String?, novelty: Novelty = Novelty.Unknown, rating: Int? = null) {
        if (!consent()) return
        enqueue(recommendationType, action, category, novelty, rating)
        flush()
    }

    suspend fun guessedVisit(placeId: Long): GuessedVisitEntity? = outbox.guessedVisit(placeId)

    suspend fun answer(placeId: Long, wasThere: Boolean, rating: Int? = null) {
        val visit = outbox.guessedVisit(placeId) ?: return
        val action = if (wasThere) FeedbackAction.Confirmed else FeedbackAction.Rejected
        val stars = rating?.takeIf { wasThere && it in 1..5 }
        outbox.answer(placeId, action.wire, stars)
        record(visit.recommendationType, action, visit.category, visit.novelty(), stars)
    }

    suspend fun opened(recommendationType: String, recommendation: Recommendation) {
        if (!consent()) return
        val place = recommendation.place
        val novelty = recommendation.novelty
        outbox.awaitVisit(
            PendingVisitEntity(
                place.id,
                recommendationType,
                place.category,
                place.lat,
                place.lon,
                now(),
                novelty.distance?.wire,
                novelty.area?.wire,
                novelty.recency?.wire,
                novelty.category?.wire,
                place.name,
            ),
        )
        record(recommendationType, FeedbackAction.Opened, place.category, novelty)
    }

    suspend fun checkVisits(stays: List<Stay>): Int {
        val pending = outbox.pendingVisits()
        if (pending.isEmpty()) return 0
        val check = VisitMatcher.check(pending.map { AcceptedPlace(it.placeId, it.lat, it.lon, it.acceptedAt) }, stays, now())
        if (consent()) {
            val fresh = pending.filter { it.placeId in check.visited }.mapNotNull {
                enqueue(it.recommendationType, FeedbackAction.Visited, it.category, it.novelty())
                val guess = GuessedVisitEntity(it.placeId, it.name ?: "this place", it.recommendationType, it.category, now(), it.noveltyDistance, it.noveltyArea, it.noveltyRecency, it.noveltyCategory)
                guess.takeIf { outbox.guessed(guess) != -1L }
            }
            if (fresh.isNotEmpty()) ask(fresh)
        }
        outbox.removeVisits(check.visited + check.expired)
        if (check.visited.isNotEmpty()) flush()
        return check.visited.size
    }

    suspend fun flush(): Int {
        var sent = 0
        for (entry in outbox.pending(BATCH)) {
            val request = FeedbackRequest(entry.eventId, entry.recommendationType, entry.action, entry.category, entry.noveltyRequest(), entry.rating)
            when (val result = call { api.submitFeedback(request) }) {
                is Outcome.Success -> if (result.value.isSuccessful || result.value.code() == 400) {
                    outbox.remove(entry.eventId)
                    sent++
                } else {
                    return sent
                }

                is Outcome.Failure -> return sent
            }
        }
        return sent
    }

    private suspend fun enqueue(recommendationType: String, action: FeedbackAction, category: String?, novelty: Novelty, rating: Int? = null) {
        outbox.enqueue(
            FeedbackOutboxEntity(
                UUID.randomUUID().toString(),
                recommendationType,
                action.wire,
                category,
                now(),
                novelty.distance?.wire,
                novelty.area?.wire,
                novelty.recency?.wire,
                novelty.category?.wire,
                rating,
            ),
        )
    }

    private fun FeedbackOutboxEntity.noveltyRequest(): NoveltyRequest? =
        if (listOf(noveltyDistance, noveltyArea, noveltyRecency, noveltyCategory).all { it == null }) {
            null
        } else {
            NoveltyRequest(noveltyDistance, noveltyArea, noveltyRecency, noveltyCategory)
        }

    private fun GuessedVisitEntity.novelty() = Novelty(
        NoveltyLevel.fromWire(noveltyDistance),
        NoveltyLevel.fromWire(noveltyArea),
        NoveltyLevel.fromWire(noveltyRecency),
        NoveltyLevel.fromWire(noveltyCategory),
    )

    private fun PendingVisitEntity.novelty() = Novelty(
        NoveltyLevel.fromWire(noveltyDistance),
        NoveltyLevel.fromWire(noveltyArea),
        NoveltyLevel.fromWire(noveltyRecency),
        NoveltyLevel.fromWire(noveltyCategory),
    )

    private companion object {
        const val BATCH = 50
    }
}

package lt.unwalked.testing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.Outcome
import lt.unwalked.core.network.AreaDto
import lt.unwalked.core.network.CreateShareRequest
import lt.unwalked.core.network.CredentialsRequest
import lt.unwalked.core.network.FeedbackRequest
import lt.unwalked.core.network.GoogleLoginRequest
import lt.unwalked.core.network.LoginResponse
import lt.unwalked.core.network.PlaceDto
import lt.unwalked.core.network.PlacesByCellsRequest
import lt.unwalked.core.network.PopularPlaceDto
import lt.unwalked.core.network.RegisterResponse
import lt.unwalked.core.network.ShareDto
import lt.unwalked.core.network.UnwalkedApi
import lt.unwalked.core.network.WalkingRouteDto
import lt.unwalked.core.network.WalkingRouteRequest
import lt.unwalked.core.session.AccessToken
import lt.unwalked.data.auth.AuthRepository
import lt.unwalked.data.auth.GoogleToken
import lt.unwalked.data.local.FeedbackOutboxDao
import lt.unwalked.data.local.FeedbackOutboxEntity
import lt.unwalked.data.local.GuessedVisitEntity
import lt.unwalked.data.local.HiddenPlaceDao
import lt.unwalked.data.local.HiddenPlaceEntity
import lt.unwalked.data.local.PendingVisitEntity
import lt.unwalked.data.places.PlacesRepository
import lt.unwalked.domain.recommendation.Habits
import lt.unwalked.domain.recommendation.HabitualPoint
import lt.unwalked.domain.recommendation.HabitualSource
import lt.unwalked.domain.recommendation.PlaceCandidate
import lt.unwalked.domain.recommendation.PopularPlace
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

class FakeAuthRepository(var result: Outcome<Unit> = Outcome.Success(Unit), var crash: Exception? = null) : AuthRepository {
    val calls = mutableListOf<Pair<String, String>>()
    override val session: StateFlow<AccessToken?> = MutableStateFlow(null)
    override suspend fun signIn(email: String, password: String): Outcome<Unit> {
        crash?.let { throw it }
        return result.also { calls += email to password }
    }
    override suspend fun register(email: String, password: String): Outcome<Unit> = result.also { calls += email to password }
    var deletions = 0
    var signOuts = 0
    val googleTokens = mutableListOf<GoogleToken>()
    override suspend fun signInWithGoogle(token: GoogleToken): Outcome<Unit> = result.also { googleTokens += token }
    override suspend fun deleteAccount(): Outcome<Unit> = result.also { deletions++ }
    override fun signOut() {
        signOuts++
    }
}

class FakePlacesRepository(var result: Outcome<List<PlaceCandidate>>, var famous: Outcome<List<PopularPlace>?> = Outcome.Success(emptyList())) : PlacesRepository {
    var crash: Exception? = null
    var requestedCells: List<String> = emptyList()
    var popularAsked = 0
    var stillLooking = 0
    override suspend fun inCells(cells: List<String>, limit: Int): Outcome<List<PlaceCandidate>> {
        crash?.let { throw it }
        return result.also { requestedCells = cells }
    }
    override suspend fun near(lat: Double, lon: Double, radiusMetres: Double, limit: Int): Outcome<List<PlaceCandidate>> = result
    override suspend fun popular(lat: Double, lon: Double): Outcome<List<PopularPlace>?> = if (popularAsked++ < stillLooking) Outcome.Success(null) else famous
}

class FakeHabitualSource(var visited: Map<Long, Int>, private val centres: List<HabitualPoint>) : HabitualSource {
    val asked = mutableListOf<Long>()
    override suspend fun habitual(since: Long): Habits {
        asked += since
        return Habits(visited.keys, visited, centres)
    }
}

class FakeHiddenPlaceDao : HiddenPlaceDao {
    private val entries = MutableStateFlow<Map<Long, Long>>(emptyMap())
    override suspend fun hide(entry: HiddenPlaceEntity) {
        entries.value = entries.value + (entry.placeId to entry.hiddenUntil)
    }
    override suspend fun all() = entries.value.map { (placeId, until) -> HiddenPlaceEntity(placeId, until) }
    override fun hiddenIds(now: Long): Flow<List<Long>> = entries.map { map -> map.filterValues { it > now }.keys.toList() }
    override suspend fun unhide(placeId: Long) {
        entries.value = entries.value - placeId
    }
    override suspend fun clear() {
        entries.value = emptyMap()
    }
}

class FakeOutboxDao : FeedbackOutboxDao {
    val entries = linkedMapOf<String, FeedbackOutboxEntity>()
    override suspend fun enqueue(entry: FeedbackOutboxEntity) {
        entries.putIfAbsent(entry.eventId, entry)
    }
    override suspend fun pending(limit: Int) = entries.values.take(limit)
    override suspend fun remove(eventId: String) {
        entries.remove(eventId)
    }
    override suspend fun clearEvents() = entries.clear()
    val visits = linkedMapOf<Long, PendingVisitEntity>()
    override suspend fun awaitVisit(entry: PendingVisitEntity) {
        visits[entry.placeId] = entry
    }
    override suspend fun pendingVisits() = visits.values.toList()
    override suspend fun removeVisits(placeIds: List<Long>) {
        placeIds.forEach { visits.remove(it) }
    }
    override suspend fun clearVisits() = visits.clear()
    val guesses = MutableStateFlow<Map<Long, GuessedVisitEntity>>(emptyMap())
    override suspend fun guessed(entry: GuessedVisitEntity): Long {
        if (entry.placeId in guesses.value) return -1L
        guesses.value = guesses.value + (entry.placeId to entry)
        return entry.placeId
    }
    override fun guessedVisits(): Flow<List<GuessedVisitEntity>> = guesses.map { it.values.toList() }
    override suspend fun guessedVisit(placeId: Long) = guesses.value[placeId]
    override suspend fun answer(placeId: Long, answer: String, rating: Int?) {
        guesses.value[placeId]?.let { guesses.value = guesses.value + (placeId to it.copy(answer = answer, rating = rating)) }
    }
    override suspend fun clearGuessed() {
        guesses.value = emptyMap()
    }
}

class FakeApi(var feedbackCode: Int = 201, var failWith: Exception? = null) : UnwalkedApi {
    val feedback = mutableListOf<FeedbackRequest>()
    override suspend fun register(body: CredentialsRequest) = RegisterResponse("id")
    override suspend fun login(body: CredentialsRequest) = LoginResponse("token", "Bearer", "2030-01-01T00:00:00Z")
    override suspend fun loginWithGoogle(body: GoogleLoginRequest) = LoginResponse("token", "Bearer", "2030-01-01T00:00:00Z")
    override suspend fun deleteAccount(): Response<Unit> = Response.success(204, Unit)
    override suspend fun placesNear(lat: Double, lon: Double, radius: Double, category: String?, limit: Int?) = emptyList<PlaceDto>()
    override suspend fun placesByCells(body: PlacesByCellsRequest) = emptyList<PlaceDto>()
    override suspend fun popularPlaces(lat: Double, lon: Double): Response<List<PopularPlaceDto>> = Response.success(emptyList())
    override suspend fun ensureArea(cell: String) = AreaDto(cell, "Ready")
    override suspend fun area(cell: String) = AreaDto(cell, "Ready")
    override suspend fun walkingRoute(body: WalkingRouteRequest) = WalkingRouteDto(0.0, body.waypoints)
    override suspend fun createShare(body: CreateShareRequest) = ShareDto("id", body.achievementName, body.achievedOn, "https://example.test/s/id")

    override suspend fun deleteShare(id: String): Response<Unit> = Response.success(Unit)
    override suspend fun submitFeedback(body: FeedbackRequest): Response<Unit> {
        failWith?.let { throw it }
        feedback += body
        return if (feedbackCode in 200..299) Response.success(feedbackCode, Unit) else Response.error(feedbackCode, "".toResponseBody(null))
    }
}

val networkDown = Outcome.Failure(AppError.Network("timeout"))

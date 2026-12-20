package lt.unwalked.data.places

import com.uber.h3core.H3Core
import kotlin.math.round
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.Outcome
import lt.unwalked.core.error.map
import lt.unwalked.core.network.PlacesByCellsRequest
import lt.unwalked.core.network.SafeApiCall
import lt.unwalked.core.network.UnwalkedApi
import lt.unwalked.domain.recommendation.PlaceCandidate
import lt.unwalked.domain.recommendation.PopularPlace
import timber.log.Timber

interface PlacesRepository {
    suspend fun inCells(cells: List<String>, limit: Int): Outcome<List<PlaceCandidate>>

    suspend fun near(lat: Double, lon: Double, radiusMetres: Double, limit: Int): Outcome<List<PlaceCandidate>> = Outcome.Success(emptyList())

    suspend fun popular(lat: Double, lon: Double): Outcome<List<PopularPlace>?> = Outcome.Success(emptyList())

    suspend fun prepareAreas(cells: List<String>, wait: Boolean = true, onLoading: () -> Unit = {}, onAreaReady: suspend () -> Unit = {}) = Unit
}

class RemotePlacesRepository(
    private val api: UnwalkedApi,
    private val call: SafeApiCall,
    private val h3: H3Core,
    private val pollMillis: Long = POLL_MILLIS,
    private val known: KnownAreas = KnownAreas.InMemory(),
) : PlacesRepository {
    override suspend fun prepareAreas(cells: List<String>, wait: Boolean, onLoading: () -> Unit, onAreaReady: suspend () -> Unit) {
        val areas = cells.groupingBy { h3.h3ToString(h3.cellToParent(h3.stringToH3(it), AREA_RESOLUTION)) }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }.take(MAX_AREAS)
        val unknown = areas.filterNot(known::isReady)
        val states = coroutineScope {
            unknown.map { area ->
                async {
                    area to when (val result = call { api.ensureArea(area) }) {
                        is Outcome.Success -> result.value.status
                        is Outcome.Failure -> "unavailable: ${result.error}"
                    }
                }
            }.awaitAll().toMap()
        }
        states.filterValues { it == READY }.keys.forEach(known::markReady)
        Timber.i("Areas for %d cells: %d known, %s", cells.size, areas.size - unknown.size, states)
        var loading = states.filterValues { it == LOADING }.keys.toList()
        if (loading.isEmpty() || !wait) return
        onLoading()
        repeat(MAX_POLLS) { poll ->
            delay(pollMillis)
            val still = loading.filter { area ->
                val status = (call { api.area(area) } as? Outcome.Success)?.value?.status
                if (status == READY) known.markReady(area)
                status == LOADING
            }
            if (still.isEmpty()) {
                Timber.i("Areas ready after %d polls", poll + 1)
                return
            }
            if (still.size < loading.size) onAreaReady()
            loading = still
        }
        Timber.w("Areas still loading after %d polls: %s", MAX_POLLS, loading)
    }

    override suspend fun near(lat: Double, lon: Double, radiusMetres: Double, limit: Int): Outcome<List<PlaceCandidate>> =
        when (val result = call { api.placesNear(rounded(lat), rounded(lon), radiusMetres, limit = limit) }) {
            is Outcome.Success -> Outcome.Success(result.value.map { PlaceCandidate(it.id, it.name, it.category, it.lat, it.lon, h3.stringToH3(it.h3Cell)) })
            is Outcome.Failure -> result
        }

    override suspend fun popular(lat: Double, lon: Double): Outcome<List<PopularPlace>?> =
        when (val result = call { api.popularPlaces(rounded(lat), rounded(lon)) }) {
            is Outcome.Success -> when {
                result.value.code() == STILL_LOOKING -> Outcome.Success(null)
                result.value.isSuccessful -> Outcome.Success(result.value.body().orEmpty().map { PopularPlace(it.id, it.name, it.category, it.lat, it.lon, it.articles, it.wikipediaUrl, it.osmUrl, it.city) })
                result.value.code() == UNAVAILABLE -> Outcome.Failure(AppError.Server(null, "Wikidata did not answer."))
                else -> Outcome.Failure(AppError.Unexpected("HTTP ${result.value.code()}"))
            }

            is Outcome.Failure -> result
        }

    override suspend fun inCells(cells: List<String>, limit: Int): Outcome<List<PlaceCandidate>> {
        if (cells.isEmpty()) return Outcome.Success(emptyList())
        val results = coroutineScope {
            cells.chunked(CELLS_PER_REQUEST).map { chunk -> async { call { api.placesByCells(PlacesByCellsRequest(chunk, limit = limit)) } } }.awaitAll()
        }
        val found = results.flatMap { result ->
            (result as? Outcome.Success)?.value.orEmpty().map { PlaceCandidate(it.id, it.name, it.category, it.lat, it.lon, h3.stringToH3(it.h3Cell)) }
        }
        val failure = results.firstNotNullOfOrNull { it as? Outcome.Failure }
        if (found.isEmpty() && failure != null) return failure
        return Outcome.Success(found.distinctBy { it.id })
    }

    private fun rounded(degrees: Double): Double = round(degrees * POSITION_STEPS_PER_DEGREE) / POSITION_STEPS_PER_DEGREE

    private companion object {
        const val POSITION_STEPS_PER_DEGREE = 1_000.0
        const val AREA_RESOLUTION = 5
        const val STILL_LOOKING = 202
        const val UNAVAILABLE = 503
        const val MAX_AREAS = 7
        const val CELLS_PER_REQUEST = 100
        const val MAX_POLLS = 36
        const val POLL_MILLIS = 5_000L
        const val LOADING = "Loading"
        const val READY = "Ready"
    }
}

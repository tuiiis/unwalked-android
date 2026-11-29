package lt.ehu.unwalked.data.places

import com.uber.h3core.H3Core
import kotlinx.coroutines.delay
import lt.ehu.unwalked.core.error.Outcome
import lt.ehu.unwalked.core.error.map
import lt.ehu.unwalked.core.network.PlacesByCellsRequest
import lt.ehu.unwalked.core.network.SafeApiCall
import lt.ehu.unwalked.core.network.UnwalkedApi
import lt.ehu.unwalked.domain.recommendation.PlaceCandidate
import timber.log.Timber

interface PlacesRepository {
    suspend fun inCells(cells: List<String>, limit: Int): Outcome<List<PlaceCandidate>>

    suspend fun prepareAreas(cells: List<String>, wait: Boolean = true, onLoading: () -> Unit = {}, onAreaReady: suspend () -> Unit = {}) = Unit
}

class RemotePlacesRepository(
    private val api: UnwalkedApi,
    private val call: SafeApiCall,
    private val h3: H3Core,
    private val pollMillis: Long = POLL_MILLIS,
) : PlacesRepository {
    override suspend fun prepareAreas(cells: List<String>, wait: Boolean, onLoading: () -> Unit, onAreaReady: suspend () -> Unit) {
        val areas = cells.groupingBy { h3.h3ToString(h3.cellToParent(h3.stringToH3(it), AREA_RESOLUTION)) }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }.take(MAX_AREAS)
        val states = areas.associateWith { area ->
            when (val result = call { api.ensureArea(area) }) {
                is Outcome.Success -> result.value.status
                is Outcome.Failure -> "unavailable: ${result.error}"
            }
        }
        Timber.i("Areas for %d cells: %s", cells.size, states)
        var loading = states.filterValues { it == LOADING }.keys.toList()
        if (loading.isEmpty() || !wait) return
        onLoading()
        repeat(MAX_POLLS) { poll ->
            delay(pollMillis)
            val still = loading.filter { (call { api.area(it) } as? Outcome.Success)?.value?.status == LOADING }
            if (still.isEmpty()) {
                Timber.i("Areas ready after %d polls", poll + 1)
                return
            }
            if (still.size < loading.size) onAreaReady()
            loading = still
        }
        Timber.w("Areas still loading after %d polls: %s", MAX_POLLS, loading)
    }

    override suspend fun inCells(cells: List<String>, limit: Int): Outcome<List<PlaceCandidate>> {
        if (cells.isEmpty()) return Outcome.Success(emptyList())
        val found = mutableListOf<PlaceCandidate>()
        for (chunk in cells.chunked(CELLS_PER_REQUEST)) {
            when (val result = call { api.placesByCells(PlacesByCellsRequest(chunk, limit = limit)) }) {
                is Outcome.Success -> result.value.mapTo(found) { PlaceCandidate(it.id, it.name, it.category, it.lat, it.lon, h3.stringToH3(it.h3Cell)) }
                is Outcome.Failure -> if (found.isEmpty()) return result
            }
        }
        return Outcome.Success(found.distinctBy { it.id })
    }

    private companion object {
        const val AREA_RESOLUTION = 5
        const val MAX_AREAS = 7
        const val CELLS_PER_REQUEST = 100
        const val MAX_POLLS = 36
        const val POLL_MILLIS = 5_000L
        const val LOADING = "Loading"
    }
}

package lt.unwalked.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uber.h3core.H3Core
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import lt.unwalked.core.error.Outcome
import lt.unwalked.data.history.HistoryRepository
import lt.unwalked.data.places.PlacesRepository
import lt.unwalked.data.settings.Preferences
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.share.ShareCard
import lt.unwalked.domain.share.ShareCards
import lt.unwalked.domain.stats.FavouritePlaces
import lt.unwalked.domain.stats.Period
import lt.unwalked.domain.stats.PeriodRange
import lt.unwalked.domain.stats.PeriodStats
import lt.unwalked.domain.stats.Periods
import lt.unwalked.domain.stats.PlaceHabits
import lt.unwalked.domain.stats.StatsCalculator
import timber.log.Timber

data class StatsUiState(
    val loading: Boolean = true,
    val period: Period = Period.Month,
    val range: PeriodRange? = null,
    val stats: PeriodStats? = null,
    val longestWalkDay: String? = null,
    val places: PlaceHabits? = null,
    val cleared: List<LatLon> = emptyList(),
    val shares: List<ShareCard> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val history: HistoryRepository,
    private val calculator: StatsCalculator,
    private val preferences: Preferences,
    private val places: PlacesRepository? = null,
    private val h3: H3Core? = null,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val period = preferences.period
    private val cards = h3?.let { ShareCards(it, zone) }

    private val ranges = combine(history.cellVisits, period) { cells, selected -> Periods.range(selected, now(), zone, cells.minOfOrNull { it.firstSeen }) }

    private val base = combine(history.cellVisits, history.stayVisits, period) { cells, stays, selected ->
        val range = Periods.range(selected, now(), zone, cells.minOfOrNull { it.firstSeen })
        val stats = calculator.calculate(range, cells, history.pointsSince(range.start), stays)
        val local = calculator.aroundHome(cells)
        StatsUiState(
            loading = false,
            period = selected,
            range = range,
            stats = stats,
            longestWalkDay = stats.longestWalk?.let { StatsCalculator.dayLabel(it.start, zone) },
            cleared = h3?.let { grid -> local.filter { it.firstSeen <= range.end }.map { visit -> grid.cellToLatLng(visit.cell).let { LatLon(it.lat, it.lng) } } }.orEmpty(),
            shares = cards?.takeUnless { stats.isEmpty }?.cards(range, stats, local).orEmpty(),
        )
    }.flowOn(Dispatchers.Default)

    private val habits = combine(history.stayVisits, ranges) { stays, range -> FavouritePlaces.spots(stays, range.start, range.end) }
        .distinctUntilChanged()
        .mapLatest { spots -> placeHabits(spots) }
        .flowOn(Dispatchers.Default)

    val state: StateFlow<StatsUiState> = combine(base, habits.onStart { emit(null) }) { ui, found -> ui.copy(places = found) }
        .catch {
            Timber.e(it, "Statistics failed")
            emit(StatsUiState(loading = false))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState(period = preferences.period.value))

    fun select(value: Period) {
        preferences.setPeriod(value)
    }

    private suspend fun placeHabits(spots: List<Pair<Long, Int>>): PlaceHabits? {
        val repository = places ?: return null
        val grid = h3 ?: return null
        if (spots.isEmpty()) return null
        val found = repository.inCells(spots.map { grid.h3ToString(it.first) }, PLACE_LIMIT) as? Outcome.Success ?: return null
        return FavouritePlaces.pick(spots, found.value) { spot -> grid.cellToLatLng(spot).let { it.lat to it.lng } }
    }

    private companion object {
        const val PLACE_LIMIT = 200
    }
}

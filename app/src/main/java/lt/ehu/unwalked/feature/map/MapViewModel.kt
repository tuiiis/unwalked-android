package lt.ehu.unwalked.feature.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import lt.ehu.unwalked.core.error.AppError
import lt.ehu.unwalked.core.error.ErrorReporter
import lt.ehu.unwalked.core.error.Outcome
import lt.ehu.unwalked.core.error.launchCatching
import lt.ehu.unwalked.core.ui.map.HeatCell
import lt.ehu.unwalked.data.history.HistoryRepository
import lt.ehu.unwalked.data.route.RouteRepository
import lt.ehu.unwalked.data.settings.Preferences
import lt.ehu.unwalked.domain.route.LatLon
import lt.ehu.unwalked.domain.route.OffRoute
import lt.ehu.unwalked.domain.route.WalkRoute
import lt.ehu.unwalked.domain.stats.CellVisit
import lt.ehu.unwalked.domain.stats.Period
import lt.ehu.unwalked.domain.stats.Periods
import lt.ehu.unwalked.domain.stats.StatsCalculator
import lt.ehu.unwalked.domain.tracking.Streak
import lt.ehu.unwalked.domain.validation.WalkLength
import lt.ehu.unwalked.tracking.RecordingStatus
import lt.ehu.unwalked.tracking.RecordingStatusRules
import timber.log.Timber

data class MapSummary(val headline: String, val detail: String, val explored: Int = 0)

data class MapUiState(
    val loading: Boolean = true,
    val period: Period = Period.Year,
    val cells: List<HeatCell> = emptyList(),
    val streaks: List<Streak> = emptyList(),
    val summary: MapSummary? = null,
    val hasHistory: Boolean = false,
    val recording: RecordingStatus = RecordingStatus.Off,
    val walk: WalkRoute? = null,
    val showFindNew: Boolean = true,
    val cities: List<LatLon> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModel(
    private val history: HistoryRepository,
    private val preferences: Preferences,
    private val activeWalk: MutableStateFlow<WalkRoute?>,
    private val batterySaver: () -> Boolean,
    private val calculator: StatsCalculator,
    private val routes: RouteRepository,
    private val errors: ErrorReporter,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val period = MutableStateFlow(Period.Year)
    private val startedAt = MutableStateFlow(now())
    private val ticks = flow {
        while (true) {
            emit(now())
            delay(60_000)
        }
    }

    private val status = combine(preferences.recording, history.lastLiveFix, preferences.reminderSnoozedUntil, ticks, startedAt) { enabled, last, snoozed, time, started ->
        RecordingStatusRules.evaluate(enabled, last, started, time, batterySaver(), snoozed)
    }

    private val streaks = combine(history.cellVisits, period) { visits, selected ->
        Periods.range(selected, now(), zone, visits.minOfOrNull { it.firstSeen }).start to visits.isEmpty()
    }.distinctUntilChanged().mapLatest { (since, _) ->
        val lines = history.streaks(since)
        lines to withContext(Dispatchers.Default) { calculator.cities(lines.flatMap { it.points }).map { LatLon(it.lat, it.lon) } }
    }

    private val base = combine(history.cellVisits, period, status, activeWalk, preferences.foundSomethingNew) { visits, selected, recording, walk, found ->
        val range = Periods.range(selected, now(), zone, visits.minOfOrNull { it.firstSeen })
        val shown = visits.filter { it.lastSeen >= range.start }
        MapUiState(
            loading = false,
            period = selected,
            cells = shown.map { HeatCell(it.cell, it.passes) },
            summary = summary(visits, shown, range.title),
            hasHistory = visits.isNotEmpty(),
            recording = recording,
            walk = walk,
            showFindNew = !found,
        )
    }

    val state: StateFlow<MapUiState> = combine(base, streaks.onStart { emit(emptyList<Streak>() to emptyList()) }) { ui, (lines, cities) -> ui.copy(streaks = lines, cities = cities) }
        .catch {
            errors.log(AppError.Unexpected(it.message ?: it.javaClass.simpleName))
            emit(MapUiState(loading = false))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MapUiState())

    private val offRoute = OffRoute()
    private var rerouting = false

    init {
        viewModelScope.launchCatching(errors) {
            history.latestLiveFix.filterNotNull().distinctUntilChanged().collect { fix ->
                val walk = activeWalk.value ?: return@collect
                if (rerouting || !offRoute.update(fix, walk.path)) return@collect
                reroute(walk, LatLon(fix.lat, fix.lon))
            }
        }
    }

    private suspend fun reroute(walk: WalkRoute, from: LatLon) {
        rerouting = true
        try {
            when (val routed = routes.walking(OffRoute.rejoin(from, walk.path))) {
                is Outcome.Success -> {
                    if (activeWalk.value != walk) return
                    val metres = routed.value.metres
                    activeWalk.value = walk.copy(path = routed.value.path, metres = metres, minutes = WalkLength.minutesForMetres(metres))
                    Timber.i("Route rebuilt from %.5f, %.5f: %.0f m", from.lat, from.lon, metres)
                    errors.info("Route updated", "Walk freely") { walkFreely() }
                }

                is Outcome.Failure -> errors.log(routed.error)
            }
        } finally {
            rerouting = false
        }
    }

    fun walkFreely() {
        offRoute.reset()
        activeWalk.value = activeWalk.value?.copy(path = emptyList())
    }

    fun selectPeriod(value: Period) {
        period.value = value
    }

    fun showAtLeast(value: Period) {
        if (period.value < value) period.value = value
    }

    fun startRecording() {
        startedAt.value = now()
        preferences.setRecording(true)
    }

    fun snoozeReminder() {
        val tomorrow = Instant.ofEpochMilli(now()).atZone(zone).toLocalDate().plusDays(1).atTime(LocalTime.of(9, 0)).atZone(zone)
        preferences.snoozeReminderUntil(tomorrow.toInstant().toEpochMilli())
    }

    fun findSomethingNew() {
        preferences.setFoundSomethingNew(true)
    }

    fun endWalk() {
        offRoute.reset()
        activeWalk.value = null
    }

    private fun summary(all: List<CellVisit>, shown: List<CellVisit>, title: String): MapSummary? {
        if (all.isEmpty()) return null
        val monthStart = Periods.range(Period.Month, now(), zone, null).start
        val newThisMonth = all.count { it.firstSeen >= monthStart }
        val explored = calculator.explored(all)
        return MapSummary(
            headline = "You explored $explored% of your usual area",
            detail = "$title · ${shown.size} streets · $newThisMonth new this month",
            explored = explored,
        )
    }
}

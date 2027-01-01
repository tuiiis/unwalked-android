package lt.unwalked.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import lt.unwalked.data.history.HistoryRepository
import lt.unwalked.domain.stats.StatsCalculator
import lt.unwalked.domain.stats.Walk
import lt.unwalked.domain.stats.WalkFilter
import lt.unwalked.domain.tracking.Streak
import timber.log.Timber

data class WalksUiState(
    val loading: Boolean = true,
    val walks: List<Walk> = emptyList(),
    val chosen: Walk? = null,
    val streaks: List<Streak> = emptyList(),
) {
    val alone: Walk? get() = chosen ?: walks.singleOrNull()
}

class WalksViewModel(
    private val history: HistoryRepository,
    private val calculator: StatsCalculator,
    private val filter: WalkFilter,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {
    private val chosen = MutableStateFlow<Walk?>(null)

    val state: StateFlow<WalksUiState> = flow {
        val walks = calculator.walks(history.pointsBetween(filter.from, filter.to)).filter { filter.keeps(it, zone) }.sortedByDescending { it.start }
        val together = history.streaksDuring(walks.map { it.start..it.end })
        chosen.collect { walk ->
            val shown = WalksUiState(loading = false, walks = walks, chosen = walk, streaks = together)
            emit(shown.alone?.let { shown.copy(streaks = bright(it)) } ?: shown)
        }
    }
        .catch {
            Timber.e(it, "Walks failed")
            emit(WalksUiState(loading = false))
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WalksUiState())

    fun choose(walk: Walk?) {
        chosen.value = walk
    }

    private suspend fun bright(walk: Walk) = history.streaksDuring(listOf(walk.start..walk.end)).map { it.copy(passes = BRIGHT_PASSES) }

    private companion object {
        const val BRIGHT_PASSES = 8
    }
}

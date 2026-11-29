package lt.ehu.unwalked.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lt.ehu.unwalked.core.error.ErrorReporter
import lt.ehu.unwalked.core.error.Outcome
import lt.ehu.unwalked.data.feedback.FeedbackAction
import lt.ehu.unwalked.data.feedback.FeedbackRepository
import lt.ehu.unwalked.data.local.HiddenPlaceDao
import lt.ehu.unwalked.data.local.HiddenPlaceEntity
import lt.ehu.unwalked.data.places.PlacesRepository
import lt.ehu.unwalked.domain.recommendation.CandidateCells
import lt.ehu.unwalked.domain.recommendation.CategoryGroup
import lt.ehu.unwalked.domain.recommendation.HabitualPoint
import lt.ehu.unwalked.domain.recommendation.HabitualSource
import lt.ehu.unwalked.domain.recommendation.Interest
import lt.ehu.unwalked.domain.recommendation.NoveltySource
import lt.ehu.unwalked.domain.recommendation.Recommendation
import lt.ehu.unwalked.domain.recommendation.RecommendationEngine
import lt.ehu.unwalked.domain.recommendation.SortOrder
import timber.log.Timber

sealed interface DiscoverContent {
    data object Loading : DiscoverContent
    data object NoHistory : DiscoverContent
    data object LoadingArea : DiscoverContent
    data class Failed(val message: String) : DiscoverContent
    data class Ready(val items: List<Recommendation>, val total: Int, val radiusMetres: Double = RecommendationEngine.MAX_METRES_FROM_USUAL) : DiscoverContent
}

data class DiscoverUiState(
    val query: String = "",
    val group: CategoryGroup = CategoryGroup.All,
    val order: SortOrder = SortOrder.BestMatch,
    val content: DiscoverContent = DiscoverContent.Loading,
    val justHidden: Recommendation? = null,
    val loadingMore: Boolean = false,
)

class DiscoverViewModel(
    private val habitual: HabitualSource,
    private val places: PlacesRepository,
    private val hidden: HiddenPlaceDao,
    private val feedback: FeedbackRepository,
    private val candidates: CandidateCells,
    private val engine: RecommendationEngine,
    private val errors: ErrorReporter,
    private val now: () -> Long = System::currentTimeMillis,
    private val since: () -> Long = { 0L },
    private val novelty: NoveltySource = NoveltySource.None,
    private val checkVisits: suspend () -> Unit = {},
    private val position: suspend () -> HabitualPoint? = { null },
    private val roughPosition: suspend () -> HabitualPoint? = position,
    private val interests: StateFlow<Set<Interest>> = MutableStateFlow(emptySet()),
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val group = MutableStateFlow(CategoryGroup.All)
    private val order = MutableStateFlow(SortOrder.BestMatch)
    private val loaded = MutableStateFlow<DiscoverContent>(DiscoverContent.Loading)
    private val loadingMore = MutableStateFlow(false)
    private val justHidden = MutableStateFlow<Recommendation?>(null)
    private val all = MutableStateFlow<List<Recommendation>>(emptyList())
    private var loading: Job? = null
    private val here = MutableStateFlow<HabitualPoint?>(null)

    val state: StateFlow<DiscoverUiState> = combine(
        combine(query, group, order, here, interests) { q, g, o, h, i -> Filters(q, g, o, h, i) },
        combine(loaded, loadingMore, ::Pair),
        all,
        hidden.hiddenIds(now()),
        justHidden,
    ) { (q, g, o, h, i), (content, more), items, hiddenIds, lastHidden ->
        val visible = items.filter { it.place.id !in hiddenIds }
        DiscoverUiState(
            query = q,
            group = g,
            order = o,
            content = if (content is DiscoverContent.Ready) DiscoverContent.Ready(engine.filter(visible, q, g, o, h, i), visible.size, content.radiusMetres) else content,
            justHidden = lastHidden,
            loadingMore = more,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverUiState())

    init {
        load()
    }

    fun widen() = load(RecommendationEngine.WIDER_METRES)

    fun load(radiusMetres: Double = RecommendationEngine.MAX_METRES_FROM_USUAL) {
        loaded.value = DiscoverContent.Loading
        loading?.cancel()
        loadingMore.value = false
        loading = viewModelScope.launch {
            checkVisits()
            val started = now()
            val where = async { roughPosition() }
            val habits = habitual.habitual(since())
            if (habits.visited.isEmpty()) {
                loaded.value = DiscoverContent.NoHistory
                return@launch
            }
            val near = where.await()
            Timber.i("History and position ready in %d ms", now() - started)
            val cells = candidates.around(habits.usual, radiusMetres, habits.visited, near)
            val show: suspend () -> Unit = {
                when (val result = places.inCells(cells, LIMIT)) {
                    is Outcome.Success -> {
                        val ranked = engine.rank(result.value, habits.visited, habits.centres, emptySet(), radiusMetres)
                        all.value = novelty.withNovelty(ranked, result.value, now())
                        loaded.value = DiscoverContent.Ready(emptyList(), 0, radiusMetres)
                    }

                    is Outcome.Failure -> {
                        if (loaded.value !is DiscoverContent.Ready) loaded.value = DiscoverContent.Failed(ErrorReporter.userText(result.error))
                        errors.log(result.error)
                    }
                }
            }
            places.prepareAreas(
                cells,
                onLoading = {
                    loaded.value = DiscoverContent.LoadingArea
                    loadingMore.value = true
                },
                onAreaReady = show,
            )
            show()
            Timber.i("Places shown in %d ms", now() - started)
            loadingMore.value = false
        }
    }

    fun onQuery(value: String) {
        query.value = value
    }

    fun onGroup(value: CategoryGroup) {
        group.value = value
    }

    fun onOrder(value: SortOrder) {
        order.value = value
        if (value == SortOrder.Closest) viewModelScope.launch { here.value = position() }
    }

    fun notNow(item: Recommendation) {
        viewModelScope.launch {
            hidden.hide(HiddenPlaceEntity(item.place.id, now() + HIDE_MILLIS))
            justHidden.value = item
            feedback.record(TYPE, FeedbackAction.Dismissed, item.place.category, item.novelty)
        }
    }

    fun undoHide() {
        val item = justHidden.value ?: return
        justHidden.value = null
        viewModelScope.launch { hidden.unhide(item.place.id) }
    }

    fun dismissUndo() {
        justHidden.value = null
    }

    fun go(item: Recommendation) {
        viewModelScope.launch { feedback.accepted(TYPE, item) }
    }

    private data class Filters(val query: String, val group: CategoryGroup, val order: SortOrder, val here: HabitualPoint?, val interests: Set<Interest>)

    companion object {
        const val TYPE = "nearby_new_place"
        private const val LIMIT = 200
        private const val HIDE_MILLIS = 90L * 24 * 60 * 60_000
    }
}

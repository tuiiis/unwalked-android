package lt.ehu.unwalked.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import lt.ehu.unwalked.domain.recommendation.HabitualSource
import lt.ehu.unwalked.domain.recommendation.NoveltySource
import lt.ehu.unwalked.domain.recommendation.Recommendation
import lt.ehu.unwalked.domain.recommendation.RecommendationEngine
import lt.ehu.unwalked.domain.recommendation.SortOrder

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
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val group = MutableStateFlow(CategoryGroup.All)
    private val order = MutableStateFlow(SortOrder.BestMatch)
    private val loaded = MutableStateFlow<DiscoverContent>(DiscoverContent.Loading)
    private val justHidden = MutableStateFlow<Recommendation?>(null)
    private val all = MutableStateFlow<List<Recommendation>>(emptyList())

    val state: StateFlow<DiscoverUiState> = combine(
        combine(query, group, order) { q, g, o -> Triple(q, g, o) },
        loaded,
        all,
        hidden.hiddenIds(now()),
        justHidden,
    ) { (q, g, o), content, items, hiddenIds, lastHidden ->
        val visible = items.filter { it.place.id !in hiddenIds }
        DiscoverUiState(
            query = q,
            group = g,
            order = o,
            content = if (content is DiscoverContent.Ready) DiscoverContent.Ready(engine.filter(visible, q, g, o), visible.size, content.radiusMetres) else content,
            justHidden = lastHidden,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverUiState())

    init {
        load()
    }

    fun widen() = load(RecommendationEngine.WIDER_METRES)

    fun load(radiusMetres: Double = RecommendationEngine.MAX_METRES_FROM_USUAL) {
        loaded.value = DiscoverContent.Loading
        viewModelScope.launch {
            checkVisits()
            val habits = habitual.habitual(since())
            if (habits.visited.isEmpty()) {
                loaded.value = DiscoverContent.NoHistory
                return@launch
            }
            val cells = candidates.around(habits.usual, radiusMetres)
            places.prepareAreas(cells) { loaded.value = DiscoverContent.LoadingArea }
            when (val result = places.inCells(cells, LIMIT)) {
                is Outcome.Success -> {
                    val ranked = engine.rank(result.value, habits.visited, habits.centres, emptySet(), radiusMetres)
                    all.value = novelty.withNovelty(ranked, result.value, now())
                    loaded.value = DiscoverContent.Ready(emptyList(), 0, radiusMetres)
                }

                is Outcome.Failure -> {
                    loaded.value = DiscoverContent.Failed(ErrorReporter.userText(result.error))
                    errors.log(result.error)
                }
            }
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

    companion object {
        const val TYPE = "nearby_new_place"
        private const val LIMIT = 200
        private const val HIDE_MILLIS = 90L * 24 * 60 * 60_000
    }
}

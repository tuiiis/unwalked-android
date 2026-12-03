package lt.ehu.unwalked.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.stateIn
import lt.ehu.unwalked.core.error.ErrorReporter
import lt.ehu.unwalked.core.error.Outcome
import lt.ehu.unwalked.core.error.launchCatching
import lt.ehu.unwalked.data.feedback.FeedbackAction
import lt.ehu.unwalked.data.feedback.FeedbackRepository
import lt.ehu.unwalked.data.local.HiddenPlaceDao
import lt.ehu.unwalked.data.local.HiddenPlaceEntity
import lt.ehu.unwalked.data.places.PlacesRepository
import lt.ehu.unwalked.domain.recommendation.CandidateCells
import lt.ehu.unwalked.domain.recommendation.CategoryGroup
import lt.ehu.unwalked.domain.recommendation.HabitualPoint
import lt.ehu.unwalked.domain.recommendation.HabitualSource
import lt.ehu.unwalked.domain.recommendation.Hook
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

enum class DiscoverTab {
    ForYou,
    Popular,
    NewForYou,
}

data class DiscoverUiState(
    val tab: DiscoverTab = DiscoverTab.ForYou,
    val tabs: List<DiscoverTab> = DiscoverTab.entries - DiscoverTab.NewForYou,
    val city: String? = null,
    val query: String = "",
    val groups: Set<CategoryGroup> = emptySet(),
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
    private val sinceChanges: Flow<Long> = emptyFlow(),
    private val dataChanges: Flow<Int> = emptyFlow(),
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val groups = MutableStateFlow(interests.value.map { it.group }.toSet())
    private val order = MutableStateFlow(SortOrder.BestMatch)
    private val loaded = MutableStateFlow<DiscoverContent>(DiscoverContent.Loading)
    private val loadingMore = MutableStateFlow(false)
    private val justHidden = MutableStateFlow<Recommendation?>(null)
    private val all = MutableStateFlow<List<Recommendation>>(emptyList())
    private val tab = MutableStateFlow(DiscoverTab.ForYou)
    private val closest = MutableStateFlow<DiscoverContent>(DiscoverContent.Loading)
    private val closestItems = MutableStateFlow<List<Recommendation>>(emptyList())
    private val popular = MutableStateFlow<DiscoverContent>(DiscoverContent.Loading)
    private val popularItems = MutableStateFlow<List<Recommendation>>(emptyList())
    private val city = MutableStateFlow<String?>(null)
    private var popularLoaded = false
    private var visited: Set<Long> = emptySet()
    private var origin: HabitualPoint? = null
    private var opened: Recommendation? = null
    private var loading: Job? = null
    private val here = MutableStateFlow<HabitualPoint?>(null)
    private var loadedSince: Long? = null

    val state: StateFlow<DiscoverUiState> = combine(
        combine(query, groups, order, here, interests) { q, g, o, h, i -> Filters(q, g, o, h, i) },
        combine(tab, loaded, closest, popular, combine(loadingMore, city, ::Pair)) { t, fresh, near, famous, (more, town) ->
            val content = when (t) {
                DiscoverTab.ForYou -> mixed(fresh, near, famous)
                DiscoverTab.Popular -> famous
                DiscoverTab.NewForYou -> fresh
            }
            Shown(t, content, more && (t == DiscoverTab.NewForYou || t == DiscoverTab.ForYou), town, fresh != DiscoverContent.NoHistory)
        },
        combine(tab, all, closestItems, popularItems) { t, fresh, near, famous ->
            when (t) {
                DiscoverTab.ForYou -> fresh + near + famous.filterNot { candidates.walked(it.place.lat, it.place.lon, visited) }
                DiscoverTab.Popular -> famous
                DiscoverTab.NewForYou -> fresh
            }
        },
        hidden.hiddenIds(now()),
        justHidden,
    ) { (q, g, o, h, i), shown, items, hiddenIds, lastHidden ->
        val visible = items.filter { it.place.id !in hiddenIds }
        val content = shown.content
        val more = shown.loadingMore
        val total = if (shown.tab == DiscoverTab.ForYou) engine.mix(visible, "", emptySet(), o, origin).size else visible.size
        val ready = {
            if (shown.tab == DiscoverTab.ForYou) engine.mix(visible, q, g, o, origin, h, i) else engine.filter(visible, q, g, o, h, i)
        }
        DiscoverUiState(
            tab = shown.tab,
            tabs = if (shown.withHistory) DiscoverTab.entries else DiscoverTab.entries - DiscoverTab.NewForYou,
            city = shown.city,
            query = q,
            groups = g,
            order = o,
            content = when {
                content !is DiscoverContent.Ready -> content
                total == 0 && more -> DiscoverContent.LoadingArea
                else -> DiscoverContent.Ready(ready(), total, content.radiusMetres)
            },
            justHidden = lastHidden,
            loadingMore = more,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverUiState())

    init {
        load()
        viewModelScope.launchCatching(errors) { sinceChanges.collect { if (it != loadedSince) load() } }
        viewModelScope.launchCatching(errors) { dataChanges.drop(1).collect { restart() } }
        viewModelScope.launchCatching(errors) { interests.drop(1).collect { chosen -> groups.value = chosen.map { it.group }.toSet() } }
    }

    private fun restart() {
        tab.value = DiscoverTab.ForYou
        all.value = emptyList()
        closestItems.value = emptyList()
        popularItems.value = emptyList()
        popular.value = DiscoverContent.Loading
        city.value = null
        popularLoaded = false
        visited = emptySet()
        opened = null
        load()
    }

    fun onTab(value: DiscoverTab) {
        tab.value = value
        if ((value == DiscoverTab.Popular || value == DiscoverTab.ForYou) && !popularLoaded) loadPopular()
    }

    fun retry() = when (tab.value) {
        DiscoverTab.Popular -> loadPopular()
        DiscoverTab.NewForYou, DiscoverTab.ForYou -> load()
    }

    private fun mixed(fresh: DiscoverContent, near: DiscoverContent, famous: DiscoverContent): DiscoverContent = when {
        listOf(fresh, near, famous).any { it is DiscoverContent.Ready } -> DiscoverContent.Ready(emptyList(), 0, RecommendationEngine.MIX_METRES)
        fresh == DiscoverContent.Loading || near == DiscoverContent.Loading -> DiscoverContent.Loading
        fresh == DiscoverContent.LoadingArea -> fresh
        else -> near
    }

    private fun loadClosest() {
        closest.value = DiscoverContent.Loading
        viewModelScope.launchCatching(errors, onFailure = { closest.value = DiscoverContent.Failed(ErrorReporter.userText(it)) }) {
            val from = roughPosition() ?: position()
            if (from == null) {
                closest.value = DiscoverContent.Failed("Turn on location to see places near you.")
                return@launchCatching
            }
            origin = from
            when (val result = places.near(from.lat, from.lon, CLOSEST_METRES, LIMIT)) {
                is Outcome.Success -> {
                    closestItems.value = engine.near(result.value, from, visited)
                    closest.value = DiscoverContent.Ready(emptyList(), 0, CLOSEST_METRES)
                }

                is Outcome.Failure -> {
                    closest.value = DiscoverContent.Failed(ErrorReporter.userText(result.error))
                    errors.log(result.error)
                }
            }
        }
    }

    private fun loadPopular() {
        popularLoaded = true
        popular.value = DiscoverContent.Loading
        viewModelScope.launchCatching(errors, onFailure = { popular.value = DiscoverContent.Failed(ErrorReporter.userText(it)) }) {
            val from = roughPosition() ?: position()
            if (from == null) {
                popular.value = DiscoverContent.Failed("Turn on location to see well known places around you.")
                return@launchCatching
            }
            repeat(POPULAR_TRIES) {
                when (val result = places.popular(from.lat, from.lon)) {
                    is Outcome.Success -> {
                        val found = result.value
                        if (found == null) {
                            popular.value = DiscoverContent.LoadingArea
                            delay(POPULAR_RETRY_MILLIS)
                            return@repeat
                        }
                        popularItems.value = engine.popular(found, from)
                        city.value = found.firstNotNullOfOrNull { it.city }
                        popular.value = DiscoverContent.Ready(emptyList(), 0, 0.0)
                        return@launchCatching
                    }

                    is Outcome.Failure -> {
                        popular.value = DiscoverContent.Failed("Well known places are not available right now. Try again in a minute.")
                        errors.log(result.error)
                        return@launchCatching
                    }
                }
            }
            popular.value = DiscoverContent.Failed("Finding well known places takes longer than usual. Try again in a minute.")
        }
    }

    fun widen() = load(RecommendationEngine.WIDER_METRES)

    fun load(radiusMetres: Double = RecommendationEngine.MAX_METRES_FROM_USUAL) {
        val from = since()
        loadedSince = from
        loaded.value = DiscoverContent.Loading
        loading?.cancel()
        loadingMore.value = false
        loading = viewModelScope.launchCatching(
            errors,
            onFailure = {
                loadingMore.value = false
                loaded.value = DiscoverContent.Failed(ErrorReporter.userText(it))
            },
        ) {
            checkVisits()
            val started = now()
            val where = async { roughPosition() }
            val habits = habitual.habitual(from)
            visited = habits.visited
            loadClosest()
            if (tab.value == DiscoverTab.ForYou && (!popularLoaded || popular.value is DiscoverContent.Failed)) loadPopular()
            if (habits.visited.isEmpty()) {
                all.value = emptyList()
                loaded.value = DiscoverContent.NoHistory
                return@launchCatching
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
        groups.value = when (value) {
            CategoryGroup.All -> emptySet()
            in groups.value -> groups.value - value
            else -> groups.value + value
        }
    }

    fun onOrder(value: SortOrder) {
        order.value = value
        if (value == SortOrder.Closest) viewModelScope.launchCatching(errors) { here.value = position() }
    }

    fun notNow(item: Recommendation) {
        viewModelScope.launchCatching(errors) {
            hidden.hide(HiddenPlaceEntity(item.place.id, now() + HIDE_MILLIS))
            justHidden.value = item
            feedback.record(studyType(item), FeedbackAction.Dismissed, item.place.category, item.novelty)
        }
    }

    fun undoHide() {
        val item = justHidden.value ?: return
        justHidden.value = null
        viewModelScope.launchCatching(errors) { hidden.unhide(item.place.id) }
    }

    fun dismissUndo() {
        justHidden.value = null
    }

    fun go(item: Recommendation) {
        opened = item
        viewModelScope.launchCatching(errors) { feedback.opened(studyType(item), item) }
    }

    fun routed() {
        val item = opened ?: return
        viewModelScope.launchCatching(errors) { feedback.record(studyType(item), FeedbackAction.Accepted, item.place.category, item.novelty) }
    }

    private fun studyType(item: Recommendation) = when (item.hook) {
        Hook.Nearby -> TYPE_CLOSEST
        Hook.Popular -> TYPE_POPULAR
        else -> TYPE
    }

    private data class Shown(val tab: DiscoverTab, val content: DiscoverContent, val loadingMore: Boolean, val city: String?, val withHistory: Boolean)

    private data class Filters(val query: String, val groups: Set<CategoryGroup>, val order: SortOrder, val here: HabitualPoint?, val interests: Set<Interest>)

    companion object {
        const val TYPE = "nearby_new_place"
        private const val TYPE_CLOSEST = "closest_place"
        private const val TYPE_POPULAR = "popular_place"
        private const val LIMIT = 200
        private const val CLOSEST_METRES = 1_500.0
        private const val POPULAR_TRIES = 24
        private const val POPULAR_RETRY_MILLIS = 5_000L
        private const val HIDE_MILLIS = 90L * 24 * 60 * 60_000
    }
}

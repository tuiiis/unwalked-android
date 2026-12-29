package lt.unwalked.feature.walk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uber.h3core.H3Core
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lt.unwalked.core.error.ErrorReporter
import lt.unwalked.core.error.Outcome
import lt.unwalked.core.error.launchCatching
import lt.unwalked.data.history.Cells
import lt.unwalked.data.places.PlacesRepository
import lt.unwalked.data.route.RouteRepository
import lt.unwalked.data.route.RoutedPath
import lt.unwalked.domain.recommendation.CategoryGroup
import lt.unwalked.domain.recommendation.Habits
import lt.unwalked.domain.recommendation.HabitualPoint
import lt.unwalked.domain.recommendation.HabitualSource
import lt.unwalked.domain.recommendation.Interest
import lt.unwalked.domain.recommendation.PlaceCandidate
import lt.unwalked.domain.recommendation.RecommendationEngine
import lt.unwalked.domain.recommendation.SortOrder
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.route.RoutePlan
import lt.unwalked.domain.route.RoutePlanner
import lt.unwalked.domain.route.RoutePreference
import lt.unwalked.domain.route.RouteShape
import lt.unwalked.domain.route.Spurs
import lt.unwalked.domain.route.WalkLegs
import lt.unwalked.domain.route.WalkRoute
import lt.unwalked.domain.tracking.GeoMath
import lt.unwalked.domain.validation.WalkLength
import timber.log.Timber

sealed interface RouteUiState {
    data object Building : RouteUiState
    data object Slow : RouteUiState
    data class Ready(val route: WalkRoute) : RouteUiState
    data class Closest(val route: WalkRoute) : RouteUiState
    data class Failed(val message: String) : RouteUiState
}

class RouteViewModel(
    private val request: RouteRequest,
    private val habitual: HabitualSource,
    private val start: suspend () -> HabitualPoint?,
    private val routes: RouteRepository,
    private val places: PlacesRepository,
    private val planner: RoutePlanner,
    private val h3: H3Core,
    private val errors: ErrorReporter,
    private val interests: () -> Set<Interest> = { emptySet() },
    private val engine: RecommendationEngine = RecommendationEngine(),
) : ViewModel() {
    private val mutableState = MutableStateFlow<RouteUiState>(RouteUiState.Building)
    val state: StateFlow<RouteUiState> = mutableState.asStateFlow()

    private var favourites: List<PlaceCandidate> = emptyList()

    init {
        build()
    }

    fun build() {
        mutableState.value = RouteUiState.Building
        val slow = viewModelScope.launch {
            delay(SLOW_MILLIS)
            if (mutableState.value == RouteUiState.Building) mutableState.value = RouteUiState.Slow
        }
        viewModelScope.launchCatching(
            errors,
            onFailure = {
                slow.cancel()
                mutableState.value = RouteUiState.Failed(ErrorReporter.userText(it))
            },
        ) {
            val origin = start()?.let { LatLon(it.lat, it.lon) } ?: LatLon.VILNIUS
            val habits = habitual.habitual()
            val visited = habits.visited
            val nearby = nearbyPlaces(origin)
            favourites = withContext(Dispatchers.Default) { ranked(origin, habits, nearby) }
            val target = request.destination
            val routed = if (target != null) routes.walking(listOf(origin, target)) else planned(origin, habits, nearby)
            val keepSpurs = request.preference == RoutePreference.Places
            mutableState.value = when (routed) {
                is Outcome.Success -> {
                    val route = withContext(Dispatchers.Default) {
                        val path = if (keepSpurs) routed.value.path else Spurs.trim(routed.value.path)
                        describe(path, routed.value.metres - (Spurs.length(routed.value.path) - Spurs.length(path)), visited, nearby)
                    }
                    Timber.i("Route for %.1f km: %.0f m, %.1f km of new streets, %d places", request.kilometres, route.metres, route.newKilometres, route.places.size)
                    if (target == null && !fits(route.metres)) RouteUiState.Closest(route) else RouteUiState.Ready(route)
                }

                is Outcome.Failure -> {
                    errors.log(routed.error)
                    RouteUiState.Failed(ErrorReporter.userText(routed.error))
                }
            }
            slow.cancel()
        }
    }

    fun accept() {
        val closest = mutableState.value as? RouteUiState.Closest ?: return
        mutableState.value = RouteUiState.Ready(closest.route)
    }

    private fun fits(metres: Double): Boolean = abs(metres / 1000 - request.kilometres) / request.kilometres <= TOLERANCE

    private suspend fun planned(origin: LatLon, habits: Habits, nearby: List<PlaceCandidate>): Outcome<RoutedPath> {
        val best = if (request.preference == RoutePreference.Places) withContext(Dispatchers.Default) { favourites.take(TOP_PLACES) } else emptyList()
        if (best.isEmpty()) return closest(byBearing(origin, habits.visited, nearby))
        val found = toured(origin, best.map { LatLon(it.lat, it.lon) }).filterIsInstance<Outcome.Success<RoutedPath>>().map { it.value }
        val chosen = withContext(Dispatchers.Default) {
            found.filter { fits(it.metres) }.maxByOrNull { reach(it.path, best) } ?: found.minByOrNull { abs(it.metres / 1000 - request.kilometres) }
        }
        return chosen?.let { Outcome.Success(it) } ?: closest(byBearing(origin, habits.visited, nearby))
    }

    private fun ranked(origin: LatLon, habits: Habits, nearby: List<PlaceCandidate>): List<PlaceCandidate> {
        val ranked = if (habits.centres.isEmpty()) {
            engine.near(nearby, HabitualPoint(origin.lat, origin.lon), habits.visited)
        } else {
            engine.rank(nearby, habits.visited, habits.centres, emptySet(), maxMetres = Double.MAX_VALUE)
        }
        return engine.filter(ranked, "", emptySet(), SortOrder.BestMatch, interests = interests()).map { it.place }
    }

    private suspend fun byBearing(origin: LatLon, visited: Set<Long>, nearby: List<PlaceCandidate>): List<Outcome<RoutedPath>> {
        val best = withContext(Dispatchers.Default) { choosePlan(origin, request.kilometres, visited, nearby) }
        val routed = routes.walking(best.waypoints)
        if (routed !is Outcome.Success || fits(routed.value.metres)) return listOf(routed)
        val corrected = request.kilometres * request.kilometres / (routed.value.metres / 1000)
        val again = withContext(Dispatchers.Default) { planner.plan(origin, corrected, request.shape, best.bearingDegrees) }
        return listOf(routed, routes.walking(again.waypoints))
    }

    private fun closest(results: List<Outcome<RoutedPath>>): Outcome<RoutedPath> =
        results.filterIsInstance<Outcome.Success<RoutedPath>>().minByOrNull { abs(it.value.metres / 1000 - request.kilometres) } ?: results.first()

    private suspend fun toured(origin: LatLon, stops: List<LatLon>): List<Outcome<RoutedPath>> {
        val tries = mutableListOf<Outcome<RoutedPath>>()
        var kilometres = request.kilometres
        var shorter: Double? = null
        var longer: Double? = null
        var previous: List<LatLon>? = null
        for (attempt in 1..TOUR_ATTEMPTS) {
            val plan = withContext(Dispatchers.Default) { planner.tour(origin, kilometres, request.shape, stops) }
            if (plan.waypoints == previous) break
            previous = plan.waypoints
            val routed = routes.walking(plan.waypoints)
            tries += routed
            if (routed !is Outcome.Success) break
            Timber.i("Tour for %.2f km: %d waypoints, routed %.0f m", kilometres, plan.waypoints.size, routed.value.metres)
            if (routed.value.metres / 1000 > request.kilometres * (1 + TOLERANCE)) longer = kilometres else shorter = kilometres
            val low = shorter
            val high = longer
            kilometres = if (low != null && high != null) (low + high) / 2 else kilometres * request.kilometres * 1000 / routed.value.metres
        }
        return tries
    }

    private fun reach(path: List<LatLon>, places: List<PlaceCandidate>) =
        places.count { place -> path.any { GeoMath.distanceMeters(it.lat, it.lon, place.lat, place.lon) <= PLACE_RADIUS } }

    private suspend fun nearbyPlaces(origin: LatLon): List<PlaceCandidate> {
        val centre = h3.latLngToCell(origin.lat, origin.lon, Cells.QUERY_RESOLUTION)
        val cells = h3.gridDisk(centre, NEARBY_RINGS).map { h3.h3ToString(it) }
        places.prepareAreas(cells, wait = false)
        return (places.inCells(cells, PLACE_LIMIT) as? Outcome.Success)?.value.orEmpty()
    }

    private fun choosePlan(origin: LatLon, kilometres: Double, visited: Set<Long>, nearby: List<PlaceCandidate>): RoutePlan {
        val newPlaces = nearby.filter { it.cell !in visited }
        val isNew: (LatLon) -> Boolean = when (request.preference) {
            RoutePreference.NewCells -> { point -> h3.latLngToCell(point.lat, point.lon, Cells.RESOLUTION) !in visited }
            RoutePreference.Places -> { point -> newPlaces.any { GeoMath.distanceMeters(it.lat, it.lon, point.lat, point.lon) < PLACE_RADIUS } }
        }
        return planner.candidates(origin, kilometres, request.shape).maxBy { planner.score(it, isNew) }
    }

    private fun describe(path: List<LatLon>, metres: Double, visited: Set<Long>, nearby: List<PlaceCandidate>): WalkRoute {
        val cells = LinkedHashSet<Long>()
        var previous: Long? = null
        path.forEach { point ->
            val cell = h3.latLngToCell(point.lat, point.lon, Cells.RESOLUTION)
            val last = previous
            if (last != null && last != cell) runCatching { h3.gridPathCells(last, cell) }.getOrNull()?.let { cells += it }
            cells += cell
            previous = cell
        }
        val newCells = cells.count { it !in visited }
        val onRoute = worthVisiting(nearby, visited)
            .mapNotNull { place ->
                val distances = path.map { GeoMath.distanceMeters(it.lat, it.lon, place.lat, place.lon) }
                val nearest = distances.indices.minByOrNull { distances[it] }
                if (nearest != null && distances[nearest] <= PLACE_RADIUS) place to nearest else null
            }
            .distinctBy { it.first.id }
            .sortedBy { it.second }
            .map { it.first }
        val inRoute = onRoute.mapTo(HashSet()) { it.id }
        return WalkRoute(
            path = path,
            metres = metres,
            minutes = WalkLength.minutesForMetres(metres),
            shape = request.shape,
            newCells = newCells,
            newPlaces = onRoute.size,
            unknownPercent = if (cells.isEmpty()) 0 else (100.0 * newCells / cells.size).roundToInt(),
            places = onRoute,
            stops = if (path.size < 2) emptyList() else WalkLegs.stops(path, favourites.filter { it.id in inRoute }),
        )
    }

    private fun worthVisiting(nearby: List<PlaceCandidate>, visited: Set<Long>) =
        nearby.filter { it.cell !in visited && it.name.isNotBlank() && CategoryGroup.of(it.category) != CategoryGroup.Other }

    private companion object {
        const val TOLERANCE = 0.10
        const val TOUR_ATTEMPTS = 4
        const val TOP_PLACES = 5
        const val SLOW_MILLIS = 5_000L
        const val NEARBY_RINGS = 3
        const val PLACE_LIMIT = 200
        const val PLACE_RADIUS = 120.0
    }
}

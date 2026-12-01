package lt.ehu.unwalked.domain.recommendation

import kotlin.math.ceil
import lt.ehu.unwalked.domain.tracking.GeoMath

data class HabitualPoint(val lat: Double, val lon: Double, val walks: Int = 1)

data class Habits(val visited: Set<Long>, val usual: Map<Long, Int>, val centres: List<HabitualPoint>)

interface HabitualSource {
    suspend fun habitual(since: Long = 0L): Habits
}

class RecommendationEngine(private val walkingMetresPerMinute: Double = 80.0, private val maxMetresFromUsual: Double = MAX_METRES_FROM_USUAL) {
    fun rank(
        candidates: List<PlaceCandidate>,
        visitedCells: Set<Long>,
        habitual: List<HabitualPoint>,
        hiddenIds: Set<Long>,
        maxMetres: Double = maxMetresFromUsual,
    ): List<Recommendation> {
        if (habitual.isEmpty()) return emptyList()
        return candidates
            .asSequence()
            .filter { it.cell !in visitedCells && it.id !in hiddenIds && it.name.isNotBlank() && CategoryGroup.of(it.category) != CategoryGroup.Other }
            .distinctBy { it.id }
            .map { place ->
                val distances = habitual.map { it to GeoMath.distanceMeters(it.lat, it.lon, place.lat, place.lon) }
                val metres = distances.minOf { it.second }
                val passed = distances.filter { it.second <= ON_THE_WAY_METRES }.maxOfOrNull { it.first.walks } ?: 0
                Recommendation(
                    place = place,
                    categoryGroup = CategoryGroup.of(place.category),
                    metresFromHabitual = metres,
                    walkingMinutes = ceil(metres / walkingMetresPerMinute).toInt().coerceAtLeast(1),
                    hook = hook(metres, passed),
                    timesPassed = passed,
                )
            }
            .filter { it.metresFromHabitual <= maxMetres }
            .toList()
    }

    fun near(candidates: List<PlaceCandidate>, here: HabitualPoint, visitedCells: Set<Long>): List<Recommendation> = candidates
        .filter { it.cell !in visitedCells && it.name.isNotBlank() && CategoryGroup.of(it.category) != CategoryGroup.Other }
        .distinctBy { it.id }
        .map { place -> around(place, here, Hook.Nearby) }
        .sortedBy { it.metresFromHabitual }

    fun popular(places: List<PopularPlace>, here: HabitualPoint): List<Recommendation> = places
        .filter { it.name.isNotBlank() }
        .map { place ->
            val id = -(place.locationId.toLongOrNull() ?: place.locationId.hashCode().toLong().let { if (it < 0) -it else it })
            around(PlaceCandidate(id, place.name, place.category ?: "attraction", place.lat, place.lon, 0L), here, Hook.Popular)
                .copy(popularity = Popularity(place.rating, place.reviews, place.ratingImageUrl, place.webUrl))
        }

    private fun around(place: PlaceCandidate, here: HabitualPoint, hook: Hook): Recommendation {
        val metres = GeoMath.distanceMeters(here.lat, here.lon, place.lat, place.lon)
        val group = CategoryGroup.of(place.category).let { if (it == CategoryGroup.Other && hook == Hook.Popular) CategoryGroup.Culture else it }
        return Recommendation(place, group, metres, ceil(metres / walkingMetresPerMinute).toInt().coerceAtLeast(1), hook)
    }

    fun hook(metresFromHabitual: Double, timesPassed: Int): Hook = when {
        metresFromHabitual <= ON_THE_WAY_METRES && timesPassed >= OVERLOOKED_PASSES -> Hook.Overlooked
        metresFromHabitual <= ON_THE_WAY_METRES -> Hook.OnYourWay
        metresFromHabitual <= AROUND_THE_CORNER_METRES -> Hook.AroundTheCorner
        else -> Hook.JustBeyond
    }

    fun filter(
        recommendations: List<Recommendation>,
        query: String,
        group: CategoryGroup,
        order: SortOrder,
        here: HabitualPoint? = null,
        interests: Set<Interest> = emptySet(),
    ): List<Recommendation> {
        val needle = query.trim().lowercase()
        val filtered = recommendations.filter { recommendation ->
            (group == CategoryGroup.All || recommendation.categoryGroup == group) &&
                (needle.isEmpty() || recommendation.place.name.lowercase().contains(needle) || recommendation.place.category.replace('_', ' ').contains(needle))
        }
        return when (order) {
            SortOrder.BestMatch -> filtered.sortedWith(
                compareByDescending<Recommendation> { item -> interests.any { it.matches(item.place.category) } }
                    .thenBy { it.hook.ordinal }
                    .thenByDescending { it.popularity?.reviews ?: 0 }
                    .thenByDescending { it.timesPassed }
                    .thenBy { it.metresFromHabitual },
            )

            SortOrder.Closest -> if (here == null) {
                filtered.sortedBy { it.metresFromHabitual }
            } else {
                filtered.sortedBy { GeoMath.distanceMeters(here.lat, here.lon, it.place.lat, it.place.lon) }
            }
        }
    }

    companion object {
        const val MAX_METRES_FROM_USUAL = 500.0
        const val WIDER_METRES = 1000.0
        const val ON_THE_WAY_METRES = 60.0
        const val AROUND_THE_CORNER_METRES = 150.0
        const val OVERLOOKED_PASSES = 10
    }
}

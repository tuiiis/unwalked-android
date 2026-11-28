package lt.ehu.unwalked.domain.recommendation

import lt.ehu.unwalked.domain.tracking.GeoMath

enum class NoveltyLevel(val wire: String) {
    Low("low"),
    Medium("medium"),
    High("high"),
    ;

    companion object {
        fun fromWire(value: String?): NoveltyLevel? = entries.firstOrNull { it.wire == value }
    }
}

data class Novelty(
    val distance: NoveltyLevel? = null,
    val area: NoveltyLevel? = null,
    val recency: NoveltyLevel? = null,
    val category: NoveltyLevel? = null,
) {
    companion object {
        val Unknown = Novelty()
    }
}

data class VisitedCell(val cell: Long, val lastSeen: Long)

data class NoveltyHistory(val cells: List<VisitedCell>, val stays: List<HabitualPoint>)

interface NoveltySource {
    suspend fun withNovelty(recommendations: List<Recommendation>, places: List<PlaceCandidate>, now: Long): List<Recommendation>

    object None : NoveltySource {
        override suspend fun withNovelty(recommendations: List<Recommendation>, places: List<PlaceCandidate>, now: Long) = recommendations
    }
}

class NoveltyScorer(
    private val areaOf: (Long) -> Long,
    private val areasAround: (Long) -> Set<Long>,
    private val cellsPerArea: Int,
) {
    fun score(recommendations: List<Recommendation>, places: List<PlaceCandidate>, history: NoveltyHistory, now: Long): List<Recommendation> {
        val visitedPerArea = history.cells.groupingBy { areaOf(it.cell) }.eachCount()
        val lastSeenPerArea = history.cells.groupBy { areaOf(it.cell) }.mapValues { (_, cells) -> cells.maxOf { it.lastSeen } }
        val staysPerCategory = staysPerCategory(history.stays, places)
        return recommendations.map { recommendation ->
            val area = areaOf(recommendation.place.cell)
            val lastSeen = areasAround(area).mapNotNull { lastSeenPerArea[it] }.maxOrNull()
            recommendation.copy(
                novelty = Novelty(
                    distance = distance(recommendation.metresFromHabitual),
                    area = area((visitedPerArea[area] ?: 0).toDouble() / cellsPerArea),
                    recency = recency(lastSeen?.let { now - it }),
                    category = category(staysPerCategory[recommendation.place.category] ?: 0),
                ),
            )
        }
    }

    private fun staysPerCategory(stays: List<HabitualPoint>, places: List<PlaceCandidate>): Map<String, Int> = stays
        .mapNotNull { stay ->
            places.map { it to GeoMath.distanceMeters(stay.lat, stay.lon, it.lat, it.lon) }
                .filter { it.second <= STAY_TO_PLACE_METRES }
                .minByOrNull { it.second }
                ?.first
                ?.category
        }
        .groupingBy { it }
        .eachCount()

    companion object {
        const val STAY_TO_PLACE_METRES = 60.0
        private const val DAY_MILLIS = 24 * 60 * 60_000L

        fun distance(metres: Double): NoveltyLevel = when {
            metres < 150.0 -> NoveltyLevel.Low
            metres < 350.0 -> NoveltyLevel.Medium
            else -> NoveltyLevel.High
        }

        fun area(walkedShare: Double): NoveltyLevel = when {
            walkedShare >= 0.3 -> NoveltyLevel.Low
            walkedShare >= 0.1 -> NoveltyLevel.Medium
            else -> NoveltyLevel.High
        }

        fun recency(sinceLastMillis: Long?): NoveltyLevel = when {
            sinceLastMillis == null -> NoveltyLevel.High
            sinceLastMillis < 30 * DAY_MILLIS -> NoveltyLevel.Low
            sinceLastMillis < 180 * DAY_MILLIS -> NoveltyLevel.Medium
            else -> NoveltyLevel.High
        }

        fun category(staysAtCategory: Int): NoveltyLevel = when {
            staysAtCategory >= 3 -> NoveltyLevel.Low
            staysAtCategory >= 1 -> NoveltyLevel.Medium
            else -> NoveltyLevel.High
        }
    }
}

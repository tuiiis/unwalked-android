package lt.unwalked.domain.route

import kotlin.math.abs
import kotlin.math.cos
import lt.unwalked.domain.recommendation.PlaceCandidate
import lt.unwalked.domain.tracking.GeoMath
import lt.unwalked.domain.tracking.GeoMath.METRES_PER_LAT

data class WalkLeg(
    val number: Int,
    val total: Int,
    val place: PlaceCandidate?,
    val path: List<LatLon>,
    val later: List<LatLon>,
    val metres: Double,
)

object WalkLegs {
    const val ARRIVED_METRES = 30.0
    private const val MAX_STOPS = 5
    private const val STOP_METRES = 60.0
    private const val MIN_SPACING_METRES = 150.0
    private const val SAME_PASS_METRES = 15.0
    private const val ON_LEG_METRES = 50.0
    private const val WINDOW_METRES = 150.0
    private const val MIN_MOVE_METRES = 5.0

    fun stops(path: List<LatLon>, places: List<PlaceCandidate>): List<PlaceCandidate> {
        val walked = path.zipWithNext().runningFold(0.0) { sum, (a, b) -> sum + distance(a, b) }
        val spacing = maxOf(MIN_SPACING_METRES, walked.last() / (MAX_STOPS + 1))
        val chosen = mutableListOf<Pair<PlaceCandidate, Int>>()
        for (place in places) {
            if (chosen.size == MAX_STOPS) break
            val at = passing(place, path)
            val clear = walked[at] >= spacing / 2 && chosen.all { abs(walked[it.second] - walked[at]) >= spacing }
            if (clear && distance(place, path[at]) <= STOP_METRES) chosen += place to at
        }
        return chosen.sortedBy { it.second }.map { it.first }
    }

    fun current(walk: WalkRoute): WalkLeg {
        val leg = walk.path.take(legSize(walk))
        return WalkLeg(walk.reached + 1, walk.stops.size, walk.stops.getOrNull(walk.reached), leg, walk.path.drop(leg.lastIndex), Spurs.length(leg))
    }

    fun advance(walk: WalkRoute, position: LatLon): WalkRoute = arrive(forward(walk, position), position)

    fun legSize(walk: WalkRoute): Int = walk.stops.getOrNull(walk.reached)?.let { passing(it, walk.path) + 1 } ?: walk.path.size

    private fun arrive(walk: WalkRoute, position: LatLon): WalkRoute {
        val place = walk.stops.getOrNull(walk.reached) ?: return walk
        val kerb = walk.path.getOrNull(passing(place, walk.path)) ?: return walk
        val near = minOf(distance(position, kerb), distance(place, position))
        return if (near <= ARRIVED_METRES) next(walk) else walk
    }

    fun next(walk: WalkRoute): WalkRoute {
        val place = walk.stops.getOrNull(walk.reached) ?: return walk
        return walk.copy(path = walk.path.drop(passing(place, walk.path)), reached = walk.reached + 1)
    }

    private fun passing(place: PlaceCandidate, path: List<LatLon>): Int {
        val distances = path.map { distance(place, it) }
        val nearest = distances.minOrNull() ?: return 0
        val first = distances.indexOfFirst { it <= nearest + SAME_PASS_METRES }
        var best = first
        while (best < path.lastIndex && distances[best + 1] < distances[best]) best++
        return best
    }

    private fun forward(walk: WalkRoute, position: LatLon): WalkRoute {
        val leg = walk.path.take(legSize(walk))
        if (leg.size < 2) return walk
        val metresPerLon = METRES_PER_LAT * cos(Math.toRadians(position.lat))
        val points = leg.zipWithNext { a, b -> project(position, a, b, metresPerLon) }
        val distances = points.map { distance(it, position) }
        val starts = leg.zipWithNext().runningFold(0.0) { sum, (a, b) -> sum + distance(a, b) }
        val close = points.indices.filter { starts[it] <= WINDOW_METRES && distances[it] <= ON_LEG_METRES }.ifEmpty { points.indices.filter { distances[it] <= ON_LEG_METRES } }
        if (close.isEmpty()) return walk
        val nearest = close.minOf { distances[it] }
        var index = close.first { distances[it] <= nearest + SAME_PASS_METRES }
        while (index < points.lastIndex && distances[index + 1] < distances[index]) index++
        val moved = starts[index] + distance(leg[index], points[index])
        if (moved < MIN_MOVE_METRES) return walk
        return walk.copy(path = listOf(points[index]) + walk.path.drop(index + 1))
    }

    private fun project(point: LatLon, a: LatLon, b: LatLon, metresPerLon: Double): LatLon {
        val dx = (b.lon - a.lon) * metresPerLon
        val dy = (b.lat - a.lat) * METRES_PER_LAT
        val length = dx * dx + dy * dy
        if (length == 0.0) return a
        val t = (((point.lon - a.lon) * metresPerLon * dx + (point.lat - a.lat) * METRES_PER_LAT * dy) / length).coerceIn(0.0, 1.0)
        return LatLon(a.lat + t * (b.lat - a.lat), a.lon + t * (b.lon - a.lon))
    }

    private fun distance(a: LatLon, b: LatLon) = GeoMath.distanceMeters(a.lat, a.lon, b.lat, b.lon)

    private fun distance(a: PlaceCandidate, b: LatLon) = GeoMath.distanceMeters(a.lat, a.lon, b.lat, b.lon)
}

package lt.ehu.unwalked.domain.recommendation

import lt.ehu.unwalked.domain.tracking.GeoMath
import lt.ehu.unwalked.domain.tracking.Stay

data class AcceptedPlace(val placeId: Long, val lat: Double, val lon: Double, val acceptedAt: Long)

data class VisitCheck(val visited: List<Long>, val expired: List<Long>)

object VisitMatcher {
    const val RADIUS_METRES = 60.0
    const val WINDOW_MILLIS = 30L * 24 * 60 * 60_000

    fun check(accepted: List<AcceptedPlace>, stays: List<Stay>, now: Long): VisitCheck {
        val visited = accepted.filter { place ->
            stays.any { stay ->
                stay.start >= place.acceptedAt &&
                    stay.start <= place.acceptedAt + WINDOW_MILLIS &&
                    GeoMath.distanceMeters(stay.lat, stay.lon, place.lat, place.lon) <= RADIUS_METRES
            }
        }
        val expired = (accepted - visited.toSet()).filter { now > it.acceptedAt + WINDOW_MILLIS }
        return VisitCheck(visited.map { it.placeId }, expired.map { it.placeId })
    }
}

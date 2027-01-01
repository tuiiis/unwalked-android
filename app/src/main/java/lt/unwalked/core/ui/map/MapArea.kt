package lt.unwalked.core.ui.map

import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.tracking.GeoMath

object MapArea {
    fun main(points: List<LatLon>): List<LatLon> {
        if (points.isEmpty()) return points
        val lat = points.map { it.lat }.sorted()[points.size / 2]
        val lon = points.map { it.lon }.sorted()[points.size / 2]
        return points.filter { GeoMath.distanceMeters(lat, lon, it.lat, it.lon) <= CITY_METRES }.ifEmpty { points }
    }

    private const val CITY_METRES = 30_000.0
}

package lt.ehu.unwalked.domain.route

import java.util.Locale

object GoogleMapsLink {
    const val MAX_STOPS = 8

    fun of(route: WalkRoute): String? {
        val path = route.path
        if (path.size < 2) return null
        val stops = stops(path)
        val query = buildList {
            add("api=1")
            add("origin=${point(path.first())}")
            add("destination=${point(path.last())}")
            if (stops.isNotEmpty()) add("waypoints=${stops.joinToString("%7C") { point(it) }}")
            add("travelmode=walking")
        }
        return "https://www.google.com/maps/dir/?${query.joinToString("&")}"
    }

    private fun stops(path: List<LatLon>): List<LatLon> {
        val inner = path.subList(1, path.size - 1)
        if (inner.size <= MAX_STOPS) return inner
        return List(MAX_STOPS) { i -> inner[((i + 1) * inner.size) / (MAX_STOPS + 1)] }
    }

    private fun point(p: LatLon) = "%.6f,%.6f".format(Locale.US, p.lat, p.lon)
}

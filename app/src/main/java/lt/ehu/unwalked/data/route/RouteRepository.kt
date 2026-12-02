package lt.ehu.unwalked.data.route

import lt.ehu.unwalked.core.error.Outcome
import lt.ehu.unwalked.core.error.map
import lt.ehu.unwalked.core.network.RoutePointDto
import lt.ehu.unwalked.core.network.SafeApiCall
import lt.ehu.unwalked.core.network.UnwalkedApi
import lt.ehu.unwalked.core.network.WalkingRouteRequest
import lt.ehu.unwalked.domain.route.LatLon

data class RoutedPath(val path: List<LatLon>, val metres: Double)

interface RouteRepository {
    suspend fun walking(waypoints: List<LatLon>): Outcome<RoutedPath>
}

class RemoteRouteRepository(private val api: UnwalkedApi, private val call: SafeApiCall) : RouteRepository {
    override suspend fun walking(waypoints: List<LatLon>): Outcome<RoutedPath> =
        call { api.walkingRoute(WalkingRouteRequest(waypoints.map { RoutePointDto(it.lat, it.lon) })) }
            .map { route -> RoutedPath(route.path.map { LatLon(it.lat, it.lon) }, route.distanceMeters) }
}

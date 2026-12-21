package lt.unwalked.core.network

import kotlinx.serialization.Serializable

@Serializable
data class CredentialsRequest(val email: String, val password: String)

@Serializable
data class RegisterResponse(val userId: String)

@Serializable
data class GoogleLoginRequest(val idToken: String)

@Serializable
data class LoginResponse(val accessToken: String, val tokenType: String, val expiresAt: String)

@Serializable
data class PlaceDto(
    val id: Long,
    val externalId: String,
    val name: String,
    val category: String,
    val confidence: Double,
    val lat: Double,
    val lon: Double,
    val h3Cell: String,
    val distanceMeters: Double? = null,
)

@Serializable
data class PlacesByCellsRequest(val cells: List<String>, val category: String? = null, val limit: Int? = null)

@Serializable
data class PopularPlaceDto(
    val id: String,
    val name: String,
    val category: String,
    val lat: Double,
    val lon: Double,
    val articles: Int = 0,
    val wikipediaUrl: String? = null,
    val osmUrl: String,
    val city: String? = null,
)

@Serializable
data class RoutePointDto(val lat: Double, val lon: Double)

@Serializable
data class WalkingRouteRequest(val waypoints: List<RoutePointDto>)

@Serializable
data class WalkingRouteDto(val distanceMeters: Double, val path: List<RoutePointDto>)

@Serializable
data class FeedbackRequest(
    val eventId: String,
    val recommendationType: String,
    val action: String,
    val category: String? = null,
    val novelty: NoveltyRequest? = null,
    val rating: Int? = null,
)

@Serializable
data class NoveltyRequest(
    val distance: String? = null,
    val area: String? = null,
    val recency: String? = null,
    val category: String? = null,
)

@Serializable
data class ProblemDetails(
    val type: String? = null,
    val title: String? = null,
    val status: Int? = null,
    val detail: String? = null,
    val traceId: String? = null,
    val errors: Map<String, List<String>>? = null,
)

@Serializable
data class AreaDto(val cell: String, val status: String, val region: String? = null)

@Serializable
data class ShareImageDto(val contentType: String, val data: String)

@Serializable
data class CreateShareRequest(val achievementName: String, val achievedOn: String, val image: ShareImageDto)

@Serializable
data class ShareDto(val id: String, val achievementName: String, val achievedOn: String, val pageUrl: String)

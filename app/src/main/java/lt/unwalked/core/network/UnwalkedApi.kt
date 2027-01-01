package lt.unwalked.core.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface UnwalkedApi {
    @POST("api/v1/auth/register")
    suspend fun register(@Body body: CredentialsRequest): RegisterResponse

    @POST("api/v1/auth/login")
    suspend fun login(@Body body: CredentialsRequest): LoginResponse

    @POST("api/v1/auth/google")
    suspend fun loginWithGoogle(@Body body: GoogleLoginRequest): LoginResponse

    @DELETE("api/v1/account")
    suspend fun deleteAccount(): Response<Unit>

    @GET("api/v1/places/near")
    suspend fun placesNear(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
        @Query("radius") radius: Double,
        @Query("category") category: String? = null,
        @Query("limit") limit: Int? = null,
    ): List<PlaceDto>

    @GET("api/v1/places/popular")
    suspend fun popularPlaces(@Query("lat") lat: Double, @Query("lon") lon: Double): Response<List<PopularPlaceDto>>

    @POST("api/v1/places/by-cells")
    suspend fun placesByCells(@Body body: PlacesByCellsRequest): List<PlaceDto>

    @PUT("api/v1/areas/{cell}")
    suspend fun ensureArea(@Path("cell") cell: String): AreaDto

    @GET("api/v1/areas/{cell}")
    suspend fun area(@Path("cell") cell: String): AreaDto

    @POST("api/v1/routes/walking")
    suspend fun walkingRoute(@Body body: WalkingRouteRequest): WalkingRouteDto

    @POST("api/v1/shares")
    suspend fun createShare(@Body body: CreateShareRequest): ShareDto

    @DELETE("api/v1/shares/{id}")
    suspend fun deleteShare(@Path("id") id: String): Response<Unit>

    @POST("api/v1/feedback")
    suspend fun submitFeedback(@Body body: FeedbackRequest): Response<Unit>
}

package lt.unwalked.data.route

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import lt.unwalked.domain.recommendation.PlaceCandidate
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.route.RouteShape
import lt.unwalked.domain.route.WalkRoute

class ActiveWalkStore(private val file: File, private val now: () -> Long = System::currentTimeMillis) {
    fun load(): WalkRoute? = runCatching {
        Json.decodeFromString<StoredWalk>(file.readText()).takeIf { now() - it.savedAt < KEEP_MILLIS }?.toRoute()
    }.getOrNull()

    fun save(walk: WalkRoute?) {
        if (walk == null) {
            file.delete()
            return
        }
        val part = File(file.path + ".part")
        part.writeText(Json.encodeToString(StoredWalk.of(walk, now())))
        part.renameTo(file)
    }

    @Serializable
    private data class StoredWalk(
        val savedAt: Long,
        val path: List<StoredPoint>,
        val metres: Double,
        val minutes: Int,
        val shape: RouteShape,
        val newCells: Int,
        val newPlaces: Int,
        val unknownPercent: Int,
        val places: List<StoredPlace>,
        val stops: List<StoredPlace> = emptyList(),
        val reached: Int = 0,
    ) {
        fun toRoute() = WalkRoute(
            path.map { LatLon(it.lat, it.lon) },
            metres,
            minutes,
            shape,
            newCells,
            newPlaces,
            unknownPercent,
            places.map { it.toPlace() },
            stops.map { it.toPlace() },
            reached,
        )

        companion object {
            fun of(walk: WalkRoute, savedAt: Long) = StoredWalk(
                savedAt,
                walk.path.map { StoredPoint(it.lat, it.lon) },
                walk.metres,
                walk.minutes,
                walk.shape,
                walk.newCells,
                walk.newPlaces,
                walk.unknownPercent,
                walk.places.map(StoredPlace::of),
                walk.stops.map(StoredPlace::of),
                walk.reached,
            )
        }
    }

    @Serializable
    private data class StoredPoint(val lat: Double, val lon: Double)

    @Serializable
    private data class StoredPlace(val id: Long, val name: String, val category: String, val lat: Double, val lon: Double, val cell: Long) {
        fun toPlace() = PlaceCandidate(id, name, category, lat, lon, cell)

        companion object {
            fun of(place: PlaceCandidate) = StoredPlace(place.id, place.name, place.category, place.lat, place.lon, place.cell)
        }
    }

    private companion object {
        const val KEEP_MILLIS = 12 * 60 * 60_000L
    }
}

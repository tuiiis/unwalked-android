package lt.ehu.unwalked.data.route

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import lt.ehu.unwalked.domain.recommendation.PlaceCandidate
import lt.ehu.unwalked.domain.route.LatLon
import lt.ehu.unwalked.domain.route.RouteShape
import lt.ehu.unwalked.domain.route.WalkRoute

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
    ) {
        fun toRoute() = WalkRoute(
            path.map { LatLon(it.lat, it.lon) },
            metres,
            minutes,
            shape,
            newCells,
            newPlaces,
            unknownPercent,
            places.map { PlaceCandidate(it.id, it.name, it.category, it.lat, it.lon, it.cell) },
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
                walk.places.map { StoredPlace(it.id, it.name, it.category, it.lat, it.lon, it.cell) },
            )
        }
    }

    @Serializable
    private data class StoredPoint(val lat: Double, val lon: Double)

    @Serializable
    private data class StoredPlace(val id: Long, val name: String, val category: String, val lat: Double, val lon: Double, val cell: Long)

    private companion object {
        const val KEEP_MILLIS = 12 * 60 * 60_000L
    }
}

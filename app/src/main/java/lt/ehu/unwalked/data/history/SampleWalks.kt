package lt.ehu.unwalked.data.history

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import lt.ehu.unwalked.core.error.Outcome
import lt.ehu.unwalked.data.route.RouteRepository
import lt.ehu.unwalked.domain.route.LatLon
import lt.ehu.unwalked.domain.tracking.Fix
import lt.ehu.unwalked.domain.tracking.GeoMath
import lt.ehu.unwalked.domain.tracking.GeoMath.METRES_PER_LAT
import timber.log.Timber

class SampleWalks(
    private val routes: RouteRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    suspend fun generate(home: LatLon, nowMillis: Long, days: Int = DAYS, random: Random = Random(nowMillis)): List<Fix> {
        val core = loop(home, random, USUAL_MIN_METRES, USUAL_MAX_METRES, bearing = random.nextDouble(0.0, 360.0))
        val eras = (0 until ERAS).map { era ->
            (0 until ROUTES_PER_ERA).mapNotNull { index ->
                val bearing = era * 360.0 / ERAS + index * 360.0 / (ERAS * ROUTES_PER_ERA) + random.nextDouble(-20.0, 20.0)
                loop(home, random, USUAL_MIN_METRES, USUAL_MAX_METRES * (1 + era * ERA_GROWTH), bearing)
            }
        }
        val explorations = (0 until EXPLORATIONS).mapNotNull { loop(home, random, FAR_MIN_METRES, FAR_MAX_METRES, bearing = random.nextDouble(0.0, 360.0)) }
        Timber.i("Sample walks around %.4f, %.4f: core %b, era routes %s, explorations %d", home.lat, home.lon, core != null, eras.map { it.size }, explorations.size)
        if (core == null && eras.all { it.isEmpty() }) return emptyList()

        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val exploreOn = explorations.indices.associateBy { index -> days - ((index + 0.5) * days / explorations.size).toInt() }
        val fixes = mutableListOf<Fix>()
        val trips = trips(home, days, random)
        for (offset in days downTo 1) {
            val trip = trips[offset]
            if (trip != null) {
                trip.forEachIndexed { index, path ->
                    val hour = TRIP_FIRST_HOUR + index * TRIP_HOURS_BETWEEN
                    fixes += walk(path, today.minusDays(offset.toLong()).atTime(LocalTime.of(hour, random.nextInt(0, 50))).atZone(zone).toInstant().toEpochMilli(), random)
                }
                continue
            }
            val era = ((days - offset) * ERAS / days).coerceAtMost(ERAS - 1)
            val usual = listOfNotNull(core) + eras[era]
            if (usual.isEmpty()) continue
            val day = today.minusDays(offset.toLong())
            if (random.nextDouble() < MORNING_CHANCE[era]) {
                fixes += walk(usual[random.nextInt(usual.size)], day.atTime(LocalTime.of(8, random.nextInt(0, 40))).atZone(zone).toInstant().toEpochMilli(), random)
            }
            val exploration = exploreOn[offset]?.let { explorations[it] }
            if (exploration != null || random.nextDouble() < EVENING_CHANCE[era]) {
                val path = exploration ?: usual[random.nextInt(usual.size)]
                fixes += walk(path, day.atTime(LocalTime.of(18, random.nextInt(0, 50))).atZone(zone).toInstant().toEpochMilli(), random)
            }
        }
        return fixes.filter { it.time < nowMillis }
    }

    private suspend fun trips(home: LatLon, days: Int, random: Random): Map<Int, List<List<LatLon>>> {
        val abroad = CAPITALS.filter { GeoMath.distanceMeters(it.lat, it.lon, home.lat, home.lon) > TRIP_MIN_METRES }.shuffled(random)
        val visited = mutableListOf<List<List<LatLon>>>()
        for (capital in abroad) {
            if (visited.size == TRIPS) break
            val paths = (0 until ROUTES_PER_TRIP).mapNotNull { loop(capital, random, FAR_MIN_METRES, FAR_MAX_METRES, bearing = it * 360.0 / ROUTES_PER_TRIP) }
            if (paths.isNotEmpty()) visited += paths
        }
        return visited.flatMapIndexed { index, paths ->
            val firstDay = days - ((index + 0.5) * days / TRIPS).toInt()
            paths.chunked(TRIP_WALKS_PER_DAY).mapIndexed { day, walks -> firstDay - day to walks }
        }.toMap()
    }

    private suspend fun loop(home: LatLon, random: Random, minMetres: Double, maxMetres: Double, bearing: Double): List<LatLon>? {
        val reach = random.nextDouble(minMetres, maxMetres)
        val turn = random.nextDouble(35.0, 70.0)
        val waypoints = listOf(home, offset(home, bearing - turn / 2, reach), offset(home, bearing + turn / 2, reach), home)
        return (routes.walking(waypoints) as? Outcome.Success)?.value?.path?.takeIf { it.size >= 2 }
    }

    private fun walk(path: List<LatLon>, start: Long, random: Random): List<Fix> {
        val speed = WALKING_MPS * random.nextDouble(0.85, 1.15)
        val fixes = mutableListOf<Fix>()
        var time = start
        var carried = 0.0
        path.zipWithNext().forEach { (a, b) ->
            val length = GeoMath.distanceMeters(a.lat, a.lon, b.lat, b.lon)
            var along = STEP_METRES - carried
            while (along <= length) {
                val t = along / length
                fixes += jitter(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t, time, random)
                time += (STEP_METRES / speed * 1000).toLong()
                along += STEP_METRES
            }
            carried = length - (along - STEP_METRES)
        }
        return fixes
    }

    private fun jitter(lat: Double, lon: Double, time: Long, random: Random): Fix {
        val north = random.nextDouble(-JITTER_METRES, JITTER_METRES)
        val east = random.nextDouble(-JITTER_METRES, JITTER_METRES)
        return Fix(time, lat + north / METRES_PER_LAT, lon + east / (METRES_PER_LAT * cos(Math.toRadians(lat))), ACCURACY)
    }

    private fun offset(from: LatLon, bearing: Double, metres: Double): LatLon {
        val radians = Math.toRadians(bearing)
        val north = metres * cos(radians)
        val east = metres * sin(radians)
        return LatLon(from.lat + north / METRES_PER_LAT, from.lon + east / (METRES_PER_LAT * cos(Math.toRadians(from.lat))))
    }

    companion object {
        const val DAYS = 182
        private val CAPITALS = listOf(
            LatLon(54.6872, 25.2797),
            LatLon(56.9489, 24.1064),
            LatLon(59.4370, 24.7536),
            LatLon(52.2297, 21.0122),
            LatLon(52.5200, 13.4050),
            LatLon(50.0875, 14.4213),
            LatLon(48.2082, 16.3738),
            LatLon(47.4979, 19.0402),
            LatLon(55.6761, 12.5683),
            LatLon(48.8566, 2.3522),
            LatLon(40.4168, -3.7038),
            LatLon(41.9028, 12.4964),
            LatLon(38.7139, -9.1394),
        )
        private const val TRIPS = 5
        private const val ROUTES_PER_TRIP = 3
        private const val TRIP_WALKS_PER_DAY = 2
        private const val TRIP_FIRST_HOUR = 11
        private const val TRIP_HOURS_BETWEEN = 5
        private const val TRIP_MIN_METRES = 100_000.0
        private const val ERAS = 3
        private const val ROUTES_PER_ERA = 2
        private const val ERA_GROWTH = 0.4
        private val MORNING_CHANCE = doubleArrayOf(0.3, 0.5, 0.8)
        private val EVENING_CHANCE = doubleArrayOf(0.2, 0.35, 0.6)
        private const val EXPLORATIONS = 12
        private const val USUAL_MIN_METRES = 350.0
        private const val USUAL_MAX_METRES = 800.0
        private const val FAR_MIN_METRES = 700.0
        private const val FAR_MAX_METRES = 1_500.0
        private const val WALKING_MPS = 1.35
        private const val STEP_METRES = 8.0
        private const val JITTER_METRES = 3.0
        private const val ACCURACY = 8f
    }
}

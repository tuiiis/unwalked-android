package lt.unwalked.data.photos

import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.IOException
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import lt.unwalked.domain.tracking.GeoMath
import lt.unwalked.domain.tracking.GeoMath.METRES_PER_LAT
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber

class PlacePhotos(
    private val token: String,
    private val store: SharedPreferences? = null,
    private val client: OkHttpClient = OkHttpClient(),
) {
    private val cache = HashMap<Long, String?>()
    private val loading = HashMap<Long, Deferred<String?>>()
    private val mutex = Mutex()
    private val busyUntil = ConcurrentHashMap<String, Long>()

    suspend fun forget() {
        mutex.withLock {
            cache.clear()
            loading.clear()
        }
        store?.edit { clear() }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val streetLevel: Boolean get() = token.isNotBlank()

    suspend fun thumbnail(id: Long, lat: Double, lon: Double, name: String): String? {
        mutex.withLock { if (cache.containsKey(id)) return cache[id] }
        store?.getString(key(id), null)?.takeIf { it.isNotEmpty() }?.let { url ->
            mutex.withLock { cache[id] = url }
            return url
        }
        val job = mutex.withLock {
            loading.getOrPut(id) { scope.async { find(id, lat, lon, name) } }
        }
        return job.await()
    }

    private suspend fun find(id: Long, lat: Double, lon: Double, name: String): String? {
        val started = System.currentTimeMillis()
        val (main, street) = coroutineScope {
            val main = async { runCatching { wikidata(lat, lon, name) } }
            val street = async { if (streetLevel) runCatching { mapillary(lat, lon) } else Result.success(null) }
            main.await() to street.await()
        }
        val known = listOfNotNull(main.getOrNull(), street.getOrNull())
        val enough = best(known)?.let { it.shows == Shows.Building || (it.shows == Shows.Place && it.season != Season.Bare) } == true
        val nearby = if (enough) Result.success(null) else runCatching { commonsNearby(lat, lon, name) }
        val answers = listOf(main, nearby, street)
        val photo = best(answers.mapNotNull { it.getOrNull() })
        val url = photo?.url
        val sure = photo?.shows == Shows.Place || answers.all { it.isSuccess }
        val failures = answers.mapIndexedNotNull { index, answer -> answer.exceptionOrNull()?.let { "${SOURCES[index]}: ${it.message}" } }
        Timber.i("Photo for %d in %d ms, found %b, failed sources %d %s", id, System.currentTimeMillis() - started, url != null, failures.size, failures)
        mutex.withLock {
            loading.remove(id)
            if (sure || url != null) cache[id] = url
        }
        if (sure && url != null) store?.edit { putString(key(id), url) }
        return url
    }

    private fun commonsNearby(lat: Double, lon: Double, name: String): Photo? {
        val search = "https://commons.wikimedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("generator", "geosearch")
            .addQueryParameter("ggscoord", "$lat|$lon")
            .addQueryParameter("ggsradius", "$COMMONS_RADIUS_METRES")
            .addQueryParameter("ggsnamespace", "6")
            .addQueryParameter("ggslimit", "20")
            .addQueryParameter("prop", "imageinfo|coordinates")
            .addQueryParameter("colimit", "max")
            .addQueryParameter("iiprop", "url|extmetadata")
            .addQueryParameter("iiextmetadatafilter", TAKEN)
            .addQueryParameter("iiurlwidth", "$COMMONS_WIDTH")
            .addQueryParameter("format", "json")
            .build()
        val pages = JSONObject(get(search)).optJSONObject("query")?.optJSONObject("pages") ?: return null
        val files = pages.keys().asSequence().map { pages.getJSONObject(it) }.mapNotNull { page ->
            val title = page.optString("title").removePrefix("File:")
            val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: return@mapNotNull null
            if (!PHOTO_EXTENSIONS.any { title.lowercase().endsWith(it) }) return@mapNotNull null
            val at = page.optJSONArray("coordinates")?.optJSONObject(0) ?: return@mapNotNull null
            val photo = photo(info, lat, if (NameMatch.similar(title.substringBeforeLast('.'), name)) Shows.Place else Shows.Surroundings) ?: return@mapNotNull null
            photo to GeoMath.distanceMeters(lat, lon, at.getDouble("lat"), at.getDouble("lon"))
        }.toList()
        return files.map { it.first }.filter { it.shows == Shows.Place }.minByOrNull { it.season }
            ?: files.filter { it.second <= COMMONS_CLOSE_METRES }.minWithOrNull(compareBy({ it.first.season }, { it.second }))?.first
    }

    private fun photo(info: JSONObject, lat: Double, shows: Shows): Photo? {
        val url = info.optString("thumburl").takeIf { it.isNotBlank() } ?: return null
        return Photo(url, Season.from(taken(info), lat), shows)
    }

    private fun wikidata(lat: Double, lon: Double, name: String): Photo? {
        val query = """
            SELECT ?image (GROUP_CONCAT(DISTINCT ?label; separator="|") AS ?names) WHERE {
              SERVICE wikibase:around { ?item wdt:P625 ?where . bd:serviceParam wikibase:center "Point($lon $lat)"^^geo:wktLiteral . bd:serviceParam wikibase:radius "$WIKIDATA_RADIUS_KM" . }
              ?item wdt:P18 ?image .
              ?item rdfs:label|skos:altLabel ?label . FILTER(LANG(?label) IN ("lt", "en", "ru", "pl"))
            } GROUP BY ?image LIMIT 20
        """.trimIndent()
        val search = "https://query.wikidata.org/sparql".toHttpUrl().newBuilder()
            .addQueryParameter("query", query)
            .addQueryParameter("format", "json")
            .build()
        val rows = JSONObject(get(search)).getJSONObject("results").getJSONArray("bindings")
        val file = (0 until rows.length()).map { rows.getJSONObject(it) }.firstOrNull { row ->
            row.getJSONObject("names").getString("value").split('|').any { NameMatch.similar(it, name) }
        }?.getJSONObject("image")?.getString("value")?.substringAfter("Special:FilePath/") ?: return null
        val title = URLDecoder.decode(file, "UTF-8")
        if (PHOTO_EXTENSIONS.none { title.lowercase().endsWith(it) }) return null
        return Photo(commonsThumbnail(title), runCatching { taken(title, lat) }.getOrDefault(Season.Unclear), Shows.Place)
    }

    private fun taken(title: String, lat: Double): Season {
        val info = "https://commons.wikimedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("titles", "File:$title")
            .addQueryParameter("prop", "imageinfo")
            .addQueryParameter("iiprop", "extmetadata")
            .addQueryParameter("iiextmetadatafilter", TAKEN)
            .addQueryParameter("format", "json")
            .build()
        val pages = JSONObject(get(info)).getJSONObject("query").getJSONObject("pages")
        return pages.keys().asSequence().map { pages.getJSONObject(it) }
            .firstNotNullOfOrNull { it.optJSONArray("imageinfo")?.optJSONObject(0) }
            .let { Season.from(taken(it), lat) }
    }

    private fun taken(info: JSONObject?): String? = info?.optJSONObject("extmetadata")?.optJSONObject(TAKEN)?.optString("value")

    private fun get(url: HttpUrl): String {
        if (System.currentTimeMillis() < (busyUntil[url.host] ?: 0L)) throw IOException("Waiting for ${url.host}")
        return client.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute().use { response ->
            if (response.code == TOO_MANY_REQUESTS) {
                val seconds = response.header("Retry-After")?.toLongOrNull() ?: BUSY_SECONDS
                busyUntil[url.host] = System.currentTimeMillis() + seconds * 1000
            }
            val body = if (response.isSuccessful) response.body.string() else throw IOException("HTTP ${response.code}")
            if (body.trimStart().startsWith("{") && JSONObject(body).has("error")) throw IOException("API error")
            body
        }
    }

    private fun mapillary(lat: Double, lon: Double): Photo? {
        val now = System.currentTimeMillis()
        val shot = streetShots(lat, lon, CLOSE_METERS).ifEmpty { streetShots(lat, lon, RADIUS_METERS) }.minByOrNull { it.score(lat, lon, now) } ?: return null
        return Photo(shot.url, shot.season, if (shot.shows(lat, lon)) Shows.Building else Shows.Surroundings)
    }

    private fun streetShots(lat: Double, lon: Double, radius: Double): List<StreetShot> {
        val dLat = radius / METRES_PER_LAT
        val dLon = radius / (METRES_PER_LAT * cos(Math.toRadians(lat)))
        val url = "https://graph.mapillary.com/images".toHttpUrl().newBuilder()
            .addQueryParameter("access_token", token)
            .addQueryParameter("fields", "thumb_256_url,computed_geometry,computed_compass_angle,compass_angle,quality_score,captured_at,is_pano")
            .addQueryParameter("bbox", "${lon - dLon},${lat - dLat},${lon + dLon},${lat + dLat}")
            .addQueryParameter("limit", "100")
            .build()
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val data = JSONObject(response.body.string()).optJSONArray("data") ?: throw IOException("No data from Mapillary")
            return (0 until data.length()).mapNotNull { i -> StreetShot.from(data.getJSONObject(i)) }
        }
    }

    internal companion object {
        const val CLOSE_METERS = 40.0
        const val RADIUS_METERS = 120.0
        const val TOO_MANY_REQUESTS = 429
        const val BUSY_SECONDS = 30L
        val SOURCES = listOf("wikidata", "commons", "mapillary")
        const val WIKIDATA_RADIUS_KM = 0.08
        const val COMMONS_WIDTH = 320
        const val THUMBNAIL_WIDTH = 330
        const val COMMONS_RADIUS_METRES = 60
        const val COMMONS_CLOSE_METRES = 25.0
        val PHOTO_EXTENSIONS = listOf(".jpg", ".jpeg", ".png", ".webp")

        private const val TAKEN = "DateTimeOriginal"

        fun key(id: Long) = "photo5_$id"

        fun commonsThumbnail(title: String): String {
            val file = title.replace(' ', '_')
            val hash = MessageDigest.getInstance("MD5").digest(file.toByteArray()).joinToString("") { "%02x".format(it) }
            return "https://upload.wikimedia.org".toHttpUrl().newBuilder()
                .addPathSegments("wikipedia/commons/thumb/${hash.take(1)}/${hash.take(2)}")
                .addPathSegment(file)
                .addPathSegment("${THUMBNAIL_WIDTH}px-$file")
                .build()
                .toString()
        }

        fun best(photos: List<Photo>): Photo? {
            if (photos.isEmpty()) return null
            val clearest = photos.filter { it.shows == photos.minOf(Photo::shows) }
            return clearest.first().takeIf { it.shows == Shows.Place && it.season != Season.Bare } ?: clearest.minByOrNull { it.season }
        }

        const val USER_AGENT = "Unwalked/0.1 (student diploma project)"

        fun bearing(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): Double {
            val dLon = (toLon - fromLon) * cos(Math.toRadians(fromLat))
            return (Math.toDegrees(atan2(dLon, toLat - fromLat)) + 360) % 360
        }

        fun angleBetween(a: Double, b: Double): Double = abs(((a - b + 540) % 360) - 180)
    }
}

internal enum class Shows { Place, Building, Surroundings }

internal class Photo(val url: String, val season: Season, val shows: Shows)

internal class StreetShot(
    val url: String,
    val lat: Double,
    val lon: Double,
    val compass: Double?,
    val quality: Double?,
    val capturedAt: Long?,
    val pano: Boolean,
) {
    val season: Season get() = capturedAt?.let { Season.at(it, lat) } ?: Season.Unclear

    fun shows(placeLat: Double, placeLon: Double): Boolean =
        !pano && offCentre(placeLat, placeLon) <= IN_FRAME_DEGREES && GeoMath.distanceMeters(lat, lon, placeLat, placeLon) in TOO_CLOSE_METRES..TOO_FAR_METRES

    private fun offCentre(placeLat: Double, placeLon: Double): Double =
        compass?.let { PlacePhotos.angleBetween(it, PlacePhotos.bearing(lat, lon, placeLat, placeLon)) } ?: UNKNOWN_DIRECTION

    fun score(placeLat: Double, placeLon: Double, now: Long): Double {
        val distance = GeoMath.distanceMeters(lat, lon, placeLat, placeLon)
        val blur = (1 - (quality ?: UNKNOWN_QUALITY)) * QUALITY_WEIGHT
        val age = capturedAt?.let { (now - it).coerceAtLeast(0) / YEAR_MILLIS * AGE_WEIGHT } ?: UNKNOWN_AGE
        return distance * DISTANCE_WEIGHT + offCentre(placeLat, placeLon) * DIRECTION_WEIGHT + blur + age + season.ordinal * SEASON_WEIGHT +
            (if (shows(placeLat, placeLon)) 0.0 else HIDDEN_PENALTY) + if (pano) PANO_PENALTY else 0.0
    }

    companion object {
        private const val DISTANCE_WEIGHT = 2.0
        private const val DIRECTION_WEIGHT = 1.5
        private const val QUALITY_WEIGHT = 80.0
        private const val UNKNOWN_QUALITY = 0.5
        private const val AGE_WEIGHT = 5.0
        private const val UNKNOWN_AGE = 25.0
        private const val HIDDEN_PENALTY = 200.0
        private const val PANO_PENALTY = 100.0
        private const val IN_FRAME_DEGREES = 30.0
        private const val UNKNOWN_DIRECTION = 90.0
        private const val TOO_CLOSE_METRES = 8.0
        private const val TOO_FAR_METRES = 30.0
        private const val SEASON_WEIGHT = 30.0
        private const val YEAR_MILLIS = 365.25 * 24 * 60 * 60 * 1000

        fun from(json: JSONObject): StreetShot? {
            val url = json.optString("thumb_256_url").takeIf { it.isNotBlank() } ?: return null
            val coordinates = json.optJSONObject("computed_geometry")?.optJSONArray("coordinates") ?: return null
            return StreetShot(
                url,
                coordinates.getDouble(1),
                coordinates.getDouble(0),
                listOf("computed_compass_angle", "compass_angle").firstOrNull(json::has)?.let(json::getDouble),
                if (json.has("quality_score")) json.getDouble("quality_score") else null,
                if (json.has("captured_at")) json.getLong("captured_at") else null,
                json.optBoolean("is_pano"),
            )
        }
    }
}

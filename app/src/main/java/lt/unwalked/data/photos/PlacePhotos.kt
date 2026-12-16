package lt.unwalked.data.photos

import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.IOException
import java.net.URLDecoder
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
        val answers = coroutineScope {
            listOfNotNull(
                async { runCatching { wikidata(lat, lon, name) } },
                async { runCatching { commonsNearby(lat, lon, name) } },
                if (streetLevel) async { runCatching { mapillary(lat, lon) } } else null,
            ).map { it.await() }
        }
        val url = answers.firstNotNullOfOrNull { it.getOrNull() }
        val sure = url != null || answers.all { it.isSuccess }
        val failures = answers.mapIndexedNotNull { index, answer -> answer.exceptionOrNull()?.let { "${SOURCES[index]}: ${it.message}" } }
        Timber.i("Photo for %d in %d ms, found %b, failed sources %d %s", id, System.currentTimeMillis() - started, url != null, failures.size, failures)
        mutex.withLock {
            loading.remove(id)
            if (sure) cache[id] = url
        }
        if (url != null) store?.edit { putString(key(id), url) }
        return url
    }

    private fun commonsNearby(lat: Double, lon: Double, name: String): String? {
        val search = "https://commons.wikimedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("generator", "geosearch")
            .addQueryParameter("ggscoord", "$lat|$lon")
            .addQueryParameter("ggsradius", "$COMMONS_RADIUS_METRES")
            .addQueryParameter("ggsnamespace", "6")
            .addQueryParameter("ggslimit", "20")
            .addQueryParameter("prop", "imageinfo|coordinates")
            .addQueryParameter("colimit", "max")
            .addQueryParameter("iiprop", "url")
            .addQueryParameter("iiurlwidth", "$COMMONS_WIDTH")
            .addQueryParameter("format", "json")
            .build()
        val pages = get(search)?.let { JSONObject(it).optJSONObject("query")?.optJSONObject("pages") } ?: return null
        val files = pages.keys().asSequence().map { pages.getJSONObject(it) }.mapNotNull { page ->
            val title = page.optString("title").removePrefix("File:")
            val thumb = page.optJSONArray("imageinfo")?.optJSONObject(0)?.optString("thumburl")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (!PHOTO_EXTENSIONS.any { title.lowercase().endsWith(it) }) return@mapNotNull null
            val at = page.optJSONArray("coordinates")?.optJSONObject(0) ?: return@mapNotNull null
            Triple(title.substringBeforeLast('.'), thumb, GeoMath.distanceMeters(lat, lon, at.getDouble("lat"), at.getDouble("lon")))
        }.toList()
        return (files.firstOrNull { NameMatch.similar(it.first, name) } ?: files.filter { it.third <= COMMONS_CLOSE_METRES }.minByOrNull { it.third })?.second
    }

    private fun wikidata(lat: Double, lon: Double, name: String): String? {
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
        val file = get(search)?.let { body ->
            val rows = JSONObject(body).getJSONObject("results").getJSONArray("bindings")
            (0 until rows.length()).map { rows.getJSONObject(it) }.firstOrNull { row ->
                row.getJSONObject("names").getString("value").split('|').any { NameMatch.similar(it, name) }
            }?.getJSONObject("image")?.getString("value")?.substringAfter("Special:FilePath/")
        } ?: return null
        val info = "https://commons.wikimedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("titles", "File:${URLDecoder.decode(file, "UTF-8")}")
            .addQueryParameter("prop", "imageinfo")
            .addQueryParameter("iiprop", "url")
            .addQueryParameter("iiurlwidth", "$COMMONS_WIDTH")
            .addQueryParameter("format", "json")
            .build()
        return get(info)?.let { body ->
            val pages = JSONObject(body).getJSONObject("query").getJSONObject("pages")
            pages.keys().asSequence().map { pages.getJSONObject(it) }.firstNotNullOfOrNull { page ->
                page.optJSONArray("imageinfo")?.optJSONObject(0)?.optString("thumburl")?.takeIf { it.isNotBlank() }
            }
        }
    }

    private fun get(url: HttpUrl): String? =
        client.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute().use { response ->
            val body = if (response.isSuccessful) response.body.string() else throw IOException("HTTP ${response.code}")
            if (body.trimStart().startsWith("{") && JSONObject(body).has("error")) throw IOException("API error")
            body
        }

    private fun mapillary(lat: Double, lon: Double): String? {
        val dLat = RADIUS_METERS / METRES_PER_LAT
        val dLon = RADIUS_METERS / (METRES_PER_LAT * cos(Math.toRadians(lat)))
        val url = "https://graph.mapillary.com/images".toHttpUrl().newBuilder()
            .addQueryParameter("access_token", token)
            .addQueryParameter("fields", "thumb_256_url,computed_geometry,compass_angle,quality_score,captured_at,is_pano")
            .addQueryParameter("bbox", "${lon - dLon},${lat - dLat},${lon + dLon},${lat + dLat}")
            .addQueryParameter("limit", "100")
            .build()
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val data = JSONObject(response.body.string()).optJSONArray("data") ?: throw IOException("No data from Mapillary")
            val shots = (0 until data.length()).mapNotNull { i -> StreetShot.from(data.getJSONObject(i)) }
            val now = System.currentTimeMillis()
            return shots.minByOrNull { it.score(lat, lon, now) }?.url
        }
    }

    internal companion object {
        const val RADIUS_METERS = 120.0
        val SOURCES = listOf("wikidata", "commons", "mapillary")
        const val WIKIDATA_RADIUS_KM = 0.08
        const val COMMONS_WIDTH = 320
        const val COMMONS_RADIUS_METRES = 60
        const val COMMONS_CLOSE_METRES = 25.0
        val PHOTO_EXTENSIONS = listOf(".jpg", ".jpeg", ".png", ".webp")

        fun key(id: Long) = "photo4_$id"
        const val USER_AGENT = "Unwalked/0.1 (student diploma project)"

        fun bearing(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): Double {
            val dLon = (toLon - fromLon) * cos(Math.toRadians(fromLat))
            return (Math.toDegrees(atan2(dLon, toLat - fromLat)) + 360) % 360
        }

        fun angleBetween(a: Double, b: Double): Double = abs(((a - b + 540) % 360) - 180)
    }
}

internal class StreetShot(
    val url: String,
    val lat: Double,
    val lon: Double,
    val compass: Double?,
    val quality: Double?,
    val capturedAt: Long?,
    val pano: Boolean,
) {
    fun score(placeLat: Double, placeLon: Double, now: Long): Double {
        val distance = GeoMath.distanceMeters(lat, lon, placeLat, placeLon)
        val facing = compass?.let { PlacePhotos.angleBetween(it, PlacePhotos.bearing(lat, lon, placeLat, placeLon)) } ?: 90.0
        val blur = (1 - (quality ?: UNKNOWN_QUALITY)) * QUALITY_WEIGHT
        val age = capturedAt?.let { (now - it).coerceAtLeast(0) / YEAR_MILLIS * AGE_WEIGHT } ?: UNKNOWN_AGE
        return distance + facing + blur + age + if (pano) PANO_PENALTY else 0.0
    }

    companion object {
        private const val QUALITY_WEIGHT = 80.0
        private const val UNKNOWN_QUALITY = 0.5
        private const val AGE_WEIGHT = 5.0
        private const val UNKNOWN_AGE = 25.0
        private const val PANO_PENALTY = 100.0
        private const val YEAR_MILLIS = 365.25 * 24 * 60 * 60 * 1000

        fun from(json: JSONObject): StreetShot? {
            val url = json.optString("thumb_256_url").takeIf { it.isNotBlank() } ?: return null
            val coordinates = json.optJSONObject("computed_geometry")?.optJSONArray("coordinates") ?: return null
            return StreetShot(
                url,
                coordinates.getDouble(1),
                coordinates.getDouble(0),
                if (json.has("compass_angle")) json.getDouble("compass_angle") else null,
                if (json.has("quality_score")) json.getDouble("quality_score") else null,
                if (json.has("captured_at")) json.getLong("captured_at") else null,
                json.optBoolean("is_pano"),
            )
        }
    }
}

package lt.ehu.unwalked.core.ui.map

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.tan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import lt.ehu.unwalked.domain.route.LatLon
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter
import timber.log.Timber

class MapFrame(points: List<LatLon>, private val width: Float, private val height: Float, inset: Float) {
    private val west = points.minOf { x(it.lon) }
    private val east = points.maxOf { x(it.lon) }
    private val north = points.minOf { y(it.lat) }
    private val south = points.maxOf { y(it.lat) }
    private val scale = minOf((width - 2 * inset) / (east - west).coerceAtLeast(MIN_SPAN), (height - 2 * inset) / (south - north).coerceAtLeast(MIN_SPAN))

    val centre = LatLon((points.minOf { it.lat } + points.maxOf { it.lat }) / 2, (points.minOf { it.lon } + points.maxOf { it.lon }) / 2)

    fun zoom(density: Float): Double = log2(scale / density / TILE)

    fun place(point: LatLon): Offset =
        Offset((width / 2 + (x(point.lon) - x(centre.lon)) * scale).toFloat(), (height / 2 + (y(point.lat) - y(centre.lat)) * scale).toFloat())

    fun pixels(metres: Double): Float = (metres / (EQUATOR * cos(Math.toRadians(centre.lat))) * scale).toFloat()

    private fun x(lon: Double) = (lon + 180) / 360

    private fun y(lat: Double) = (1 - ln(tan(PI / 4 + Math.toRadians(lat) / 2)) / PI) / 2

    private companion object {
        const val TILE = 512.0
        const val EQUATOR = 40_075_016.7
        val MIN_SPAN = 2.0.pow(-16)
    }
}

suspend fun mapPicture(context: Context, frame: MapFrame, width: Int, height: Int, density: Float, dark: Boolean): ImageBitmap? = withContext(Dispatchers.Main) {
    suspendCancellableCoroutine { waiting ->
        val options = MapSnapshotter.Options((width / density).toInt(), (height / density).toInt())
            .withPixelRatio(density)
            .withStyleBuilder(if (dark) Style.Builder().fromJson(MapStyle.dark) else Style.Builder().fromUri(MapStyle.LIGHT))
            .withCameraPosition(CameraPosition.Builder().target(LatLng(frame.centre.lat, frame.centre.lon)).zoom(frame.zoom(density)).build())
            .withLogo(false)
            .withAttribution(false)
        val snapshotter = MapSnapshotter(context, options)
        waiting.invokeOnCancellation { snapshotter.cancel() }
        snapshotter.start({ snapshot -> if (waiting.isActive) waiting.resume(snapshot.bitmap.asImageBitmap()) }) { error ->
            Timber.w("Map picture failed: %s", error)
            if (waiting.isActive) waiting.resume(null)
        }
    }
}

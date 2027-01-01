package lt.unwalked.core.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.uber.h3core.H3Core
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import lt.unwalked.core.ui.components.colorOf
import lt.unwalked.core.ui.components.icon
import lt.unwalked.core.ui.theme.BLUR_SUPPORTED
import lt.unwalked.core.ui.theme.LocalPalette
import lt.unwalked.core.ui.theme.PaletteColors
import lt.unwalked.domain.recommendation.CategoryGroup
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.tracking.GeoMath
import lt.unwalked.domain.tracking.Streak
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.TransitionOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

data class HeatCell(val cell: Long, val passes: Int)

data class MapMarker(val lat: Double, val lon: Double, val label: String? = null)

data class MapPlace(val id: Long, val lat: Double, val lon: Double, val group: CategoryGroup = CategoryGroup.Other)

data class MapStop(val lat: Double, val lon: Double, val number: Int)

@Composable
fun HeatMap(
    h3: H3Core,
    cells: List<HeatCell>,
    modifier: Modifier = Modifier,
    streaks: List<Streak> = emptyList(),
    route: List<LatLon> = emptyList(),
    later: List<LatLon> = emptyList(),
    stops: List<MapStop> = emptyList(),
    walking: Boolean = false,
    dimTrail: Boolean = false,
    fitKey: Any? = null,
    marker: MapMarker? = null,
    position: MapMarker? = null,
    fitToRoute: Boolean = false,
    fitToPlaces: Boolean = false,
    fitToStreaks: Boolean = false,
    focusSelected: Boolean = false,
    revealPlaces: Boolean = false,
    coveredBottom: Float = 0f,
    coveredTop: Dp = 0.dp,
    initialCentre: LatLon = LatLon.VILNIUS,
    startAt: LatLon? = null,
    walkedStreets: suspend (List<Streak>) -> List<GlowLine> = { emptyList() },
    showLoading: Boolean = true,
    places: List<MapPlace> = emptyList(),
    selectedPlace: Long? = null,
    onPlaceClick: (Long?) -> Unit = {},
    cities: List<LatLon> = emptyList(),
    focus: LatLon? = null,
    onFocused: () -> Unit = {},
) {
    val palette = LocalPalette.current
    val currentWalking by rememberUpdatedState(walking)
    val currentDimTrail by rememberUpdatedState(dimTrail)
    val currentOnPlaceClick by rememberUpdatedState(onPlaceClick)
    val context = LocalContext.current
    val density = LocalDensity.current
    val pinIcons = PinGroups.associateWith { rememberVectorPainter(it.icon()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var centred by remember { mutableStateOf(false) }
    var morph by remember { mutableStateOf(TrailMorph.EMPTY) }
    var revealed by remember { mutableStateOf(false) }
    var building by remember { mutableStateOf(false) }
    val zoom = remember { MutableStateFlow(13.0) }
    val mapView = remember { MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(BLUR_SUPPORTED)).apply { onCreate(Bundle()) } }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { loaded ->
            map = loaded
            loaded.addOnCameraMoveListener { zoom.value = loaded.cameraPosition.zoom }
            loaded.addOnCameraIdleListener { zoom.value = loaded.cameraPosition.zoom }
            loaded.uiSettings.isAttributionEnabled = true
            loaded.uiSettings.attributionGravity = Gravity.TOP or Gravity.END
            val margin = with(density) { ATTRIBUTION_MARGIN_DP.dp.roundToPx() }
            loaded.uiSettings.setAttributionMargins(0, margin + with(density) { coveredTop.roundToPx() }, margin, 0)
            loaded.uiSettings.isLogoEnabled = false
            loaded.uiSettings.isCompassEnabled = false
            loaded.uiSettings.isRotateGesturesEnabled = false
            loaded.cameraPosition = CameraPosition.Builder().target(LatLng(initialCentre.lat, initialCentre.lon)).zoom(13.2).build()
            loaded.setStyle(if (palette.isDark) Style.Builder().fromJson(MapStyle.dark) else Style.Builder().fromUri(MapStyle.LIGHT)) { ready ->
                ready.addSource(GeoJsonSource(TRAIL))
                ready.addSource(GeoJsonSource(ROUTE))
                ready.addSource(GeoJsonSource(LATER))
                ready.addSource(GeoJsonSource(STOPS))
                ready.addSource(GeoJsonSource(CITIES))
                ready.addSource(GeoJsonSource(MARKER))
                ready.addSource(GeoJsonSource(POSITION))
                trailLayers(palette).forEach { ready.addLayerBelow(it, if (palette.isDark) MapStyle.DARK_LABELS else MapStyle.LIGHT_LABELS) }
                routeLayers(palette.route.toArgb(), palette.isDark).forEach(ready::addLayer)
                ready.addWalk(palette, density)
                cityDots(palette.accent, palette.isDark).forEach(ready::addLayer)
                ready.addSource(GeoJsonSource(PLACES))
                ready.addSource(GeoJsonSource(CHOSEN))
                ready.addPins(palette, pinIcons, density)
                placeDots(PLACES, kindColor(palette), PLACE_DOT_RADIUS, PLACE_GLOW_OPACITY).forEach(ready::addLayer)
                placePins(PLACES).forEach(ready::addLayer)
                placeDots(CHOSEN, kindColor(palette), CHOSEN_DOT_RADIUS, CHOSEN_GLOW_OPACITY).forEach(ready::addLayer)
                placePins(CHOSEN).forEach(ready::addLayer)
                loaded.addOnMapClickListener { tapped ->
                    val screen = loaded.projection.toScreenLocation(tapped)
                    val area = RectF(screen.x - TAP_SLOP, screen.y - TAP_SLOP, screen.x + TAP_SLOP, screen.y + TAP_SLOP)
                    val hit = loaded.queryRenderedFeatures(area, *pinLayers(CHOSEN), "$CHOSEN-dot", *pinLayers(PLACES), "$PLACES-dot").firstOrNull()
                    currentOnPlaceClick(hit?.getNumberProperty(PLACE_ID)?.toLong())
                    hit != null
                }
                val markerColor = Expression.color(palette.route.toArgb())
                ready.addLayer(dotBloom("$MARKER-bloom", MARKER, markerColor, Expression.literal(24f)))
                ready.addLayer(dotCore(MARKER, MARKER, markerColor, Expression.literal(7f)))
                val positionColor = Expression.color(palette.accent.toArgb())
                ready.addLayer(dotBloom("$POSITION-bloom", POSITION, positionColor, Expression.literal(22f)))
                ready.addLayer(dotCore(POSITION, POSITION, positionColor, Expression.literal(6f)))
                style = ready
            }
        }
    }

    LaunchedEffect(style, morph) {
        val ready = style ?: return@LaunchedEffect
        val shape = morph
        zoom.map { (it.coerceIn(MORPH_MIN_ZOOM, MORPH_MAX_ZOOM) / MORPH_QUANTUM).roundToInt() * MORPH_QUANTUM }
            .distinctUntilChanged()
            .conflate()
            .collect { level ->
                val collection = withContext(Dispatchers.Default) { lineFeatures(shape.shape(level)) }
                ready.source(TRAIL)?.setGeoJson(collection)
                if (!revealed && shape !== TrailMorph.EMPTY) {
                    ready.showTrail(true, REVEAL_MILLIS, if (currentWalking || currentDimTrail) WALKING_TRAIL else 1f)
                    revealed = true
                }
            }
    }

    LaunchedEffect(style, streaks) {
        val ready = style ?: return@LaunchedEffect
        val network = async { walkedStreets(streaks) }
        val cached = withTimeoutOrNull(QUICK_MILLIS) { network.await() }
        if (cached == null) {
            building = true
            ready.showTrail(false, SWAP_MILLIS)
        }
        val streets = cached ?: network.await()
        val rebuilt = withContext(Dispatchers.Default) { TrailMorph.build(streaks, streets) }
        if (revealed && cached != null) {
            ready.showTrail(false, SWAP_MILLIS)
            delay(SWAP_MILLIS)
        }
        revealed = false
        morph = rebuilt
        building = false
    }

    LaunchedEffect(style, cities) {
        val ready = style ?: return@LaunchedEffect
        ready.source(CITIES)?.setGeoJson(FeatureCollection.fromFeatures(cities.map { Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)) }))
    }

    LaunchedEffect(style, focus, cells) {
        val target = map ?: return@LaunchedEffect
        if (style == null || focus == null || cells.isEmpty()) return@LaunchedEffect
        centred = true
        val around = cells.filter { cell -> h3.cellToLatLng(cell.cell).let { GeoMath.distanceMeters(it.lat, it.lng, focus.lat, focus.lon) } <= CITY_METRES }
        val centre = if (around.isEmpty()) focus else busiestArea(h3, around)
        target.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(centre.lat, centre.lon), SUMMARY_ZOOM))
        target.scrollBy(0f, -mapView.height * SUMMARY_SHIFT)
        onFocused()
    }

    LaunchedEffect(style, startAt) {
        val target = map ?: return@LaunchedEffect
        if (style != null && startAt != null && !centred && cells.isEmpty() && route.isEmpty() && marker == null) {
            target.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(startAt.lat, startAt.lon), START_ZOOM))
        }
    }

    LaunchedEffect(style, cells) {
        style ?: return@LaunchedEffect
        val target = map
        if (!centred && target != null && cells.isNotEmpty() && route.isEmpty() && marker == null) {
            centred = true
            val centre = busiestArea(h3, cells)
            target.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(centre.lat, centre.lon), SUMMARY_ZOOM))
            target.scrollBy(0f, -mapView.height * SUMMARY_SHIFT)
            val settled = target.cameraPosition
            target.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(settled).zoom(settled.zoom - LANDING_ZOOM_OUT).build()))
            target.animateCamera(CameraUpdateFactory.newCameraPosition(settled), LANDING_MILLIS)
        }
    }

    LaunchedEffect(style, walking, dimTrail, revealed) {
        val ready = style ?: return@LaunchedEffect
        ready.showWalk(walking)
        if (revealed) ready.showTrail(true, SWAP_MILLIS, if (walking || dimTrail) WALKING_TRAIL else 1f)
    }

    LaunchedEffect(style, later, stops) {
        val ready = style ?: return@LaunchedEffect
        ready.source(LATER)?.setGeoJson(line(later, smooth = false))
        ready.source(STOPS)?.setGeoJson(
            FeatureCollection.fromFeatures(
                stops.map { stop ->
                    Feature.fromGeometry(Point.fromLngLat(stop.lon, stop.lat)).apply {
                        addStringProperty(KIND, if (stop == stops.first()) "stop-next-${stop.number}" else "stop-${stop.number}")
                    }
                },
            ),
        )
    }

    LaunchedEffect(style, route, walking) {
        val ready = style ?: return@LaunchedEffect
        ready.source(ROUTE)?.setGeoJson(line(route, smooth = !walking))
    }

    LaunchedEffect(style, if (walking) fitKey else route, fitToRoute) {
        style ?: return@LaunchedEffect
        if (fitToRoute && route.size >= 2) {
            val bounds = LatLngBounds.Builder().includes(route.map { LatLng(it.lat, it.lon) }).build()
            map?.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 120, 160 + with(density) { coveredTop.roundToPx() }, 120, 120 + (mapView.height * coveredBottom).toInt()))
        }
    }

    LaunchedEffect(style, streaks, fitToStreaks, coveredBottom) {
        style ?: return@LaunchedEffect
        val points = if (fitToStreaks) MapArea.main(streaks.flatMap { it.points }) else emptyList()
        if (points.size < 2) return@LaunchedEffect
        val bounds = LatLngBounds.Builder().includes(points.map { LatLng(it.lat, it.lon) }).build()
        map?.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100, 100 + with(density) { coveredTop.roundToPx() }, 100, 100 + (mapView.height * coveredBottom).toInt()))
    }

    LaunchedEffect(style, selectedPlace, focusSelected) {
        val target = map ?: return@LaunchedEffect
        if (style == null || !focusSelected) return@LaunchedEffect
        val place = places.firstOrNull { it.id == selectedPlace } ?: return@LaunchedEffect
        val top = with(density) { (PLACE_CARD_DP.dp + coveredTop).toPx() }.toDouble()
        val bottom = mapView.height * coveredBottom.toDouble()
        val camera = CameraPosition.Builder()
            .target(LatLng(place.lat, place.lon))
            .zoom(maxOf(target.cameraPosition.zoom, PLACE_ZOOM))
            .padding(0.0, top, 0.0, bottom)
            .build()
        target.animateCamera(CameraUpdateFactory.newCameraPosition(camera), PLACE_MILLIS)
    }

    LaunchedEffect(style, places, fitToPlaces) {
        val target = map ?: return@LaunchedEffect
        if (style == null || !fitToPlaces || places.isEmpty()) return@LaunchedEffect
        val update = if (places.size == 1) {
            CameraUpdateFactory.newLatLngZoom(LatLng(places[0].lat, places[0].lon), 15.0)
        } else {
            CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(places.map { LatLng(it.lat, it.lon) }).build(), 100, 100 + with(density) { coveredTop.roundToPx() }, 100, 100 + (mapView.height * coveredBottom).toInt())
        }
        target.moveCamera(update)
    }

    LaunchedEffect(style, marker) {
        val ready = style ?: return@LaunchedEffect
        ready.source(MARKER)?.setGeoJson(point(marker))
        val target = map ?: return@LaunchedEffect
        marker ?: return@LaunchedEffect
        val nearest = cells.minByOrNull { cell -> h3.cellToLatLng(cell.cell).let { GeoMath.distanceMeters(it.lat, it.lng, marker.lat, marker.lon) } }?.let { h3.cellToLatLng(it.cell) }
        val update = if (nearest == null || GeoMath.distanceMeters(nearest.lat, nearest.lng, marker.lat, marker.lon) > CONTEXT_MAX_METERS) {
            CameraUpdateFactory.newLatLngZoom(LatLng(marker.lat, marker.lon), FOCUS_ZOOM)
        } else {
            val bounds = LatLngBounds.Builder().include(LatLng(marker.lat, marker.lon)).include(LatLng(nearest.lat, nearest.lng)).build()
            val padding = (mapView.width * 0.22f).toInt()
            val fitted = target.getCameraForLatLngBounds(bounds, intArrayOf(padding, padding * 2, padding, padding * 3))
            if (fitted == null) {
                CameraUpdateFactory.newLatLngZoom(LatLng(marker.lat, marker.lon), FOCUS_ZOOM)
            } else {
                CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(fitted).zoom(minOf(fitted.zoom, FOCUS_ZOOM)).build())
            }
        }
        target.animateCamera(update, FOCUS_MILLIS)
    }

    var revealedPlaces by remember { mutableIntStateOf(0) }
    LaunchedEffect(style, places, selectedPlace) {
        val ready = style ?: return@LaunchedEffect
        val chosen = places.firstOrNull { it.id == selectedPlace }
        ready.source(CHOSEN)?.setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(chosen?.let { placeFeature(it, true) })))
        val features = places.filter { it.id != selectedPlace }.map { placeFeature(it, false) }
        var shown = if (revealPlaces) revealedPlaces.coerceAtMost(features.size) else features.size
        while (shown < features.size) {
            ready.source(PLACES)?.setGeoJson(FeatureCollection.fromFeatures(features.take(shown)))
            revealedPlaces = shown
            shown += REVEAL_STEP
            delay(REVEAL_STEP_MILLIS)
        }
        ready.source(PLACES)?.setGeoJson(FeatureCollection.fromFeatures(features))
        revealedPlaces = features.size
    }

    LaunchedEffect(style, position) {
        val ready = style ?: return@LaunchedEffect
        ready.source(POSITION)?.setGeoJson(point(position))
    }

    Box(modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize(), onRelease = { it.onDestroy() })
        if (coveredTop > 0.dp) {
            Box(Modifier.fillMaxWidth().height(coveredTop).background(Brush.verticalGradient(listOf(palette.background.copy(alpha = VEIL_ALPHA), Color.Transparent))))
        }
        AnimatedVisibility(
            visible = building && showLoading,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center).padding(bottom = (coveredBottom * LOADER_LIFT_DP).dp),
        ) {
            CircularProgressIndicator(color = palette.accent, strokeWidth = 3.dp, modifier = Modifier.size(36.dp).semantics { contentDescription = "Building your map" })
        }
    }
}

private fun line(points: List<LatLon>, smooth: Boolean): FeatureCollection =
    if (points.size < 2) {
        FeatureCollection.fromFeatures(emptyList())
    } else {
        FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats((if (smooth) StreetGlow.routeLine(points) else points).map { Point.fromLngLat(it.lon, it.lat) })))
    }

private fun point(marker: MapMarker?): FeatureCollection =
    FeatureCollection.fromFeatures(listOfNotNull(marker?.let { Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)) }))

private fun glowColor(palette: PaletteColors): Expression =
    Expression.interpolate(
        Expression.linear(),
        Expression.get("passes"),
        Expression.stop(1, Expression.color(palette.heat[0].toArgb())),
        Expression.stop(3, Expression.color(palette.heat[1].toArgb())),
        Expression.stop(8, Expression.color(palette.heat[2].toArgb())),
        Expression.stop(20, Expression.color(palette.heat[3].toArgb())),
    )

private fun byZoom(vararg stops: Pair<Float, Float>): Expression =
    Expression.interpolate(
        Expression.exponential(1.6f),
        Expression.zoom(),
        *stops.map { Expression.stop(it.first, it.second) }.toTypedArray(),
    )

private fun trailLayers(palette: PaletteColors): List<LineLayer> = listOf(
    trailLayer(
        "$TRAIL-off-bloom",
        onStreet = false,
        width = byZoom(8.5f to 12f, 10f to 14f, 12f to 19f, 13.5f to 22f, 17f to 34f),
        blur = byZoom(8.5f to 10f, 10f to 12f, 12f to 15f, 13.5f to 18f, 17f to 30f),
        palette = palette,
    ),
    trailLayer(
        "$TRAIL-off-core",
        onStreet = false,
        width = byZoom(8.5f to 1f, 10f to 1.2f, 12f to 2.5f, 13.5f to 6f, 17f to 10f),
        blur = byZoom(8.5f to 0.5f, 10f to 0.5f, 12f to 1f, 13.5f to 1f, 17f to 3f),
        palette = palette,
    ),
    trailLayer(
        "$TRAIL-bloom",
        onStreet = true,
        width = byZoom(8.5f to 12f, 10f to 14f, 12.5f to 22f, 14f to 15f, 15f to 18f, 17f to 34f),
        blur = byZoom(8.5f to 10f, 10f to 12f, 12.5f to 18f, 14f to 11f, 15f to 16f, 17f to 30f),
        palette = palette,
    ),
    trailLayer(
        "$TRAIL-halo",
        onStreet = true,
        width = byZoom(8.5f to 12f, 10f to 10f, 12.5f to 8f, 14f to 5f, 15f to 6f, 17f to 11f),
        blur = byZoom(8.5f to 8f, 10f to 6.5f, 12.5f to 5f, 14f to 2.5f, 15f to 3.5f, 17f to 7f),
        palette = palette,
    ),
    trailLayer(
        "$TRAIL-core",
        onStreet = true,
        width = byZoom(8.5f to 0.8f, 10f to 1f, 12.5f to 1.2f, 14f to 1.6f, 15f to 2f, 17f to 3.5f),
        blur = null,
        palette = palette,
    ),
)

private fun trailLayer(
    id: String,
    onStreet: Boolean,
    width: Expression,
    blur: Expression?,
    palette: PaletteColors,
    color: Expression = glowColor(palette),
): LineLayer =
    LineLayer(id, TRAIL)
        .withFilter(Expression.eq(Expression.get(ON_STREET), onStreet))
        .withProperties(
            *listOfNotNull(
                PropertyFactory.lineColor(color),
                PropertyFactory.lineWidth(width),
                blur?.let { PropertyFactory.lineBlur(it) },
                PropertyFactory.lineOpacity(0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ).toTypedArray(),
        )

private fun routeLayers(color: Int, dark: Boolean): List<LineLayer> {
    val glow = (ROUTE_GLOW_STEPS downTo 1).map { step ->
        val spread = step.toFloat() / ROUTE_GLOW_STEPS
        val width = byZoom(10f to 2f + 8f * spread, 14f to 2.8f + 13f * spread, 17f to 4f + 22f * spread)
        routeLayer("$ROUTE-glow-$step", color, width, opacity = (if (dark) 0.22f else 0.08f) * (1.1f - spread))
    }
    return glow + routeLayer(ROUTE, color, width = byZoom(10f to 2f, 14f to 2.8f, 17f to 4f), opacity = 1f)
}

private fun routeLayer(id: String, color: Int, width: Expression, opacity: Float): LineLayer =
    LineLayer(id, ROUTE).withProperties(
        PropertyFactory.lineColor(color),
        PropertyFactory.lineWidth(width),
        PropertyFactory.lineOpacity(opacity),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
    )

private fun Style.addWalk(palette: PaletteColors, density: Density) {
    val px = { dp: Float -> with(density) { dp.dp.toPx() } }
    addImage(ARROW, arrow(palette.background.toArgb(), px(ARROW_DP)))
    for (number in 1..MAX_STOPS) {
        addImage("stop-$number", badge(number, palette.panel.toArgb(), palette.route.toArgb(), palette.route.toArgb(), px(STOP_DP)))
        addImage("stop-next-$number", badge(number, palette.route.toArgb(), palette.panel.toArgb(), palette.panel.toArgb(), px(NEXT_STOP_DP)))
    }
    addLayer(
        LineLayer(LATER, LATER).withProperties(
            PropertyFactory.lineColor(palette.route.toArgb()),
            PropertyFactory.lineWidth(2f),
            PropertyFactory.lineOpacity(0.5f),
            PropertyFactory.lineDasharray(arrayOf(0.5f, 3f)),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        ),
    )
    addLayer(routeLayer(LEG, palette.route.toArgb(), width = byZoom(10f to 3f, 14f to 5f, 17f to 9f), opacity = 1f).withProperties(PropertyFactory.lineOffset(byZoom(10f to 0f, 14f to LANE_DP, 17f to 2 * LANE_DP))))
    addLayer(
        SymbolLayer(ARROW, ROUTE).withProperties(
            PropertyFactory.iconImage(ARROW),
            PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
            PropertyFactory.symbolSpacing(60f),
            PropertyFactory.iconOffset(byLane()),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
        ),
    )
    addLayer(
        SymbolLayer(STOPS, STOPS).withProperties(
            PropertyFactory.iconImage(Expression.get(KIND)),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ),
    )
    showWalk(false)
}

private fun Style.showWalk(walking: Boolean) {
    if (!isFullyLoaded) return
    val shown = { on: Boolean -> PropertyFactory.visibility(if (on) Property.VISIBLE else Property.NONE) }
    listOf(LATER, LEG, ARROW, STOPS).forEach { getLayer(it)?.setProperties(shown(walking)) }
    (1..ROUTE_GLOW_STEPS).map { "$ROUTE-glow-$it" }.plus(ROUTE).forEach { getLayer(it)?.setProperties(shown(!walking)) }
}

private fun byLane(): Expression =
    Expression.interpolate(
        Expression.exponential(1.6f),
        Expression.zoom(),
        Expression.stop(10f, Expression.literal(arrayOf(0f, 0f))),
        Expression.stop(14f, Expression.literal(arrayOf(0f, LANE_DP))),
        Expression.stop(17f, Expression.literal(arrayOf(0f, 2 * LANE_DP))),
    )

private fun arrow(color: Int, size: Float): Bitmap {
    val bitmap = createBitmap(size.roundToInt(), size.roundToInt())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = size * 0.2f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val path = Path().apply {
        moveTo(size * 0.38f, size * 0.25f)
        lineTo(size * 0.62f, size * 0.5f)
        lineTo(size * 0.38f, size * 0.75f)
    }
    AndroidCanvas(bitmap).drawPath(path, paint)
    return bitmap
}

private fun badge(number: Int, fill: Int, stroke: Int, text: Int, size: Float): Bitmap {
    val bitmap = createBitmap(size.roundToInt(), size.roundToInt())
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val middle = size / 2
    paint.color = stroke
    canvas.drawCircle(middle, middle, middle, paint)
    paint.color = fill
    canvas.drawCircle(middle, middle, middle * 0.88f, paint)
    paint.color = text
    paint.textSize = size * 0.55f
    paint.textAlign = Paint.Align.CENTER
    paint.typeface = Typeface.DEFAULT_BOLD
    canvas.drawText("$number", middle, middle - (paint.ascent() + paint.descent()) / 2, paint)
    return bitmap
}

private fun placeFeature(place: MapPlace, selected: Boolean): Feature =
    Feature.fromGeometry(Point.fromLngLat(place.lon, place.lat)).apply {
        addNumberProperty(PLACE_ID, place.id)
        addBooleanProperty(SELECTED, selected)
        addStringProperty(KIND, if (place.group in PinGroups) place.group.name else CategoryGroup.Other.name)
    }

private fun pinLayers(source: String): Array<String> = (1 until PIN_FRAMES).map { "$source-pin-$it" }.toTypedArray()

private fun placePins(source: String): List<SymbolLayer> {
    val selected = Expression.get(SELECTED)
    val edge = { frame: Float -> DOTS_UNTIL_ZOOM + (PINS_FROM_ZOOM - DOTS_UNTIL_ZOOM) * frame / (PIN_FRAMES - 1) }
    return (1 until PIN_FRAMES).map { frame ->
        val shown = if (frame == PIN_FRAMES - 1) {
            Expression.step(Expression.zoom(), Expression.literal(0f), Expression.stop(edge(frame - 0.5f), 1f))
        } else {
            Expression.step(Expression.zoom(), Expression.literal(0f), Expression.stop(edge(frame - 0.5f), 1f), Expression.stop(edge(frame + 0.5f), 0f))
        }
        SymbolLayer("$source-pin-$frame", source).withProperties(
            PropertyFactory.iconImage(Expression.concat(Expression.literal("pin-"), Expression.get(KIND), Expression.switchCase(selected, Expression.literal("-selected"), Expression.literal("-$frame")))),
            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.iconOpacity(shown),
        )
    }
}

private fun kindColor(palette: PaletteColors): Expression = Expression.match(
    Expression.get(KIND),
    Expression.color(palette.otherPlace.toArgb()),
    *PinGroups.map { Expression.stop(it.name, Expression.color(palette.colorOf(it).toArgb())) }.toTypedArray(),
)

private fun placeDots(source: String, color: Expression, radius: Float, glow: Float): List<CircleLayer> {
    val fade = { from: Float, opacity: Float -> byZoom(CITY_DOT_ZOOM to from, DOTS_UNTIL_ZOOM to opacity, FIRST_PIN_ZOOM - DOT_SWAP_ZOOM to opacity, FIRST_PIN_ZOOM to 0f) }
    val size = { scale: Float -> byZoom(CITY_DOT_ZOOM to radius * scale * CITY_DOT_SHARE, DOTS_UNTIL_ZOOM to radius * scale) }
    return listOf(
        CircleLayer("$source-glow", source).withProperties(
            PropertyFactory.circleRadius(size(GLOW_SCALE)),
            PropertyFactory.circleColor(color),
            PropertyFactory.circleBlur(1f),
            PropertyFactory.circleOpacity(fade(glow / 3, glow)),
        ),
        CircleLayer("$source-dot", source).withProperties(
            PropertyFactory.circleRadius(size(1f)),
            PropertyFactory.circleColor(color),
            PropertyFactory.circleOpacity(fade(1f, 1f)),
        ),
    )
}

private fun cityDots(color: Color, dark: Boolean): List<CircleLayer> {
    val fade = { opacity: Float -> byZoom(CITY_LIGHTS_FULL_ZOOM to opacity, CITY_LIGHTS_OFF_ZOOM to 0f) }
    return listOf(
        CircleLayer("$CITIES-bloom", CITIES).withProperties(
            PropertyFactory.circleRadius(byZoom(2f to 12f, 8f to 26f)),
            PropertyFactory.circleColor(color.toArgb()),
            PropertyFactory.circleBlur(1f),
            PropertyFactory.circleOpacity(fade(if (dark) 0.75f else 0.5f)),
        ),
        CircleLayer(CITIES, CITIES).withProperties(
            PropertyFactory.circleRadius(byZoom(2f to 3f, 8f to 5f)),
            PropertyFactory.circleColor(if (dark) Color.White.toArgb() else color.toArgb()),
            PropertyFactory.circleOpacity(fade(1f)),
        ),
    )
}

private fun dotBloom(id: String, source: String, color: Expression, radius: Expression): CircleLayer =
    CircleLayer(id, source).withProperties(
        PropertyFactory.circleRadius(radius),
        PropertyFactory.circleColor(color),
        PropertyFactory.circleBlur(1f),
        PropertyFactory.circleOpacity(0.7f),
    )

private fun dotCore(id: String, source: String, color: Expression, radius: Expression): CircleLayer =
    CircleLayer(id, source).withProperties(
        PropertyFactory.circleRadius(radius),
        PropertyFactory.circleColor(color),
        PropertyFactory.circleStrokeColor(color),
        PropertyFactory.circleStrokeOpacity(0.5f),
        PropertyFactory.circleStrokeWidth(2f),
    )

private fun busiestArea(h3: H3Core, cells: List<HeatCell>): LatLon {
    val area = cells.groupBy { h3.cellToParent(it.cell, BUSIEST_AREA_RESOLUTION) }.maxBy { (_, inside) -> inside.sumOf { it.passes } }.value
    val weight = area.sumOf { it.passes }.toDouble()
    val centres = area.map { h3.cellToLatLng(it.cell) to it.passes }
    return LatLon(centres.sumOf { (c, w) -> c.lat * w } / weight, centres.sumOf { (c, w) -> c.lng * w } / weight)
}

private fun farToNear(city: Float, far: Float, near: Float): Expression =
    Expression.interpolate(
        Expression.linear(),
        Expression.zoom(),
        Expression.stop(CITY_ZOOM, city),
        Expression.stop(FAR_ZOOM, far),
        Expression.stop(NEAR_ZOOM, near),
    )

private fun trailOpacity(share: Float) = mapOf(
    "$TRAIL-off-bloom" to farToNear(0.03f * share, 0.08f * share, 0.15f * share),
    "$TRAIL-off-core" to farToNear(0.35f * share, 0.5f * share, 0.75f * share),
    "$TRAIL-bloom" to farToNear(0.05f * share, 0.25f * share, 0.35f * share),
    "$TRAIL-halo" to farToNear(0f, 0f, 0.6f * share),
    "$TRAIL-core" to farToNear(0.6f * share, 0.8f * share, 1f * share),
)

private fun Style.source(id: String): GeoJsonSource? = if (isFullyLoaded) getSource(id) as? GeoJsonSource else null

private fun Style.showTrail(shown: Boolean, millis: Long, share: Float = 1f) {
    if (!isFullyLoaded) return
    trailOpacity(share).forEach { (id, opacity) ->
        (getLayer(id) as? LineLayer)?.apply {
            lineOpacityTransition = TransitionOptions(millis, 0)
            setProperties(PropertyFactory.lineOpacity(if (shown) opacity else Expression.literal(0f)))
        }
    }
}

private fun lineFeatures(lines: List<GlowLine>): FeatureCollection =
    FeatureCollection.fromFeatures(
        lines.map { line ->
            Feature.fromGeometry(LineString.fromLngLats(line.points.map { Point.fromLngLat(it.lon, it.lat) })).apply {
                addNumberProperty("passes", line.passes)
                addBooleanProperty(ON_STREET, line.onStreet)
            }
        },
    )

private const val TRAIL = "trail"
private const val ROUTE = "route"
private const val LATER = "later"
private const val LEG = "leg"
private const val ARROW = "arrow"
private const val STOPS = "stops"
private const val MAX_STOPS = 5
private const val LANE_DP = 3f
private const val ARROW_DP = 14f
private const val STOP_DP = 24f
private const val NEXT_STOP_DP = 32f
private const val WALKING_TRAIL = 0.35f
private const val ROUTE_GLOW_STEPS = 6
private const val ON_STREET = "onStreet"
private const val MORPH_MAX_ZOOM = 12.5
private const val CITY_ZOOM = 10f
private const val FAR_ZOOM = 12f
private const val NEAR_ZOOM = 14f
private const val MORPH_MIN_ZOOM = 8.5
private const val QUICK_MILLIS = 150L
private const val LOADER_LIFT_DP = 600f
private const val REVEAL_MILLIS = 450L
private const val SWAP_MILLIS = 200L
private const val MORPH_QUANTUM = 0.05
private const val SUMMARY_SHIFT = 0.2f
private const val START_ZOOM = 13.2
private const val SUMMARY_ZOOM = 13.6
private const val LANDING_ZOOM_OUT = 1.4
private const val LANDING_MILLIS = 1_100
private const val FOCUS_ZOOM = 14.5
private const val FOCUS_MILLIS = 700
private const val CONTEXT_MAX_METERS = 1_500.0
private const val BUSIEST_AREA_RESOLUTION = 8
private const val MARKER = "marker"
private const val CITIES = "cities"
private const val CITY_LIGHTS_FULL_ZOOM = 8.5f
private const val CITY_LIGHTS_OFF_ZOOM = 10.5f
private const val CITY_METRES = 30_000.0
private const val POSITION = "position"
private const val PLACES = "places"
private const val CHOSEN = "places-chosen"
private const val DOTS_UNTIL_ZOOM = 13.6f
private const val PINS_FROM_ZOOM = 14.2f
private const val FIRST_PIN_ZOOM = DOTS_UNTIL_ZOOM + (PINS_FROM_ZOOM - DOTS_UNTIL_ZOOM) * 0.5f / (PIN_FRAMES - 1)
private const val DOT_SWAP_ZOOM = 0.001f
private const val PLACE_DOT_RADIUS = 3.5f
private const val CHOSEN_DOT_RADIUS = 6f
private const val PLACE_GLOW_OPACITY = 0.35f
private const val CHOSEN_GLOW_OPACITY = 0.45f
private const val GLOW_SCALE = 2.2f
private const val CITY_DOT_ZOOM = 10f
private const val CITY_DOT_SHARE = 0.45f
private const val PLACE_ZOOM = 16.0
private const val PLACE_MILLIS = 600
private const val PLACE_CARD_DP = 96
private const val ATTRIBUTION_MARGIN_DP = 6
private const val VEIL_ALPHA = 0.85f
private const val PLACE_ID = "id"
private const val SELECTED = "selected"
private const val KIND = "kind"
private const val REVEAL_STEP = 6
private const val REVEAL_STEP_MILLIS = 45L
private const val TAP_SLOP = 24f

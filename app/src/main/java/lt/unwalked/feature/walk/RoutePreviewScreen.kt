package lt.unwalked.feature.walk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.WrongLocation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.launch
import lt.unwalked.core.ui.components.FloatingSheet
import lt.unwalked.core.ui.components.MessageState
import lt.unwalked.core.ui.components.PlaceThumbnail
import lt.unwalked.core.ui.components.PrimaryButton
import lt.unwalked.core.ui.components.SecondaryButton
import lt.unwalked.core.ui.components.SheetHandle
import lt.unwalked.core.ui.components.SidePanelWidth
import lt.unwalked.core.ui.components.SkeletonBlock
import lt.unwalked.core.ui.components.StatTile
import lt.unwalked.core.ui.components.isLandscape
import lt.unwalked.core.ui.theme.Palette
import lt.unwalked.core.ui.theme.SoftIcons
import lt.unwalked.core.ui.theme.glass
import lt.unwalked.core.ui.theme.glassBackdrop
import lt.unwalked.domain.recommendation.CategoryGroup
import lt.unwalked.domain.recommendation.CategoryNames
import lt.unwalked.domain.recommendation.PlaceCandidate
import lt.unwalked.domain.route.GoogleMapsLink
import lt.unwalked.domain.route.WalkRoute
import lt.unwalked.domain.stats.StreetLength

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutePreviewScreen(
    state: RouteUiState,
    onBack: () -> Unit,
    onChange: () -> Unit,
    onStart: (WalkRoute) -> Unit,
    onRetry: () -> Unit,
    onAccept: () -> Unit,
    photo: suspend (PlaceCandidate) -> String? = { null },
    map: @Composable (Modifier, WalkRoute?, Long?, (Long?) -> Unit) -> Unit,
) {
    val route = (state as? RouteUiState.Ready)?.route ?: (state as? RouteUiState.Closest)?.route
    var selected by remember(route) { mutableStateOf<Long?>(null) }
    val overlay: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(56.dp).glass(CircleShape), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(SoftIcons.Back, contentDescription = "Back") }
                Text("Your route", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            }
            if (state is RouteUiState.Building || state is RouteUiState.Slow) {
                Row(
                    Modifier.glass(CircleShape).padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Looking for streets you have not walked", style = MaterialTheme.typography.bodyMedium)
                }
            }
            route?.places?.firstOrNull { it.id == selected }?.let { place ->
                SelectedPlace(place, photo, Modifier) { selected = null }
            }
        }
    }
    val mapArea: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.background(Palette.Background).glassBackdrop()) { map(Modifier.fillMaxSize(), route, selected) { selected = it } }
    }
    if (isLandscape()) {
        Row(Modifier.fillMaxSize().background(Palette.Background)) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                mapArea(Modifier.fillMaxSize())
                overlay(Modifier)
            }
            LazyColumn(Modifier.width(SidePanelWidth).fillMaxHeight().statusBarsPadding().testTag("routeSheet")) {
                item {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Summary(state, onChange, onStart, onRetry, onAccept) }
                }
                placeItems(route, selected, photo) { selected = it }
            }
        }
        return
    }
    var peek by remember { mutableStateOf(SHEET_MIN_PEEK) }
    val density = LocalDensity.current
    val scaffold = rememberBottomSheetScaffoldState()
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var topHeight by remember { mutableStateOf(0.dp) }
    Box(Modifier.fillMaxSize()) {
        FloatingSheet(
            scaffold = scaffold,
            peek = peek,
            top = topHeight,
            content = {
                SheetHandle(Modifier.align(Alignment.CenterHorizontally))
                LazyColumn(Modifier.fillMaxSize().testTag("routeSheet"), state = list) {
                    item {
                        Column(
                            Modifier
                                .onSizeChanged { peek = with(density) { it.height.toDp() } + SHEET_HANDLE }
                                .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) { Summary(state, onChange, onStart, onRetry, onAccept) }
                    }
                    placeItems(route, selected, photo) {
                        selected = it
                        scope.launch { scaffold.bottomSheetState.partialExpand() }
                        scope.launch { list.animateScrollToItem(0) }
                    }
                }
            },
        ) { mapArea(Modifier.fillMaxSize()) }
        overlay(Modifier.onSizeChanged { topHeight = with(density) { it.height.toDp() } })
    }
}

private fun LazyListScope.placeItems(route: WalkRoute?, selected: Long?, photo: suspend (PlaceCandidate) -> String?, onSelect: (Long) -> Unit) {
    if (route == null || route.places.isEmpty()) return
    item {
        Text(
            "New places on this route",
            style = MaterialTheme.typography.titleSmall,
            color = Palette.Muted,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
        )
    }
    items(route.places, key = { it.id }) { place ->
        PlaceRow(place, place.id == selected, photo) { onSelect(place.id) }
    }
    item { Box(Modifier.height(24.dp)) }
}

@Composable
private fun Summary(state: RouteUiState, onChange: () -> Unit, onStart: (WalkRoute) -> Unit, onRetry: () -> Unit, onAccept: () -> Unit) {
    when (state) {
        RouteUiState.Building -> {
            SkeletonBlock(Modifier.fillMaxWidth(0.6f).height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { repeat(3) { SkeletonBlock(Modifier.weight(1f).height(64.dp)) } }
            SkeletonBlock(Modifier.fillMaxWidth().height(52.dp))
        }

        RouteUiState.Slow -> MessageState(Icons.Outlined.HourglassEmpty, "This takes longer than usual", "", action = "Try a shorter walk" to onChange)

        is RouteUiState.Failed -> MessageState(Icons.Outlined.WrongLocation, "Could not build a route", state.message, action = "Try again" to onRetry)

        is RouteUiState.Ready -> {
            Text(state.route.title, style = MaterialTheme.typography.titleLarge)
            RouteTiles(state.route)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Change", onChange, Modifier.weight(1f))
                PrimaryButton("Start walk", { onStart(state.route) }, Modifier.weight(1f))
            }
            OpenInGoogleMaps(state.route)
        }

        is RouteUiState.Closest -> {
            val length = kilometres(state.route)
            Text("Closest route is $length", style = MaterialTheme.typography.titleMedium)
            RouteTiles(state.route)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Change", onChange, Modifier.weight(1f))
                PrimaryButton("Use $length", onAccept, Modifier.weight(1f))
            }
            OpenInGoogleMaps(state.route)
        }
    }
}

@Composable
private fun OpenInGoogleMaps(route: WalkRoute) {
    val link = GoogleMapsLink.of(route) ?: return
    val uri = LocalUriHandler.current
    TextButton(onClick = { runCatching { uri.openUri(link) } }, modifier = Modifier.fillMaxWidth().testTag("openInGoogleMaps")) {
        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp), tint = Palette.Accent)
        Text("Open in Google Maps", color = Palette.Accent, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun PlaceRow(place: PlaceCandidate, selected: Boolean, photo: suspend (PlaceCandidate) -> String?, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(if (selected) Palette.Accent.copy(alpha = 0.24f) else Color.Transparent)
            .clickable(onClickLabel = "Show on the map", onClick = onClick)
            .padding(10.dp)
            .testTag("routePlace-${place.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PlaceThumbnail(place.id, CategoryGroup.of(place.category), { photo(place) }, size = 52.dp)
        Column(Modifier.weight(1f)) {
            Text(place.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(CategoryNames.pretty(place.category), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
    }
}

@Composable
private fun SelectedPlace(place: PlaceCandidate, photo: suspend (PlaceCandidate) -> String?, modifier: Modifier, onClose: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .glass(MaterialTheme.shapes.large)
            .padding(start = 10.dp, top = 10.dp, bottom = 10.dp)
            .testTag("selectedPlace"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PlaceThumbnail(place.id, CategoryGroup.of(place.category), { photo(place) }, size = 52.dp)
        Column(Modifier.weight(1f)) {
            Text(place.name, style = MaterialTheme.typography.titleSmall)
            Text(CategoryNames.pretty(place.category), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        IconButton(onClick = onClose) { Icon(SoftIcons.Close, contentDescription = "Close") }
    }
}

@Composable
private fun RouteTiles(route: WalkRoute) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile(StreetLength.text(route.newKilometres), "new streets", Modifier.weight(1.4f), SoftIcons.Streets, iconBeside = true)
        StatTile(route.newPlaces.toString(), if (route.newPlaces == 1) "new place" else "new places", Modifier.weight(1f), SoftIcons.Place, iconBeside = true)
        StatTile("${route.unknownPercent}%", "unwalked", Modifier.weight(1f), SoftIcons.Share, iconBeside = true)
    }
}

private fun kilometres(route: WalkRoute): String = String.format(Locale.US, "%.1f km", route.metres / 1000)

private val SHEET_HANDLE: Dp = 14.dp
private val SHEET_MIN_PEEK: Dp = 240.dp

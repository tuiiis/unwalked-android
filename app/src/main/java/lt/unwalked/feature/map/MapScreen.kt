package lt.unwalked.feature.map

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import lt.unwalked.core.ui.components.FloatingSheet
import lt.unwalked.core.ui.components.LocalBottomBar
import lt.unwalked.core.ui.components.PrimaryButton
import lt.unwalked.core.ui.components.SecondaryButton
import lt.unwalked.core.ui.components.SheetHandle
import lt.unwalked.core.ui.components.SidePanelWidth
import lt.unwalked.core.ui.components.SkeletonBlock
import lt.unwalked.core.ui.components.WarningBanner
import lt.unwalked.core.ui.components.isLandscape
import lt.unwalked.core.ui.motion.Motion
import lt.unwalked.core.ui.theme.Palette
import lt.unwalked.core.ui.theme.SoftIcons
import lt.unwalked.core.ui.theme.glass
import lt.unwalked.core.ui.theme.glassBackdrop
import lt.unwalked.core.ui.theme.softCard
import lt.unwalked.domain.recommendation.CategoryNames
import lt.unwalked.domain.route.RouteShape
import lt.unwalked.domain.route.WalkLeg
import lt.unwalked.domain.route.WalkLegs
import lt.unwalked.domain.stats.Period
import lt.unwalked.domain.validation.WalkLength
import lt.unwalked.feature.discover.DiscoverActions
import lt.unwalked.feature.discover.DiscoverUiState
import lt.unwalked.feature.discover.PlaceFilters
import lt.unwalked.feature.discover.PlaceSearchField
import lt.unwalked.feature.discover.UndoHide
import lt.unwalked.feature.discover.placeItems
import lt.unwalked.feature.discover.title
import lt.unwalked.tracking.RecordingStatus

data class MapActions(
    val onProfile: () -> Unit = {},
    val onPeriod: (Period) -> Unit = {},
    val onFindNew: () -> Unit = {},
    val onStartRecording: () -> Unit = {},
    val onFixRecording: (Boolean) -> Unit = {},
    val onLater: () -> Unit = {},
    val onEndWalk: () -> Unit = {},
    val onSkipStop: () -> Unit = {},
)

fun Period.label(): String = when (this) {
    Period.Month -> "Month"
    Period.Quarter -> "Quarter"
    Period.Year -> "Year"
    Period.AllTime -> "All time"
}

@Composable
fun MapScreen(state: MapUiState, actions: MapActions, places: DiscoverUiState = DiscoverUiState(), placeActions: DiscoverActions = DiscoverActions(), map: @Composable (Modifier) -> Unit) {
    val mapModifier = Modifier.fillMaxSize().semantics { contentDescription = state.summary?.let { "Map of your walks. ${it.headline}. ${it.detail}" } ?: "Map of your walks, empty" }
    Box(Modifier.fillMaxSize().background(Palette.Background)) {
        if (isLandscape()) Landscape(state, actions, places, placeActions) { map(mapModifier) } else Portrait(state, actions, places, placeActions) { map(mapModifier) }
        UndoHide(places, placeActions, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalBottomBar.current))
    }
}

@Composable
private fun Landscape(state: MapUiState, actions: MapActions, places: DiscoverUiState, placeActions: DiscoverActions, map: @Composable () -> Unit) {
    val focus = LocalFocusManager.current
    var searching by rememberSaveable { mutableStateOf(places.query.isNotEmpty()) }
    val closeSearch = searchCloser(focus, placeActions) { searching = false }
    BackHandler(searching, closeSearch)
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(SidePanelWidth).fillMaxHeight().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MapControls(state, actions, periodVisible = true)
            LazyColumn(Modifier.fillMaxSize().imePadding().testTag("results"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { StoppedBanner(state, actions) }
                item { BottomCard(state, actions, Modifier.softCard(MaterialTheme.shapes.large).padding(horizontal = 20.dp)) }
                if (state.walk == null) {
                    item { PlacesHeader(places, placeActions, searching, onOpenSearch = { searching = true }, onCloseSearch = closeSearch) }
                    placeItems(places, placeActions)
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) { map() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Portrait(state: MapUiState, actions: MapActions, places: DiscoverUiState, placeActions: DiscoverActions, map: @Composable () -> Unit) {
    val density = LocalDensity.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val sheet = rememberStandardBottomSheetState(skipHiddenState = true)
    val scaffold = rememberBottomSheetScaffoldState(sheet)
    val list = rememberLazyListState()
    var cardHeight by rememberSaveable { mutableIntStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(places.query.isNotEmpty()) }
    val walking = state.walk != null
    val expanded = sheet.targetValue == SheetValue.Expanded
    val collapse: () -> Unit = {
        focus.clearFocus()
        scope.launch { sheet.partialExpand() }
    }
    val expand: () -> Unit = { if (!walking) scope.launch { sheet.expand() } }
    val closeSearch = searchCloser(focus, placeActions) { searching = false }
    LaunchedEffect(walking) { if (walking) collapse() }
    LaunchedEffect(places.query) { list.scrollToItem(0) }
    LaunchedEffect(expanded) {
        if (!expanded) {
            focus.clearFocus()
            list.scrollToItem(0)
            if (places.query.isEmpty()) searching = false
        }
    }
    BackHandler(expanded, collapse)
    BackHandler(searching, closeSearch)
    var topHeight by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        FloatingSheet(
            scaffold = scaffold,
            peek = with(density) { cardHeight.toDp() } + if (walking) 0.dp else HANDLE_HEIGHT + HEADER_HEIGHT,
            top = with(density) { topHeight.toDp() },
            swipeEnabled = !walking,
            content = {
                if (!walking) {
                    Box(Modifier.fillMaxWidth().height(HANDLE_HEIGHT), contentAlignment = Alignment.Center) { SheetHandle() }
                }
                AnimatedVisibility(!expanded || walking, enter = Motion.appear, exit = Motion.disappear) {
                    Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).onSizeChanged { cardHeight = it.height }.padding(horizontal = 24.dp)) {
                        BottomCard(
                            state,
                            actions.copy(onFindNew = {
                                actions.onFindNew()
                                expand()
                            }),
                            Modifier,
                        )
                        if (!walking) HorizontalDivider(color = Palette.Outline.copy(alpha = 0.3f))
                    }
                }
                if (!walking) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button, onClickLabel = if (expanded) "Show the map" else "Show the list", onClick = if (expanded) collapse else expand)
                            .testTag("placesHeader")
                            .padding(start = 24.dp, end = 12.dp),
                    ) {
                        if (expanded) {
                            PlacesHeader(places, placeActions, searching, onOpenSearch = { searching = true }, onCloseSearch = closeSearch)
                        } else {
                            Row(Modifier.fillMaxWidth().height(HEADER_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                                PlacesTitle(places, Modifier.weight(1f))
                                if (places.query.isNotEmpty()) {
                                    IconButton(onClick = closeSearch) { Icon(SoftIcons.Close, contentDescription = "Close search", tint = Palette.Muted) }
                                }
                                Icon(SoftIcons.Up, contentDescription = null, tint = Palette.Muted, modifier = Modifier.padding(end = 12.dp))
                            }
                        }
                    }
                    LazyColumn(
                        Modifier.fillMaxSize().imePadding().testTag("results"),
                        state = list,
                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) { placeItems(places, placeActions) }
                }
            },
        ) { Box(Modifier.glassBackdrop()) { map() } }
        Column(
            Modifier.fillMaxWidth().onSizeChanged { topHeight = it.height }.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MapControls(state, actions, periodVisible = !expanded)
            StoppedBanner(state, actions)
        }
    }
}

@Composable
private fun PlacesHeader(places: DiscoverUiState, actions: DiscoverActions, searching: Boolean, onOpenSearch: () -> Unit, onCloseSearch: () -> Unit) {
    val focus = LocalFocusManager.current
    if (searching) {
        val requester = remember { FocusRequester() }
        LaunchedEffect(Unit) { if (places.query.isEmpty()) requester.requestFocus() }
        Column(Modifier.fillMaxWidth().padding(end = 12.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PlaceSearchField(
                places.query,
                actions.onQuery,
                onSearch = { focus.clearFocus() },
                onClose = onCloseSearch,
                Modifier.fillMaxWidth().background(Palette.Outline.copy(alpha = 0.16f), CircleShape).focusRequester(requester).testTag("query"),
            )
            PlacesTitle(places, Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxWidth().height(HEADER_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
            PlacesTitle(places, Modifier.weight(1f))
            IconButton(onClick = onOpenSearch, modifier = Modifier.testTag("openSearch")) {
                Icon(SoftIcons.Search, contentDescription = "Search places", tint = Palette.Foreground)
            }
            PlaceFilters(places, actions.onGroup, actions.onOrder, actions.onTab)
        }
    }
}

@Composable
private fun PlacesTitle(places: DiscoverUiState, modifier: Modifier) {
    Text(
        places.title(),
        style = MaterialTheme.typography.titleSmall,
        color = Palette.Muted,
        modifier = modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
    )
}

@Composable
private fun MapControls(state: MapUiState, actions: MapActions, periodVisible: Boolean) {
    Row(Modifier.fillMaxWidth().height(CONTROL_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(periodVisible, enter = fadeIn(), exit = fadeOut()) { PeriodMenu(state.period, actions.onPeriod) }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = actions.onProfile, modifier = Modifier.size(CONTROL_HEIGHT).glass(CircleShape)) {
            Icon(SoftIcons.Profile, contentDescription = "Data and privacy", tint = Palette.Foreground)
        }
    }
}

@Composable
private fun PeriodMenu(current: Period, onPeriod: (Period) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .height(CONTROL_HEIGHT)
                .glass(CircleShape)
                .clip(CircleShape)
                .clickable(role = Role.DropdownList, onClickLabel = "Change the period") { open = true }
                .padding(horizontal = 18.dp)
                .testTag("period"),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(SoftIcons.Calendar, contentDescription = null, tint = Palette.Foreground)
            Text(current.label(), style = MaterialTheme.typography.labelLarge, color = Palette.Foreground)
            Icon(SoftIcons.Down, contentDescription = null, tint = Palette.Muted, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Palette.Panel, shape = MaterialTheme.shapes.large) {
            Period.entries.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.label(), color = if (choice == current) Palette.Accent else Palette.Foreground) },
                    onClick = {
                        onPeriod(choice)
                        open = false
                    },
                    modifier = Modifier.semantics {
                        role = Role.RadioButton
                        this.selected = choice == current
                    },
                )
            }
        }
    }
}

@Composable
private fun StoppedBanner(state: MapUiState, actions: MapActions) {
    val stopped = state.recording as? RecordingStatus.Stopped
    var lastStopped by remember { mutableStateOf<RecordingStatus.Stopped?>(null) }
    stopped?.let { lastStopped = it }
    AnimatedVisibility(stopped != null, enter = Motion.appear, exit = Motion.disappear) {
        val shown = lastStopped ?: return@AnimatedVisibility
        WarningBanner(
            title = "Recording stopped ${ago(shown.minutesWithoutFix)}",
            body = if (shown.batterySaver) {
                "Battery saver is on, so the phone paused location. Your map has a gap for this time."
            } else {
                "The phone has not sent a location for a while. Your map has a gap for this time."
            },
            primaryAction = (if (shown.batterySaver) "Turn off battery saver" else "Check location settings") to { actions.onFixRecording(shown.batterySaver) },
            secondaryAction = "Later" to actions.onLater,
        )
    }
}

@Composable
private fun BottomCard(state: MapUiState, actions: MapActions, modifier: Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .animateContentSize(tween(Motion.MEDIUM))
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val walk = state.walk
        val summary = state.summary
        when {
            state.loading -> {
                SkeletonBlock(Modifier.fillMaxWidth(0.8f).height(22.dp))
                SkeletonBlock(Modifier.fillMaxWidth(0.55f).height(14.dp))
                Spacer(Modifier.height(6.dp))
                SkeletonBlock(Modifier.fillMaxWidth().height(52.dp))
            }

            walk != null -> {
                val leg = state.leg
                if (leg == null) Text("Walking", style = MaterialTheme.typography.labelMedium, color = Palette.Warning) else LegSummary(leg, walk.shape)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (leg?.place != null) SecondaryButton("Skip stop", actions.onSkipStop, Modifier.weight(1f).testTag("skipStop"))
                    SecondaryButton("End walk", actions.onEndWalk, Modifier.weight(1f))
                }
            }

            summary == null -> {
                Text("Your map is empty", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (state.recording == RecordingStatus.Off) {
                        "Turn on recording and go for a walk. The map fills in as you move."
                    } else {
                        "Recording is on. Go for a walk and the map fills in as you move."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.Muted,
                )
                Spacer(Modifier.height(6.dp))
                if (state.recording == RecordingStatus.Off) {
                    PrimaryButton("Start recording", actions.onStartRecording, Modifier.testTag("startRecording"))
                }
            }

            else -> {
                AnimatedContent(summary, transitionSpec = { Motion.crossfade() }, label = "summary") { shown ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        ExploredRing(shown.explored)
                        Text(shown.headline, style = MaterialTheme.typography.titleMedium)
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (state.recording == RecordingStatus.Off) {
                    PrimaryButton("Start recording", actions.onStartRecording, Modifier.testTag("startRecording"))
                }
                if (state.showFindNew) {
                    SecondaryButton("Find something new", actions.onFindNew, Modifier.fillMaxWidth().testTag("findNew"))
                }
            }
        }
    }
}

@Composable
private fun LegSummary(leg: WalkLeg, shape: RouteShape) {
    val place = leg.place
    val label = when {
        place != null -> "Stop ${leg.number} of ${leg.total}"
        leg.metres < WalkLegs.ARRIVED_METRES -> "Walk finished"
        leg.total > 0 -> "Last stretch"
        else -> "Walking"
    }
    val title = when {
        place != null -> place.name
        leg.metres < WalkLegs.ARRIVED_METRES -> if (shape == RouteShape.Loop) "You are back at the start" else "You reached the end"
        shape == RouteShape.Loop -> "Back to the start"
        else -> "To the end of the walk"
    }
    val distance = if (leg.metres < 1000) "${(leg.metres / 10).roundToInt() * 10} m" else "%.1f km".format(java.util.Locale.US, leg.metres / 1000)
    val time = "about ${maxOf(1, WalkLength.minutesForMetres(leg.metres))} min"
    Text(label, style = MaterialTheme.typography.labelMedium, color = Palette.Warning)
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("legTitle").semantics { liveRegion = LiveRegionMode.Polite })
    if (place == null && leg.metres < WalkLegs.ARRIVED_METRES) return
    Text(listOfNotNull(place?.let { CategoryNames.pretty(it.category) }, distance, time).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
}

@Composable
private fun ExploredRing(percent: Int) {
    val track = Palette.Outline.copy(alpha = 0.3f)
    val fill = Brush.linearGradient(Palette.Heat)
    Box(Modifier.size(48.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
            val inset = stroke.width / 2
            val box = Size(size.width - stroke.width, size.height - stroke.width)
            drawCircle(track, box.width / 2, style = stroke)
            drawArc(fill, -90f, 360f * percent.coerceIn(0, 100) / 100, false, Offset(inset, inset), box, style = stroke)
        }
        Text("$percent%", style = MaterialTheme.typography.labelMedium)
    }
}

private val CONTROL_HEIGHT = 52.dp
private val HANDLE_HEIGHT = 22.dp
private val HEADER_HEIGHT = 56.dp

private fun ago(minutes: Long): String = when {
    minutes < 60 -> "$minutes min ago"
    minutes < 24 * 60 -> "${minutes / 60} h ago"
    else -> "${minutes / (24 * 60)} days ago"
}

private fun searchCloser(focus: FocusManager, placeActions: DiscoverActions, hide: () -> Unit): () -> Unit = {
    focus.clearFocus()
    hide()
    placeActions.onQuery("")
}

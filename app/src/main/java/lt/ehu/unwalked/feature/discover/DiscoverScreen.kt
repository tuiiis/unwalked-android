package lt.ehu.unwalked.feature.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Museum
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.delay
import lt.ehu.unwalked.core.ui.components.MessageState
import lt.ehu.unwalked.core.ui.components.PlaceThumbnail
import lt.ehu.unwalked.core.ui.components.SkeletonBlock
import lt.ehu.unwalked.core.ui.components.readableWidth
import lt.ehu.unwalked.core.ui.theme.Palette
import lt.ehu.unwalked.domain.recommendation.CategoryGroup
import lt.ehu.unwalked.domain.recommendation.CategoryNames
import lt.ehu.unwalked.domain.recommendation.Popularity
import lt.ehu.unwalked.domain.recommendation.Recommendation
import lt.ehu.unwalked.domain.recommendation.RecommendationEngine
import lt.ehu.unwalked.domain.recommendation.SortOrder

data class DiscoverActions(
    val onBack: () -> Unit = {},
    val onQuery: (String) -> Unit = {},
    val onTab: (DiscoverTab) -> Unit = {},
    val onGroup: (CategoryGroup) -> Unit = {},
    val onOrder: (SortOrder) -> Unit = {},
    val onNotNow: (Recommendation) -> Unit = {},
    val onOpen: (Recommendation) -> Unit = {},
    val onUndo: () -> Unit = {},
    val onUndoTimeout: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onWiden: () -> Unit = {},
    val onOpenMap: () -> Unit = {},
    val photo: suspend (Recommendation) -> String? = { null },
    val photoCredit: Boolean = false,
    val map: @Composable (Modifier, List<Recommendation>, (Long?) -> Unit) -> Unit = { _, _, _ -> },
)

@Composable
fun DiscoverScreen(state: DiscoverUiState, actions: DiscoverActions, focusSearch: Boolean = false) {
    val focus = remember { FocusRequester() }
    var showMap by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(focusSearch) { if (focusSearch) runCatching { focus.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Palette.Background)) {
        Column(Modifier.fillMaxSize().then(if (showMap) Modifier else Modifier.readableWidth()).statusBarsPadding()) {
            Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
                SearchField(state.query, actions.onQuery, Modifier.weight(1f).focusRequester(focus).testTag("query"))
                PlaceFilters(state.group, state.order, actions.onGroup, actions.onOrder)
                IconButton(onClick = { showMap = !showMap }, modifier = Modifier.testTag("toggleMap")) {
                    Icon(
                        if (showMap) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.Map,
                        contentDescription = if (showMap) "Show list" else "Show on map",
                        tint = if (showMap) Palette.Accent else Palette.Foreground,
                    )
                }
            }
            DiscoverTabs(state, actions.onTab)
            val ready = state.content as? DiscoverContent.Ready
            val waiting = state.content == DiscoverContent.Loading || state.content == DiscoverContent.LoadingArea
            if (showMap && (ready != null || waiting)) {
                val items = ready?.items.orEmpty()
                Box(Modifier.weight(1f).padding(top = 8.dp)) {
                    actions.map(Modifier.fillMaxSize(), items) { id ->
                        items.firstOrNull { it.place.id == id }?.let(actions.onOpen)
                    }
                    loadingText(state)?.let { text -> LoadingPill(text, Modifier.align(Alignment.TopCenter).padding(12.dp)) }
                }
            } else {
                Content(state, actions, Modifier.weight(1f).padding(top = 8.dp))
            }
        }
        state.justHidden?.let { hidden ->
            LaunchedEffect(hidden) {
                delay(4_000)
                actions.onUndoTimeout()
            }
            Snackbar(
                action = { TextButton(onClick = actions.onUndo) { Text("Undo", color = Palette.Accent) } },
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
            ) { Text("${hidden.place.name} hidden for 90 days") }
        }
    }
}

@Composable
private fun Content(state: DiscoverUiState, actions: DiscoverActions, modifier: Modifier) {
    when (val content = state.content) {
        DiscoverContent.Loading -> LoadingList(modifier)

        DiscoverContent.LoadingArea -> MessageState(
            Icons.Outlined.TravelExplore,
            "Loading places for your area",
            "This happens once for a new area and takes up to two minutes.",
            modifier,
        )

        DiscoverContent.NoHistory -> MessageState(
            Icons.Outlined.Explore,
            "Nothing to compare with yet",
            "Recommendations need a few walks. Record a walk and come back.",
            modifier,
            "Open the map" to actions.onOpenMap,
        )

        is DiscoverContent.Failed -> MessageState(Icons.Outlined.CloudOff, "Could not load places", content.message, modifier, "Try again" to actions.onRetry)

        is DiscoverContent.Ready -> LazyColumn(
            modifier.testTag("results"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.loadingMore) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("loadingMore"), color = Palette.Accent, trackColor = Palette.PanelHigh)
                    Text(
                        when {
                            content.items.isEmpty() -> "No matches"
                            state.tab == DiscoverTab.Popular -> "Most reviewed on Tripadvisor"
                            state.tab == DiscoverTab.Closest -> if (content.items.size == 1) "1 place within 1.5 km" else "${content.items.size} places within 1.5 km"
                            content.items.size == 1 -> "1 new place near where you walk"
                            else -> "${content.items.size} new places near where you walk"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = Palette.Muted,
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }
            if (content.items.isEmpty()) {
                item {
                    when {
                        content.total > 0 -> MessageState(Icons.Outlined.SearchOff, "Nothing matches", "Try another word or category.")

                        state.tab == DiscoverTab.Closest -> MessageState(Icons.Outlined.SearchOff, "Nothing new within 1.5 km", "You have been to every place we know around you.")

                        state.tab == DiscoverTab.Popular -> MessageState(Icons.Outlined.SearchOff, "No popular places here", "Tripadvisor has no reviewed attractions near you.")

                        content.radiusMetres < RecommendationEngine.WIDER_METRES -> MessageState(
                            Icons.Outlined.SearchOff,
                            "Nothing new within ${content.radiusMetres.toInt()} m",
                            "You have been to every place we know near your usual routes.",
                            action = "Look within 1 km" to actions.onWiden,
                        )

                        else -> MessageState(Icons.Outlined.SearchOff, "Nothing new within 1 km", "You have been to every place we know near your usual routes.")
                    }
                }
            }
            items(content.items, key = { it.place.id }) { item -> PlaceCard(item, actions, Modifier.animateItem()) }
            item {
                Text(
                    (if (state.tab == DiscoverTab.Popular) "Places and ratings: Tripadvisor\n" else "Places: Overture Maps Foundation, CDLA Permissive 2.0\n").trimEnd() + if (actions.photoCredit) "\nPhotos: Wikimedia Commons and Mapillary contributors, CC BY-SA" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.Muted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun PlaceCard(item: Recommendation, actions: DiscoverActions, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(Palette.Panel)
            .clickable(onClickLabel = "Show on map") { actions.onOpen(item) }
            .padding(14.dp)
            .testTag("place-${item.place.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PlaceThumbnail(item.place.id, item.categoryGroup, { actions.photo(item) })
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(item.place.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${CategoryNames.pretty(item.place.category)} · ${item.detour}",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            item.popularity?.let { Rating(it) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (item.popularity == null) {
                        Text(
                            item.badge,
                            style = MaterialTheme.typography.labelMedium,
                            color = Palette.Warning,
                            modifier = Modifier.background(Palette.WarningBackground, CircleShape).padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
                TextButton(onClick = { actions.onNotNow(item) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Not now", color = Palette.Muted) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscoverTabs(state: DiscoverUiState, onTab: (DiscoverTab) -> Unit) {
    SecondaryScrollableTabRow(
        selectedTabIndex = state.tabs.indexOf(state.tab).coerceAtLeast(0),
        edgePadding = 16.dp,
        containerColor = Palette.Background,
        contentColor = Palette.Accent,
        divider = { HorizontalDivider(color = Palette.Line) },
        modifier = Modifier.padding(top = 4.dp).testTag("tabs"),
    ) {
        state.tabs.forEach { tab ->
            Tab(
                selected = tab == state.tab,
                onClick = { onTab(tab) },
                selectedContentColor = Palette.Accent,
                unselectedContentColor = Palette.Muted,
                text = {
                    Text(
                        when (tab) {
                            DiscoverTab.Closest -> "Closest"
                            DiscoverTab.Popular -> state.city?.let { "Popular in $it" } ?: "Popular"
                            DiscoverTab.NewForYou -> "New for you"
                        },
                        style = MaterialTheme.typography.titleSmall,
                    )
                },
                modifier = Modifier.testTag("tab-${tab.name}"),
            )
        }
    }
}

@Composable
private fun Rating(popularity: Popularity) {
    val uri = LocalUriHandler.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        popularity.ratingImageUrl?.let { AsyncImage(it, contentDescription = "Rated ${popularity.rating} of 5", modifier = Modifier.height(16.dp).width(84.dp)) }
        Text("${"%,d".format(java.util.Locale.US, popularity.reviews)} reviews", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        popularity.webUrl?.let { link ->
            Text(
                "Tripadvisor",
                style = MaterialTheme.typography.labelMedium,
                color = Palette.Accent,
                modifier = Modifier.clickable(onClickLabel = "Open on Tripadvisor") { runCatching { uri.openUri(link) } }.padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun LoadingList(modifier: Modifier) {
    Column(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SkeletonBlock(Modifier.fillMaxWidth(0.6f).height(18.dp))
        repeat(4) {
            Row(
                Modifier.fillMaxWidth().background(Palette.Panel, MaterialTheme.shapes.medium).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SkeletonBlock(Modifier.size(64.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(16.dp))
                    SkeletonBlock(Modifier.fillMaxWidth(0.9f).height(12.dp))
                    SkeletonBlock(Modifier.fillMaxWidth(0.5f).height(10.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun PlaceFilters(group: CategoryGroup, order: SortOrder, onGroup: (CategoryGroup) -> Unit, onOrder: (SortOrder) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val filtered = group != CategoryGroup.All || order != SortOrder.BestMatch
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("filters")) {
            BadgedBox(badge = { if (filtered) Badge(containerColor = Palette.Accent) }) {
                Icon(Icons.Outlined.Tune, contentDescription = "Filters", tint = if (filtered) Palette.Accent else Palette.Foreground)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Palette.Panel) {
            MenuSection("Show")
            (CategoryGroup.entries - CategoryGroup.Other).forEach { choice ->
                MenuChoice(choice.label, choice == group) {
                    onGroup(choice)
                    open = false
                }
            }
            HorizontalDivider(color = Palette.Line)
            MenuSection("Sort by")
            SortOrder.entries.forEach { choice ->
                MenuChoice(choice.label, choice == order) {
                    onOrder(choice)
                    open = false
                }
            }
        }
    }
}

@Composable
private fun MenuSection(title: String) {
    Text(title, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
}

@Composable
private fun MenuChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, color = if (selected) Palette.Accent else Palette.Foreground) },
        onClick = onClick,
        trailingIcon = { if (selected) Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = Palette.Accent) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val colors = OutlinedTextFieldDefaults.colors(
        unfocusedContainerColor = Palette.PanelHigh,
        focusedContainerColor = Palette.PanelHigh,
        unfocusedBorderColor = Color.Transparent,
        focusedBorderColor = Palette.Outline,
    )
    val shape = MaterialTheme.shapes.extraLarge
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Palette.Foreground),
        cursorBrush = SolidColor(Palette.Accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        interactionSource = interaction,
        modifier = modifier.height(SEARCH_HEIGHT),
    ) { field ->
        OutlinedTextFieldDefaults.DecorationBox(
            value = query,
            innerTextField = field,
            enabled = true,
            singleLine = true,
            visualTransformation = VisualTransformation.None,
            interactionSource = interaction,
            placeholder = { Text("Search", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) { Icon(Icons.Outlined.Close, contentDescription = "Clear search") }
                }
            },
            colors = colors,
            contentPadding = OutlinedTextFieldDefaults.contentPadding(top = 0.dp, bottom = 0.dp),
            container = {
                OutlinedTextFieldDefaults.Container(
                    enabled = true,
                    isError = false,
                    interactionSource = interaction,
                    colors = colors,
                    shape = shape,
                    focusedBorderThickness = 1.dp,
                    unfocusedBorderThickness = 1.dp,
                )
            },
        )
    }
}

private fun loadingText(state: DiscoverUiState): String? = when {
    state.content == DiscoverContent.Loading -> "Finding places"
    state.content == DiscoverContent.LoadingArea -> "Loading places for your area"
    state.loadingMore -> "More places are on the way"
    else -> null
}

@Composable
private fun LoadingPill(text: String, modifier: Modifier) {
    Row(
        modifier
            .shadow(6.dp, MaterialTheme.shapes.extraLarge)
            .background(Palette.Panel, MaterialTheme.shapes.extraLarge)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("mapLoading"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Palette.Accent)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

private val SEARCH_HEIGHT = 52.dp

package lt.unwalked.feature.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import lt.unwalked.core.ui.components.MessageState
import lt.unwalked.core.ui.components.PlaceThumbnail
import lt.unwalked.core.ui.components.SkeletonBlock
import lt.unwalked.core.ui.components.SoftChoice
import lt.unwalked.core.ui.components.colorOf
import lt.unwalked.core.ui.components.icon
import lt.unwalked.core.ui.theme.LocalPalette
import lt.unwalked.core.ui.theme.Palette
import lt.unwalked.core.ui.theme.SoftIcons
import lt.unwalked.domain.recommendation.CategoryGroup
import lt.unwalked.domain.recommendation.CategoryNames
import lt.unwalked.domain.recommendation.Popularity
import lt.unwalked.domain.recommendation.Recommendation
import lt.unwalked.domain.recommendation.RecommendationEngine
import lt.unwalked.domain.recommendation.SortOrder

data class DiscoverActions(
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
    val photo: suspend (Recommendation) -> String? = { null },
    val photoCredit: Boolean = false,
)

fun DiscoverUiState.title(): String = when (content) {
    DiscoverContent.Loading -> "Finding places"
    DiscoverContent.LoadingArea -> if (tab == DiscoverTab.Popular) "Finding well known sights" else "Loading places for your area"
    DiscoverContent.NoHistory -> "Nothing to compare with yet"
    is DiscoverContent.Failed -> "Could not load places"
    is DiscoverContent.Ready -> readyTitle(content.items.size)
}

private fun DiscoverUiState.readyTitle(count: Int): String {
    val places = if (count == 1) "1 place" else "$count places"
    return when {
        count == 0 -> "No matches"
        tab == DiscoverTab.Popular -> "Best known sights within 2 km"
        tab == DiscoverTab.ForYou -> "$places for you"
        count == 1 -> "1 new place near where you walk"
        else -> "$count new places near where you walk"
    }
}

fun LazyListScope.placeItems(state: DiscoverUiState, actions: DiscoverActions) {
    if (state.loadingMore) item { LinearProgressIndicator(Modifier.fillMaxWidth().testTag("loadingMore"), color = Palette.Accent, trackColor = Palette.PanelHigh) }
    when (val content = state.content) {
        DiscoverContent.Loading -> item { LoadingList(Modifier) }

        DiscoverContent.LoadingArea -> item {
            if (state.tab == DiscoverTab.Popular) {
                MessageState(Icons.Outlined.TravelExplore, "Finding well known sights", "The first search in a new area takes up to a minute.")
            } else {
                MessageState(Icons.Outlined.TravelExplore, "Loading places for your area", "This happens once for a new area and takes up to two minutes.")
            }
        }

        DiscoverContent.NoHistory -> item { MessageState(Icons.Outlined.Explore, "Nothing to compare with yet", "Recommendations need a few walks. Record a walk and come back.") }

        is DiscoverContent.Failed -> item { MessageState(Icons.Outlined.CloudOff, "Could not load places", content.message, action = "Try again" to actions.onRetry) }

        is DiscoverContent.Ready -> {
            if (content.items.isEmpty()) item { Empty(state, content, actions) }
            items(content.items, key = { it.place.id }) { item -> PlaceCard(item, actions, Modifier.animateItem()) }
            item {
                Text(
                    credit(state.tab) + if (actions.photoCredit) "\nPhotos: Wikimedia Commons and Mapillary contributors, CC BY-SA" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.Muted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

private fun credit(tab: DiscoverTab): String {
    val overture = "Places: Overture Maps Foundation, CDLA Permissive 2.0"
    val wikidata = "Wikidata, CC0, and OpenStreetMap contributors, ODbL"
    return when (tab) {
        DiscoverTab.Popular -> "Places: $wikidata"
        DiscoverTab.ForYou -> "$overture, $wikidata"
        else -> overture
    }
}

@Composable
private fun Empty(state: DiscoverUiState, content: DiscoverContent.Ready, actions: DiscoverActions) = when {
    content.total > 0 -> MessageState(Icons.Outlined.SearchOff, "Nothing matches", "Try another word or category.")

    state.tab == DiscoverTab.ForYou -> MessageState(Icons.Outlined.SearchOff, "Nothing new within 1.5 km", "You have been to every place we know around you.")

    state.tab == DiscoverTab.Popular -> MessageState(Icons.Outlined.SearchOff, "No well known sights here", "Wikidata has no museums, monuments or parks within 2 km.")

    content.radiusMetres < RecommendationEngine.WIDER_METRES -> MessageState(
        Icons.Outlined.SearchOff,
        "Nothing new within ${content.radiusMetres.toInt()} m",
        "You have been to every place we know near your usual routes.",
        action = "Look within 1 km" to actions.onWiden,
    )

    else -> MessageState(Icons.Outlined.SearchOff, "Nothing new within 1 km", "You have been to every place we know near your usual routes.")
}

@Composable
fun UndoHide(state: DiscoverUiState, actions: DiscoverActions, modifier: Modifier) {
    state.justHidden?.let { hidden ->
        LaunchedEffect(hidden) {
            delay(4_000)
            actions.onUndoTimeout()
        }
        Snackbar(
            action = { TextButton(onClick = actions.onUndo) { Text("Undo", color = Palette.Accent) } },
            modifier = modifier.padding(12.dp),
        ) { Text("${hidden.place.name} hidden for 90 days") }
    }
}

@Composable
private fun PlaceCard(item: Recommendation, actions: DiscoverActions, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = "Show on map") { actions.onOpen(item) }
            .padding(vertical = 8.dp)
            .testTag("place-${item.place.id}"),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaceThumbnail(item.place.id, item.categoryGroup, { actions.photo(item) }, size = 56.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.place.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${CategoryNames.pretty(item.place.category)} · ${item.detour}",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            item.popularity?.let { ReadMore(it) }
        }
        IconButton(onClick = { actions.onNotNow(item) }) { Icon(SoftIcons.Close, contentDescription = "Not now", tint = Palette.Muted, modifier = Modifier.size(20.dp)) }
    }
}

private fun DiscoverTab.label(city: String?): String = when (this) {
    DiscoverTab.ForYou -> "For you"
    DiscoverTab.Popular -> city?.let { "Popular in $it" } ?: "Popular"
    DiscoverTab.NewForYou -> "Near your usual routes"
}

@Composable
private fun ReadMore(popularity: Popularity) {
    val uri = LocalUriHandler.current
    val link = popularity.wikipediaUrl ?: popularity.osmUrl
    Text(
        if (popularity.wikipediaUrl != null) "Read more" else "OpenStreetMap",
        style = MaterialTheme.typography.labelMedium,
        color = Palette.Accent,
        modifier = Modifier.clickable(onClickLabel = "Open in the browser") { runCatching { uri.openUri(link) } }.padding(vertical = 4.dp),
    )
}

@Composable
private fun LoadingList(modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SkeletonBlock(Modifier.fillMaxWidth(0.6f).height(18.dp))
        repeat(4) {
            Row(
                Modifier.fillMaxWidth().background(Palette.PanelHigh, MaterialTheme.shapes.medium).padding(12.dp),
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
fun PlaceFilters(state: DiscoverUiState, onGroup: (CategoryGroup) -> Unit, onOrder: (SortOrder) -> Unit, onTab: (DiscoverTab) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val groups = state.groups
    val order = state.order
    val filtered = groups.isNotEmpty() || order != SortOrder.BestMatch || state.tab != DiscoverTab.ForYou
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("filters")) {
            BadgedBox(badge = { if (filtered) Badge(containerColor = Palette.Accent) }) {
                Icon(SoftIcons.Filter, contentDescription = "Filters", tint = if (filtered) Palette.Accent else Palette.Foreground)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Palette.Panel, shape = MaterialTheme.shapes.large) {
            MenuSection("What to show")
            state.tabs.forEach { choice ->
                MenuChoice(choice.label(state.city), choice == state.tab, Role.RadioButton) {
                    onTab(choice)
                    open = false
                }
            }
            MenuSection("Only these types")
            (CategoryGroup.entries - setOf(CategoryGroup.All, CategoryGroup.Other)).chunked(2).forEach { pair ->
                Row(Modifier.width(MENU_WIDTH).height(IntrinsicSize.Min).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { choice -> SoftChoice(choice.label, choice in groups, Role.Checkbox, choice.icon(), Modifier.weight(1f).fillMaxHeight(), LocalPalette.current.colorOf(choice), Alignment.Start) { onGroup(choice) } }
                }
            }
            Spacer(Modifier.height(8.dp))
            MenuChoice("Closest first", order == SortOrder.Closest, Role.Checkbox) {
                onOrder(if (order == SortOrder.Closest) SortOrder.BestMatch else SortOrder.Closest)
            }
        }
    }
}

@Composable
private fun MenuSection(title: String) {
    Text(title, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
}

@Composable
private fun MenuChoice(label: String, chosen: Boolean, role: Role, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        leadingIcon = { if (role == Role.RadioButton) RadioButton(chosen, onClick = null) else Checkbox(chosen, onCheckedChange = null) },
        modifier = Modifier.semantics {
            this.role = role
            selected = chosen
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceSearchField(query: String, onQuery: (String) -> Unit, onSearch: () -> Unit, onClose: () -> Unit, modifier: Modifier) {
    var text by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) { if (query.isEmpty()) text = "" }
    val change: (String) -> Unit = {
        text = it
        onQuery(it)
    }
    val interaction = remember { MutableInteractionSource() }
    val colors = OutlinedTextFieldDefaults.colors(
        unfocusedContainerColor = Color.Transparent,
        focusedContainerColor = Color.Transparent,
        unfocusedBorderColor = Color.Transparent,
        focusedBorderColor = Color.Transparent,
    )
    val shape = MaterialTheme.shapes.extraLarge
    BasicTextField(
        value = text,
        onValueChange = change,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Palette.Foreground),
        cursorBrush = SolidColor(Palette.Accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        interactionSource = interaction,
        modifier = modifier.height(SEARCH_HEIGHT),
    ) { field ->
        OutlinedTextFieldDefaults.DecorationBox(
            value = text,
            innerTextField = field,
            enabled = true,
            singleLine = true,
            visualTransformation = VisualTransformation.None,
            interactionSource = interaction,
            placeholder = { Text("Search places", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(SoftIcons.Search, contentDescription = null) },
            trailingIcon = {
                IconButton(onClick = onClose) { Icon(SoftIcons.Close, contentDescription = "Close search") }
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

private val SEARCH_HEIGHT = 56.dp
private val MENU_WIDTH = 332.dp

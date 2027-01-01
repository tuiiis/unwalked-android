package lt.unwalked.feature.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import lt.unwalked.core.ui.components.FloatingSheet
import lt.unwalked.core.ui.components.LocalBottomBar
import lt.unwalked.core.ui.components.SHEET_GAP
import lt.unwalked.core.ui.components.SecondaryButton
import lt.unwalked.core.ui.components.SheetHandle
import lt.unwalked.core.ui.components.SidePanelWidth
import lt.unwalked.core.ui.components.SkeletonBlock
import lt.unwalked.core.ui.components.isLandscape
import lt.unwalked.core.ui.theme.Palette
import lt.unwalked.core.ui.theme.SoftIcons
import lt.unwalked.core.ui.theme.glass
import lt.unwalked.core.ui.theme.glassBackdrop
import lt.unwalked.domain.stats.Walk

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalksScreen(
    title: String,
    period: String,
    state: WalksUiState,
    onBack: () -> Unit,
    onChoose: (Walk?) -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
    map: @Composable (Modifier, Float) -> Unit,
) {
    val header: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).height(56.dp).glass(CircleShape), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(SoftIcons.Back, contentDescription = "Back to stats") }
            Text("Stats", style = MaterialTheme.typography.titleSmall)
        }
    }
    val mapArea: @Composable (Float) -> Unit = { covered -> Box(Modifier.fillMaxSize().background(Palette.Background).glassBackdrop()) { map(Modifier.fillMaxSize(), covered) } }
    if (isLandscape()) {
        Row(Modifier.fillMaxSize().background(Palette.Background)) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                mapArea(0f)
                header(Modifier)
            }
            LazyColumn(Modifier.width(SidePanelWidth).fillMaxHeight().statusBarsPadding().testTag("walks")) {
                item { Summary(title, period, state, zone, { onChoose(null) }, Modifier.padding(16.dp)) }
                walkItems(state, zone, onChoose)
            }
        }
        return
    }
    val density = LocalDensity.current
    val scaffold = rememberBottomSheetScaffoldState()
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var summary by remember { mutableStateOf(MIN_SUMMARY) }
    var top by remember { mutableStateOf(0.dp) }
    val peek = summary + SHEET_HANDLE + if (state.walks.size > 1) LISTED_PEEK else 0.dp
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val covered = (peek + LocalBottomBar.current + SHEET_GAP) / maxHeight
        FloatingSheet(
            scaffold = scaffold,
            peek = peek,
            top = top,
            swipeEnabled = state.walks.size > 1,
            content = {
                SheetHandle(Modifier.align(Alignment.CenterHorizontally))
                LazyColumn(Modifier.fillMaxSize().testTag("walks"), state = list) {
                    item {
                        Summary(
                            title,
                            period,
                            state,
                            zone,
                            { onChoose(null) },
                            Modifier.onSizeChanged { summary = with(density) { it.height.toDp() } }.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
                        )
                    }
                    walkItems(state, zone) {
                        onChoose(it)
                        scope.launch { scaffold.bottomSheetState.partialExpand() }
                        scope.launch { list.animateScrollToItem(0) }
                    }
                }
            },
        ) { mapArea(covered) }
        header(Modifier.onSizeChanged { top = with(density) { it.height.toDp() } })
    }
}

@Composable
private fun Summary(title: String, period: String, state: WalksUiState, zone: ZoneId, onShowAll: () -> Unit, modifier: Modifier) {
    val alone = state.alone
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        when {
            state.loading -> SkeletonBlock(Modifier.fillMaxWidth(0.6f).height(20.dp))

            state.walks.isEmpty() -> Text("These walks are no longer on this phone", style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)

            alone != null -> {
                Text("${moment(alone, zone)} · ${size(alone)}", style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
                if (state.walks.size > 1) SecondaryButton("Show all ${state.walks.size} walks", onShowAll, Modifier.fillMaxWidth().padding(top = 8.dp))
            }

            else -> Text(String.format(Locale.US, "%d walks, %.0f km · %s", state.walks.size, state.walks.sumOf { it.kilometres }, period), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        }
    }
}

private fun LazyListScope.walkItems(state: WalksUiState, zone: ZoneId, onChoose: (Walk?) -> Unit) {
    if (state.walks.size < 2) return
    items(state.walks, key = { it.start }) { walk ->
        val chosen = walk == state.chosen
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(if (chosen) Palette.Accent.copy(alpha = 0.24f) else Color.Transparent)
                .selectable(chosen) { onChoose(walk.takeUnless { chosen }) }
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(SoftIcons.Walk, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Text(moment(walk, zone), style = MaterialTheme.typography.titleSmall)
                Text(size(walk), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }
    }
    item { Box(Modifier.height(24.dp)) }
}

private fun moment(walk: Walk, zone: ZoneId): String {
    val start = Instant.ofEpochMilli(walk.start).atZone(zone)
    val pattern = if (start.year == LocalDate.now(zone).year) "d MMMM, HH:mm" else "d MMMM yyyy, HH:mm"
    return start.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
}

private fun size(walk: Walk): String {
    val minutes = ((walk.end - walk.start) / 60_000).toInt()
    return String.format(Locale.US, "%.1f km", walk.kilometres) + if (minutes > 0) ", ${duration(minutes)}" else ""
}

private val SHEET_HANDLE = 14.dp
private val MIN_SUMMARY = 88.dp
private val LISTED_PEEK = 124.dp

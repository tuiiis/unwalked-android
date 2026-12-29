package lt.unwalked.feature.intro

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import lt.unwalked.core.ui.components.PrimaryButton
import lt.unwalked.core.ui.components.SidePanelWidth
import lt.unwalked.core.ui.components.SoftChoice
import lt.unwalked.core.ui.components.ThemeButton
import lt.unwalked.core.ui.components.colorOf
import lt.unwalked.core.ui.components.icon
import lt.unwalked.core.ui.components.isLandscape
import lt.unwalked.core.ui.components.readableWidth
import lt.unwalked.core.ui.theme.LocalPalette
import lt.unwalked.core.ui.theme.Palette
import lt.unwalked.domain.recommendation.Interest
import lt.unwalked.domain.validation.WalkLength

data class IntroActions(
    val onAllowLocation: () -> Unit = {},
    val onDone: (Set<Interest>, Double) -> Unit = { _, _ -> },
    val onSkip: () -> Unit = {},
    val onTheme: (Boolean) -> Unit = {},
)

@Composable
fun IntroScreen(hasLocation: Boolean, actions: IntroActions, locationAnswered: Boolean = false) {
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()
    var chosen by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var kilometres by rememberSaveable { mutableFloatStateOf(WalkLength.DEFAULT_KM.toFloat()) }
    val interests = Interest.entries.filter { it.name in chosen }.toSet()
    val plays = remember { List(PAGES) { Animatable(0f) } }
    val reach = IntroCity.reachFor(kilometres.toDouble())
    var previous by remember { mutableIntStateOf(reach) }
    var shown by remember { mutableIntStateOf(reach) }
    val swap = remember { Animatable(1f) }
    val next: () -> Unit = { scope.launch { pager.animateScrollToPage(minOf(pager.currentPage + 1, PAGES - 1)) } }
    LaunchedEffect(pager.currentPage) { plays[pager.currentPage].animateTo(1f, tween(PLAY_MILLIS[pager.currentPage], easing = FastOutSlowInEasing)) }
    LaunchedEffect(pager.currentPage) { if (pager.currentPage > 0) plays[0].snapTo(1f) }
    LaunchedEffect(locationAnswered) { if (locationAnswered && pager.currentPage == LOCATION_PAGE) pager.animateScrollToPage(LOCATION_PAGE + 1) }
    LaunchedEffect(reach) {
        if (reach == shown) return@LaunchedEffect
        previous = if (swap.value < 0.5f) previous else shown
        shown = reach
        swap.snapTo(0f)
        swap.animateTo(1f, tween(SWAP_MILLIS, easing = FastOutSlowInEasing))
    }
    BackHandler(pager.currentPage > 0) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }

    val map: @Composable (Modifier, Float) -> Unit = { modifier, focusY ->
        IntroMap({ IntroProgress(pager.currentPage + pager.currentPageOffsetFraction, plays[0].value, plays[1].value, plays[LOCATION_PAGE].value, swap.value) }, interests, previous to shown, focusY, modifier)
    }
    val top: @Composable () -> Unit = {
        Column(Modifier.readableWidth()) {
            Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                ThemeButton(actions.onTheme, Modifier.weight(1f))
                TextButton(onClick = actions.onSkip, modifier = Modifier.testTag("skipIntro")) { Text("Skip", color = Palette.Foreground) }
            }
            Steps(pager.currentPage)
        }
    }
    val texts: @Composable (Modifier) -> Unit = { modifier ->
        HorizontalPager(pager, modifier, verticalAlignment = Alignment.Bottom) { page ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                Column(Modifier.readableWidth().fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    when (page) {
                        0 -> Story("Your city lights up as you walk", "Every street you take leaves a glow.")
                        1 -> Story("Then we show what is still dark", "New places and walks next to the streets you know.")
                        LOCATION_PAGE -> Trust()
                        INTEREST_PAGE -> Interests(interests) { chosen = if (it.name in chosen) chosen - it.name else chosen + it.name }
                        else -> Length(kilometres, IntroCity.passed(reach, interests)) { kilometres = WalkLength.snap(it.toDouble()).toFloat() }
                    }
                }
            }
        }
    }
    val footer: @Composable () -> Unit = {
        Column(Modifier.readableWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val asks = pager.currentPage == LOCATION_PAGE && !hasLocation
            PrimaryButton(
                when {
                    asks -> "Allow location"
                    pager.currentPage == 0 -> "Next"
                    pager.currentPage == 1 -> "Show me"
                    pager.currentPage == PAGES - 1 -> "Open my map"
                    else -> "Next"
                },
                {
                    when {
                        asks -> actions.onAllowLocation()
                        pager.currentPage == PAGES - 1 -> actions.onDone(interests, kilometres.toDouble())
                        else -> next()
                    }
                },
                Modifier.testTag("introNext"),
            )
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                if (asks) TextButton(onClick = next) { Text("Not now") }
            }
        }
    }
    if (isLandscape()) {
        Row(Modifier.fillMaxSize().background(Palette.Background)) {
            map(Modifier.weight(1f).fillMaxHeight(), LANDSCAPE_FOCUS)
            Column(Modifier.width(SidePanelWidth).fillMaxHeight().systemBarsPadding()) {
                top()
                texts(Modifier.weight(1f))
                footer()
            }
        }
        return
    }
    Box(Modifier.fillMaxSize().background(Palette.Background)) {
        map(Modifier.fillMaxSize(), PORTRAIT_FOCUS)
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            top()
            texts(Modifier.weight(1f))
            footer()
        }
    }
}

@Composable
private fun Story(title: String, body: String) {
    Title(title)
    Text(body, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
}

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = Palette.Foreground, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Trust() {
    Title("Your map is yours")
    listOf("Your walking history stays on this phone", "Nothing is recorded until you start it", "Export or delete everything").forEach {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(LocalPalette.current.nature, CircleShape))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = Palette.Foreground)
        }
    }
}

@Composable
private fun Interests(chosen: Set<Interest>, onToggle: (Interest) -> Unit) {
    Title("What should we look for?")
    Text("Pick any, or none. You can change this later.", style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
    Interest.entries.chunked(2).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach {
                SoftChoice(it.label, it in chosen, Role.Checkbox, it.group.icon(), Modifier.weight(1f).fillMaxHeight().testTag("introInterest-${it.name}"), LocalPalette.current.colorOf(it.group), Alignment.Start) { onToggle(it) }
            }
        }
    }
}

@Composable
private fun Length(kilometres: Float, passed: List<IntroPin>, onLength: (Float) -> Unit) {
    val summary = "${WalkLength.kilometres(kilometres.toDouble())}, about ${WalkLength.duration(WalkLength.minutes(kilometres.toDouble()))}"
    Title("How long is a good walk?")
    Column {
        Text(WalkLength.kilometres(kilometres.toDouble()), style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"), color = Palette.Foreground)
        Text("about ${WalkLength.duration(WalkLength.minutes(kilometres.toDouble()))} on foot", style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = Palette.Muted)
    }
    Slider(
        value = kilometres,
        onValueChange = onLength,
        valueRange = WalkLength.MIN_KM.toFloat()..IntroCity.MAX_KM.toFloat(),
        steps = IntroCity.REACHES - 2,
        colors = SliderDefaults.colors(inactiveTrackColor = Palette.Outline.copy(alpha = 0.3f), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        modifier = Modifier.testTag("introLength").semantics {
            contentDescription = "Walk length"
            stateDescription = summary
        },
    )
    Text(onTheWay(passed), style = MaterialTheme.typography.bodyMedium, color = Palette.Foreground, modifier = Modifier.testTag("introOnTheWay"))
}

fun onTheWay(passed: List<IntroPin>): String {
    if (passed.isEmpty()) return "A longer walk reaches new places"
    val parts = Interest.entries.mapNotNull { interest ->
        val count = passed.count { it.interest == interest }
        if (count == 0) null else "$count ${if (count == 1) interest.one else interest.many}"
    }
    return "On the way: " + parts.joinToString(", ")
}

private val Interest.one: String get() = listOf("place to eat", "park", "sight", "shop")[ordinal]
private val Interest.many: String get() = listOf("places to eat", "parks", "sights", "shops")[ordinal]

@Composable
private fun Steps(current: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp).semantics { contentDescription = "Step ${current + 1} of $PAGES" },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(PAGES) { step ->
            val color by animateColorAsState(if (step <= current) Palette.Accent else Palette.Line, label = "step")
            Box(Modifier.weight(1f).height(4.dp).background(color, CircleShape))
        }
    }
}

private const val PAGES = 5
private const val LOCATION_PAGE = 2
private const val INTEREST_PAGE = 3
private const val PORTRAIT_FOCUS = 0.34f
private const val LANDSCAPE_FOCUS = 0.5f
private const val SWAP_MILLIS = 220
private val PLAY_MILLIS = listOf(5_000, 4_000, 2_200, 0, 0)

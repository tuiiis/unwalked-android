package lt.unwalked.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import lt.unwalked.core.ui.theme.UnwalkedTheme
import lt.unwalked.domain.recommendation.CategoryGroup
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.route.RouteShape
import lt.unwalked.domain.route.WalkRoute
import lt.unwalked.domain.stats.City
import lt.unwalked.domain.stats.CityDays
import lt.unwalked.domain.stats.CountryDays
import lt.unwalked.domain.stats.DayBand
import lt.unwalked.domain.stats.FavouritePlace
import lt.unwalked.domain.stats.FunFact
import lt.unwalked.domain.stats.FunFacts
import lt.unwalked.domain.stats.Period
import lt.unwalked.domain.stats.PeriodRange
import lt.unwalked.domain.stats.PeriodStats
import lt.unwalked.domain.stats.PlaceHabits
import lt.unwalked.domain.stats.Travel
import lt.unwalked.domain.stats.Walk
import lt.unwalked.feature.map.MapActions
import lt.unwalked.feature.map.MapScreen
import lt.unwalked.feature.map.MapSummary
import lt.unwalked.feature.map.MapUiState
import lt.unwalked.feature.stats.StatsScreen
import lt.unwalked.feature.stats.StatsUiState
import lt.unwalked.feature.stats.WalksScreen
import lt.unwalked.feature.stats.WalksUiState
import lt.unwalked.feature.walk.RoutePreviewScreen
import lt.unwalked.feature.walk.RouteUiState
import lt.unwalked.feature.walk.WalkActions
import lt.unwalked.feature.walk.WalkFormState
import lt.unwalked.feature.walk.WalkScreen
import lt.unwalked.tracking.RecordingStatus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class TextFitsTest(private val width: Int, private val fontScale: Float) {
    @get:Rule
    val compose = createComposeRule()

    private val vilnius = City("Vilnius", "LT", 54.69, 25.28, 590_000)
    private val path = listOf(LatLon(54.69, 25.28), LatLon(54.70, 25.29), LatLon(54.69, 25.30))

    private fun stats(bestDayCells: Int) = StatsUiState(
        loading = false,
        period = Period.AllTime,
        range = PeriodRange(0, 1, 0, "All time", "Since 3 September 2025"),
        stats = PeriodStats(
            newCells = 27_000,
            visitedCells = 27_000,
            newPlaces = 1_284,
            walkedKm = 2_841.0,
            exploredPercent = 15,
            exploredDelta = null,
            longestWalk = Walk(0, 28.4, 7 * 3_600_000L),
            totalCells = 27_000,
            facts = listOf(
                FunFact.Distance(2_841.0, FunFacts.landmarks.last(), 9.5, null),
                FunFact.TimeOfDay(DayBand.Afternoon, 48, List(24) { it.toDouble() }),
                FunFact.FavouriteDay(DayOfWeek.WEDNESDAY, 23, List(7) { it + 1.0 }),
                FunFact.BestDay(LocalDate.of(2026, 5, 2), bestDayCells),
                FunFact.Streak(120),
                FunFact.Pace(4.3, 6.1, 1.2),
            ),
            travel = Travel(listOf(CityDays(vilnius, 40)), listOf(CountryDays("LT", "Lithuania", 40)), vilnius, 100, 0),
            longestPath = path,
        ),
        longestWalkDay = "12 September",
        places = PlaceHabits(listOf(FavouritePlace(7, 54.7, 25.3, "Fixas", "bicycle_shop", CategoryGroup.Shops, 118)), listOf(CategoryGroup.Shops to 18)),
    )

    private fun cutOff(content: @Composable () -> Unit): List<String> {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) { UnwalkedTheme { Box(Modifier.width(width.dp)) { content() } } }
        }
        return compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { node ->
            val found = mutableListOf<TextLayoutResult>()
            compose.runOnUiThread { node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(found) }
            found.firstOrNull()?.takeIf { it.layoutInput.overflow != TextOverflow.Ellipsis && it.isCutOff() }?.layoutInput?.text?.text
        }
    }

    private fun TextLayoutResult.isCutOff(): Boolean =
        multiParagraph.height - size.height > TOLERANCE ||
            (!layoutInput.softWrap && multiParagraph.maxIntrinsicWidth - size.width > TOLERANCE) ||
            (0 until lineCount).any { getLineRight(it) - getLineLeft(it) - size.width > TOLERANCE }

    @Test
    fun statsWithABigBestDay() = assertEquals(emptyList<String>(), cutOff { StatsScreen(stats(154), {}, {}) })

    @Test
    fun statsWithASmallBestDay() = assertEquals(emptyList<String>(), cutOff { StatsScreen(stats(6), {}, {}) })

    @Test
    fun map() = assertEquals(
        emptyList<String>(),
        cutOff {
            MapScreen(
                MapUiState(loading = false, period = Period.Year, summary = MapSummary("You explored 38% of your usual area", "Past 12 months · ~15 km of streets · ~1.0 km new in the past month"), hasHistory = true, recording = RecordingStatus.Healthy),
                MapActions(),
                map = { Box(it) },
            )
        },
    )

    @Test
    fun walksOnTheMap() = assertEquals(
        emptyList<String>(),
        cutOff { WalksScreen("Walks from 12:00 to 18:00", "All time", WalksUiState(loading = false, walks = List(3) { Walk(it * 86_400_000L, 28.4, it * 86_400_000L + 25_200_000L) }), {}, {}) { modifier, _ -> Box(modifier) } },
    )

    @Test
    fun walk() = assertEquals(emptyList<String>(), cutOff { WalkScreen(WalkFormState(), WalkActions()) })

    @Test
    fun route() = assertEquals(
        emptyList<String>(),
        cutOff { RoutePreviewScreen(RouteUiState.Ready(WalkRoute(emptyList(), 13_540.0, 164, RouteShape.Loop, 420, 1, 29)), {}, {}, {}, {}, {}) { modifier, _, _, _ -> Box(modifier) } },
    )

    companion object {
        private const val TOLERANCE = 2f

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}dp, text {1}x")
        fun sizes() = listOf<Array<Any>>(arrayOf(360, 1f), arrayOf(320, 1f), arrayOf(411, 1.3f), arrayOf(360, 2f))
    }
}

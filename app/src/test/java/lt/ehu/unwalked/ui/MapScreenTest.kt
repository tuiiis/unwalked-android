package lt.ehu.unwalked.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import lt.ehu.unwalked.core.ui.theme.UnwalkedTheme
import lt.ehu.unwalked.domain.recommendation.CategoryGroup
import lt.ehu.unwalked.domain.recommendation.Hook
import lt.ehu.unwalked.domain.recommendation.PlaceCandidate
import lt.ehu.unwalked.domain.recommendation.Recommendation
import lt.ehu.unwalked.domain.route.RouteShape
import lt.ehu.unwalked.domain.route.WalkRoute
import lt.ehu.unwalked.domain.stats.Period
import lt.ehu.unwalked.feature.discover.DiscoverActions
import lt.ehu.unwalked.feature.discover.DiscoverContent
import lt.ehu.unwalked.feature.discover.DiscoverUiState
import lt.ehu.unwalked.feature.map.MapActions
import lt.ehu.unwalked.feature.map.MapScreen
import lt.ehu.unwalked.feature.map.MapSummary
import lt.ehu.unwalked.feature.map.MapUiState
import lt.ehu.unwalked.tracking.RecordingStatus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class MapScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val summary = MapSummary("You explored 38% of your usual area", "Year 2026 · 412 streets · 26 new this month")

    private fun show(state: MapUiState) = compose.setContent { UnwalkedTheme { MapScreen(state, MapActions()) { modifier -> Box(modifier) } } }

    @Test
    fun startRecordingAndFindSomethingNewBeforeFirstSearch() {
        show(MapUiState(loading = false, summary = summary, hasHistory = true, recording = RecordingStatus.Off))

        compose.onNodeWithTag("startRecording").assertIsDisplayed()
        compose.onNodeWithTag("findNew").assertIsDisplayed()
    }

    @Test
    fun findSomethingNewIsGoneAfterFirstUse() {
        show(MapUiState(loading = false, summary = summary, hasHistory = true, recording = RecordingStatus.Off, showFindNew = false))

        compose.onNodeWithTag("startRecording").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithTag("findNew").fetchSemanticsNodes().size)
    }

    private val cafe = Recommendation(PlaceCandidate(1, "Cat Cafe", "cafe", 0.0, 0.0, 1), CategoryGroup.Food, 160.0, 2, Hook.Nearby)

    @Test
    fun theListOpensOverTheMapAndAPlaceCanBeChosen() {
        var opened: Recommendation? = null
        val places = DiscoverUiState(content = DiscoverContent.Ready(listOf(cafe), 1))
        compose.setContent { UnwalkedTheme { MapScreen(MapUiState(loading = false, summary = summary, hasHistory = true, recording = RecordingStatus.Healthy), MapActions(), places, DiscoverActions(onOpen = { opened = it })) { modifier -> Box(modifier) } } }

        compose.onNodeWithText("1 place for you").assertIsDisplayed()
        compose.onNodeWithTag("placesHeader").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("place-1").assertIsDisplayed().performClick()

        assertEquals(cafe, opened)
    }

    @Test
    fun searchHappensOnTheMapScreen() {
        var query = ""
        compose.setContent { UnwalkedTheme { MapScreen(MapUiState(loading = false), MapActions(), DiscoverUiState(), DiscoverActions(onQuery = { query = it })) { modifier -> Box(modifier) } } }

        compose.onNodeWithTag("placesHeader").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("openSearch").performClick()
        compose.onNodeWithTag("query").performTextInput("cafe")

        assertEquals("cafe", query)
    }

    @Test
    fun searchAndFiltersLiveInTheOpenListOnly() {
        val places = DiscoverUiState(content = DiscoverContent.Ready(listOf(cafe), 1))
        compose.setContent { UnwalkedTheme { MapScreen(MapUiState(loading = false, summary = summary, hasHistory = true), MapActions(), places) { modifier -> Box(modifier) } } }
        listOf("openSearch", "filters", "query").forEach { compose.onNodeWithTag(it).assertDoesNotExist() }
        compose.onNodeWithTag("period").assertIsDisplayed()

        compose.onNodeWithTag("placesHeader").performClick()
        compose.waitForIdle()

        listOf("openSearch", "filters", "place-1").forEach { compose.onNodeWithTag(it).assertIsDisplayed() }
        compose.onNodeWithTag("period").assertDoesNotExist()
        compose.onNodeWithText(summary.headline).assertDoesNotExist()
    }

    @Test
    fun closingSearchClearsTheQuery() {
        var query = ""
        compose.setContent { UnwalkedTheme { MapScreen(MapUiState(loading = false), MapActions(), DiscoverUiState(), DiscoverActions(onQuery = { query = it })) { modifier -> Box(modifier) } } }
        compose.onNodeWithTag("placesHeader").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("openSearch").performClick()
        compose.onNodeWithTag("query").performTextInput("cafe")

        compose.onNodeWithContentDescription("Close search").performClick()

        assertEquals("", query)
        compose.onNodeWithTag("openSearch").assertIsDisplayed()
    }

    @Test
    fun thePeriodIsChosenFromTheMenu() {
        var chosen: Period? = null
        compose.setContent { UnwalkedTheme { MapScreen(MapUiState(loading = false), MapActions(onPeriod = { chosen = it })) { modifier -> Box(modifier) } } }

        compose.onNodeWithTag("period").performClick()
        compose.onNodeWithText("All time").performClick()

        assertEquals(Period.AllTime, chosen)
    }

    @Test
    fun noListDuringAWalk() {
        val walk = WalkRoute(emptyList(), 3540.0, 44, RouteShape.Loop, 20, 1, 29)
        compose.setContent { UnwalkedTheme { MapScreen(MapUiState(loading = false, walk = walk), MapActions(), DiscoverUiState(content = DiscoverContent.Ready(listOf(cafe), 1))) { modifier -> Box(modifier) } } }

        compose.onNodeWithText("End walk").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithTag("place-1").fetchSemanticsNodes().size)
    }
}

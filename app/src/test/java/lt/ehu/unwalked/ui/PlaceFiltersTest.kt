package lt.ehu.unwalked.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import lt.ehu.unwalked.core.ui.theme.UnwalkedTheme
import lt.ehu.unwalked.domain.recommendation.SortOrder
import lt.ehu.unwalked.feature.discover.DiscoverTab
import lt.ehu.unwalked.feature.discover.DiscoverUiState
import lt.ehu.unwalked.feature.discover.PlaceFilters
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class PlaceFiltersTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun popularCanBeChosenFromTheHomeScreen() {
        var chosen: DiscoverTab? = null
        compose.setContent { UnwalkedTheme { PlaceFilters(DiscoverUiState(city = "Vilnius"), {}, {}, { chosen = it }) } }
        compose.onNodeWithTag("filters").performClick()
        compose.onNodeWithText("Popular in Vilnius").performClick()
        assertEquals(DiscoverTab.Popular, chosen)
        compose.onNodeWithText("Popular in Vilnius").assertDoesNotExist()
    }

    @Test
    fun nothingIsOfferedTwice() {
        compose.setContent { UnwalkedTheme { PlaceFilters(DiscoverUiState(tabs = DiscoverTab.entries), {}, {}, {}) } }
        compose.onNodeWithTag("filters").performClick()
        listOf("For you", "Popular", "Near your usual routes", "Food and drink", "Parks", "Culture", "Shops", "Closest first").forEach { compose.onNodeWithText(it).assertExists() }
        listOf("All", "Closest", "Best match", "Closest to me").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
    }

    @Test
    fun closestFirstCanBeTurnedOnAndOff() {
        var order by mutableStateOf(SortOrder.BestMatch)
        compose.setContent { UnwalkedTheme { PlaceFilters(DiscoverUiState(order = order), {}, { order = it }, {}) } }
        compose.onNodeWithTag("filters").performClick()
        compose.onNodeWithText("Closest first").performClick()
        assertEquals(SortOrder.Closest, order)
        compose.onNodeWithText("Closest first").performClick()
        assertEquals(SortOrder.BestMatch, order)
    }
}

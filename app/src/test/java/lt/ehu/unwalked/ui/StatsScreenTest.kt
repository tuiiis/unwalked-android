package lt.ehu.unwalked.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import lt.ehu.unwalked.core.ui.theme.UnwalkedTheme
import lt.ehu.unwalked.domain.stats.City
import lt.ehu.unwalked.domain.stats.CityDays
import lt.ehu.unwalked.domain.stats.CountryDays
import lt.ehu.unwalked.domain.stats.Period
import lt.ehu.unwalked.domain.stats.PeriodRange
import lt.ehu.unwalked.domain.stats.PeriodStats
import lt.ehu.unwalked.domain.stats.Travel
import lt.ehu.unwalked.feature.stats.StatsScreen
import lt.ehu.unwalked.feature.stats.StatsUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class StatsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val vilnius = City("Vilnius", "LT", 54.69, 25.28, 590_000)
    private val cities = listOf(
        CityDays(vilnius, 40),
        CityDays(City("Krakow", "PL", 50.06, 19.94, 800_000), 2),
        CityDays(City("Warsaw", "PL", 52.23, 21.01, 1_800_000), 5),
    )
    private val countries = listOf(CountryDays("LT", "Lithuania", 40), CountryDays("PL", "Poland", 7)) +
        listOf("LV", "EE", "DE", "FR", "IT", "ES", "PT", "SE", "FI", "NO", "DK", "CZ").map { CountryDays(it, "Country $it", 1) }

    @Test
    fun aCountryShowsItsNameAndZoomsToTheCityWithMostWalks() {
        val stats = PeriodStats(26, 140, 3, 41.2, 38, 4, null, 412, travel = Travel(cities, countries, vilnius, 85, 7))
        compose.setContent { UnwalkedTheme { StatsScreen(StatsUiState(loading = false, period = Period.Month, range = PeriodRange(0, 1, 0, "November 2026", "What is new this month"), stats = stats), {}, {}) } }

        compose.onNodeWithContentDescription("Country CZ").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Poland").performScrollTo().performClick()
        compose.onNodeWithText("Poland").assertIsDisplayed()
        compose.onNodeWithContentDescription("Globe zoomed to Warsaw").assertExists()

        compose.onNodeWithContentDescription("Poland").performClick()
        compose.onNodeWithContentDescription("Globe with 3 cities you walked in").assertExists()
    }
}

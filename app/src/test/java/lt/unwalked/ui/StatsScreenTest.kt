package lt.unwalked.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import lt.unwalked.core.ui.theme.UnwalkedTheme
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.share.ShareCard
import lt.unwalked.domain.stats.City
import lt.unwalked.domain.stats.CityDays
import lt.unwalked.domain.stats.CountryDays
import lt.unwalked.domain.stats.Hex
import lt.unwalked.domain.stats.Honeycomb
import lt.unwalked.domain.stats.Period
import lt.unwalked.domain.stats.PeriodRange
import lt.unwalked.domain.stats.PeriodStats
import lt.unwalked.domain.stats.Travel
import lt.unwalked.domain.stats.Walk
import lt.unwalked.feature.stats.SharePicture
import lt.unwalked.feature.stats.ShareState
import lt.unwalked.feature.stats.StatsScreen
import lt.unwalked.feature.stats.StatsShare
import lt.unwalked.feature.stats.StatsUiState
import org.junit.Assert.assertEquals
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
        var opened: City? = null
        val stats = PeriodStats(26, 140, 3, 41.2, 38, 4, null, 412, travel = Travel(cities, countries, vilnius, 85, 7))
        compose.setContent { UnwalkedTheme { StatsScreen(StatsUiState(loading = false, period = Period.Month, range = PeriodRange(0, 1, 0, "November 2026", "What is new this month"), stats = stats), {}, {}, onOpenCity = { opened = it }) } }

        compose.onNodeWithContentDescription("Country CZ").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Poland").performScrollTo().performClick()
        compose.onNodeWithText("Poland").assertIsDisplayed()
        compose.onNodeWithContentDescription("Globe zoomed to Warsaw").assertExists()
        compose.onNodeWithContentDescription("Open Warsaw on the map").performClick()
        assertEquals("Warsaw", opened?.name)

        compose.onNodeWithContentDescription("Poland").performClick()
        compose.onNodeWithContentDescription("Globe with 3 cities you walked in").assertExists()
    }

    @Test
    fun honeycombBadgesAndTheLongestWalkReplaceThePlainRows() {
        val path = listOf(LatLon(54.69, 25.28), LatLon(54.70, 25.29), LatLon(54.69, 25.30))
        val stats = PeriodStats(26, 140, 3, 41.2, 18, 4, Walk(0, 2.5, 34 * 60_000L), 441, longestPath = path)
        val state = StatsUiState(loading = false, period = Period.Month, range = PeriodRange(0, 1, 0, "November 2026", "What is new this month"), stats = stats, longestWalkDay = "2 December", honeycomb = Honeycomb(listOf(Hex(path, 1f)), emptyList()))
        compose.setContent { UnwalkedTheme { StatsScreen(state, {}, {}) } }

        compose.onNodeWithText("18% of your area is explored").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Up 4% this period\nStronger colour means more walks").assertExists()
        compose.onNodeWithContentDescription("5 km of streets, earned").assertExists()
        compose.onNodeWithContentDescription("20 km of streets, not earned yet").assertExists()
        compose.onNodeWithText("3.7 km to the 20 km badge").assertExists()
        compose.onNodeWithText("2.5 km on 2 December, 34 min").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun shareIconOpensTheDialogAndAGuestIsAskedToSignIn() {
        val stats = PeriodStats(26, 140, 3, 41.2, 18, 4, null, 441)
        val card = ShareCard.Area("November 2026", 26, 3, 41.2, emptyList())
        val state = StatsUiState(loading = false, period = Period.Month, range = PeriodRange(0, 1, 0, "November 2026", "What is new this month"), stats = stats, shares = listOf(card, ShareCard.Streak("November 2026", 5)))
        val picture = SharePicture(card.achievement, ByteArray(0))
        var opened = 0
        var signIn = 0
        var share by mutableStateOf<ShareState>(ShareState.Closed)
        compose.setContent { UnwalkedTheme { StatsScreen(state, {}, {}, share = StatsShare(share, signedIn = false, onOpen = { opened++ }, onPage = {}, onPublish = {}, onClose = {}, onSignIn = { signIn++ })) } }

        compose.onNodeWithContentDescription("Share your stats").performClick()
        assertEquals(1, opened)
        share = ShareState.Open(2, pictures = mapOf(0 to picture))
        compose.onNodeWithText("Sharing makes a public link, so it needs an account. Your walks stay on this phone.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Picture 1 of 2").assertIsDisplayed()
        compose.onNodeWithText("Sign in to share").performClick()
        assertEquals(1, signIn)
    }

    @Test
    fun noShareIconWithoutStats() {
        val state = StatsUiState(loading = false, period = Period.Month, range = PeriodRange(0, 1, 0, "November 2026", "What is new this month"), stats = PeriodStats(0, 0, 0, 0.0, 0, null, null, 0))
        compose.setContent { UnwalkedTheme { StatsScreen(state, {}, {}, share = StatsShare(ShareState.Closed, signedIn = true, onOpen = {}, onPage = {}, onPublish = {}, onClose = {}, onSignIn = {})) } }

        compose.onNodeWithContentDescription("Share your stats").assertDoesNotExist()
    }
}

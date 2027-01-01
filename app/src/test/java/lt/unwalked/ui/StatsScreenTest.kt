package lt.unwalked.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.time.DayOfWeek
import java.time.ZoneId
import lt.unwalked.core.ui.theme.UnwalkedTheme
import lt.unwalked.domain.recommendation.CategoryGroup
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.share.ShareCard
import lt.unwalked.domain.stats.City
import lt.unwalked.domain.stats.CityDays
import lt.unwalked.domain.stats.CountryDays
import lt.unwalked.domain.stats.DayBand
import lt.unwalked.domain.stats.FavouritePlace
import lt.unwalked.domain.stats.FunFact
import lt.unwalked.domain.stats.Hex
import lt.unwalked.domain.stats.Honeycomb
import lt.unwalked.domain.stats.Period
import lt.unwalked.domain.stats.PeriodRange
import lt.unwalked.domain.stats.PeriodStats
import lt.unwalked.domain.stats.PlaceHabits
import lt.unwalked.domain.stats.Travel
import lt.unwalked.domain.stats.Walk
import lt.unwalked.domain.stats.WalkFilter
import lt.unwalked.feature.stats.SharePicture
import lt.unwalked.feature.stats.ShareState
import lt.unwalked.feature.stats.StatsScreen
import lt.unwalked.feature.stats.StatsShare
import lt.unwalked.feature.stats.StatsUiState
import lt.unwalked.feature.stats.WalksScreen
import lt.unwalked.feature.stats.WalksUiState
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
        compose.setContent { UnwalkedTheme { StatsScreen(StatsUiState(loading = false, period = Period.Month, range = PeriodRange(0, 1, 0, "Past month", "Since 15 October 2026"), stats = stats), {}, {}, onOpenCity = { opened = it }) } }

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
        val state = StatsUiState(loading = false, period = Period.Month, range = PeriodRange(0, 1, 0, "Past month", "Since 15 October 2026"), stats = stats, longestWalkDay = "2 December", honeycomb = Honeycomb(listOf(Hex(path, 1f)), emptyList()))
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
        val card = ShareCard.Area("Past month", 26, 3, 41.2, emptyList())
        val state = StatsUiState(loading = false, period = Period.Month, range = PeriodRange(0, 1, 0, "Past month", "Since 15 October 2026"), stats = stats, shares = listOf(card, ShareCard.Streak("Past month", 5)))
        val picture = SharePicture(card.achievement, ByteArray(0))
        var opened = 0
        var signIn = 0
        var share by mutableStateOf<ShareState>(ShareState.Closed)
        compose.setContent { UnwalkedTheme { StatsScreen(state, {}, {}, share = StatsShare(share, signedIn = false, onOpen = { opened++ }, onPage = {}, onPublish = {}, onClose = {}, onSignIn = { signIn++ })) } }

        compose.onNodeWithContentDescription("Share your stats").performClick()
        assertEquals(1, opened)
        share = ShareState.Open(2, pictures = mapOf(0 to picture))
        compose.onNodeWithText("Sign in to get a link your friends can open. Your walks stay on this phone.").assertIsDisplayed()
        compose.onNodeWithText("Heads up: a map can show where you live. That's personal, so share it only with people you trust.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Picture 1 of 2").assertIsDisplayed()
        compose.onNodeWithText("Sign in to share").performClick()
        assertEquals(1, signIn)
    }

    @Test
    fun sharingWarnsAboutPersonalDataBeforeTheLinkIsMade() {
        val stats = PeriodStats(26, 140, 3, 41.2, 18, 4, null, 441)
        val card = ShareCard.Area("Past month", 26, 3, 41.2, emptyList())
        val state = StatsUiState(loading = false, period = Period.Month, range = PeriodRange(0, 1, 0, "Past month", "Since 15 October 2026"), stats = stats, shares = listOf(card))
        val open = ShareState.Open(1, pictures = mapOf(0 to SharePicture(card.achievement, ByteArray(0))))
        var published = 0
        compose.setContent { UnwalkedTheme { StatsScreen(state, {}, {}, share = StatsShare(open, signedIn = true, onOpen = {}, onPage = {}, onPublish = { published++ }, onClose = {}, onSignIn = {})) } }

        compose.onNodeWithText("Heads up: a map can show where you live. That's personal, so share it only with people you trust.").performScrollTo().assertIsDisplayed()
        assertEquals(0, published)
        compose.onNodeWithText("Share link").performClick()
        assertEquals(1, published)
    }

    @Test
    fun placesDaysPartsOfTheDayAndTheLongestWalkOpenOnTheMap() {
        val cafe = FavouritePlace(7, 54.7, 25.3, "Caffeine", "coffee_shop", CategoryGroup.Food, 12)
        val longest = Walk(500, 2.5, 34 * 60_000L)
        val facts = listOf(FunFact.TimeOfDay(DayBand.Afternoon, 80, List(24) { if (it in 12..17) 2.0 else 0.0 }), FunFact.FavouriteDay(DayOfWeek.WEDNESDAY, 60, listOf(0.0, 1.0, 5.0, 1.0, 1.0, 1.0, 1.0)))
        val stats = PeriodStats(26, 140, 3, 41.2, 18, 4, longest, 441, facts = facts)
        val state = StatsUiState(loading = false, period = Period.Month, range = PeriodRange(100, 900, 0, "Past month", "Since 15 October 2026"), stats = stats, longestWalkDay = "2 December", places = PlaceHabits(listOf(cafe), listOf(CategoryGroup.Food to 12)))
        val opened = mutableListOf<Any>()
        compose.setContent { UnwalkedTheme { StatsScreen(state, {}, {}, onOpenPlace = { opened += it }, onOpenWalks = { title, filter -> opened += title to filter }) } }

        compose.onNodeWithText("Caffeine").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Wednesday, 5.0 km").performScrollTo().performClick()
        compose.onNodeWithContentDescription("12:00 to 18:00, 12 km").performScrollTo().performClick()
        compose.onNodeWithText("Your longest adventure").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Monday, 0.0 km").assertIsNotEnabled()

        assertEquals(
            listOf(
                cafe,
                "Wednesdays" to WalkFilter(100, 900, weekday = DayOfWeek.WEDNESDAY),
                "Walks from 12:00 to 18:00" to WalkFilter(100, 900, hours = 12..17),
                "Your longest adventure" to WalkFilter(500, 34 * 60_000L),
            ),
            opened,
        )
    }

    @Test
    fun aWalkFromTheListIsShownAloneAndAllCanComeBack() {
        val walks = listOf(Walk(1_798_200_000_000, 3.1, 1_798_202_880_000), Walk(1_797_600_000_000, 2.4, 1_797_602_000_000))
        var state by mutableStateOf(WalksUiState(loading = false, walks = walks))
        compose.setContent { UnwalkedTheme { WalksScreen("Wednesdays", "Past 12 months", state, {}, { state = state.copy(chosen = it) }, ZoneId.of("Europe/Vilnius")) { modifier, _ -> Box(modifier) } } }

        compose.onNodeWithText("2 walks, 6 km · Past 12 months").assertIsDisplayed()
        compose.onNodeWithText("3.1 km, 48 min").performClick()
        assertEquals(walks.first(), state.chosen)
        compose.onNodeWithText("Show all 2 walks").performClick()
        assertEquals(null, state.chosen)
    }

    @Test
    fun noShareIconWithoutStats() {
        val state = StatsUiState(loading = false, period = Period.Month, range = PeriodRange(0, 1, 0, "Past month", "Since 15 October 2026"), stats = PeriodStats(0, 0, 0, 0.0, 0, null, null, 0))
        compose.setContent { UnwalkedTheme { StatsScreen(state, {}, {}, share = StatsShare(ShareState.Closed, signedIn = true, onOpen = {}, onPage = {}, onPublish = {}, onClose = {}, onSignIn = {})) } }

        compose.onNodeWithContentDescription("Share your stats").assertDoesNotExist()
    }
}

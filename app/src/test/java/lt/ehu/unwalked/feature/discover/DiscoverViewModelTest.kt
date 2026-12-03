package lt.ehu.unwalked.feature.discover

import com.uber.h3core.H3Core
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import lt.ehu.unwalked.core.error.AppError
import lt.ehu.unwalked.core.error.ErrorReporter
import lt.ehu.unwalked.core.error.Outcome
import lt.ehu.unwalked.core.network.NetworkModule
import lt.ehu.unwalked.core.network.SafeApiCall
import lt.ehu.unwalked.data.feedback.FeedbackRepository
import lt.ehu.unwalked.domain.recommendation.CandidateCells
import lt.ehu.unwalked.domain.recommendation.CategoryGroup
import lt.ehu.unwalked.domain.recommendation.HabitualPoint
import lt.ehu.unwalked.domain.recommendation.Hook
import lt.ehu.unwalked.domain.recommendation.Interest
import lt.ehu.unwalked.domain.recommendation.PlaceCandidate
import lt.ehu.unwalked.domain.recommendation.PopularPlace
import lt.ehu.unwalked.domain.recommendation.RecommendationEngine
import lt.ehu.unwalked.domain.recommendation.SortOrder
import lt.ehu.unwalked.testing.FakeApi
import lt.ehu.unwalked.testing.FakeHabitualSource
import lt.ehu.unwalked.testing.FakeHiddenPlaceDao
import lt.ehu.unwalked.testing.FakeOutboxDao
import lt.ehu.unwalked.testing.FakePlacesRepository
import lt.ehu.unwalked.testing.MainDispatcherRule
import lt.ehu.unwalked.testing.networkDown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DiscoverViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val h3 = H3Core.newInstance()
    private val home = HabitualPoint(54.6872, 25.2797)
    private val homeCell = h3.latLngToCell(home.lat, home.lon, 11)
    private val api = FakeApi()
    private val outbox = FakeOutboxDao()
    private var consent = true

    private fun place(id: Long, name: String, category: String, northMetres: Double): PlaceCandidate {
        val lat = home.lat + northMetres / 111_320.0
        return PlaceCandidate(id, name, category, lat, home.lon, h3.latLngToCell(lat, home.lon, 11))
    }

    private val places = FakePlacesRepository(
        Outcome.Success(listOf(place(1, "Cat Cafe", "cafe", 60.0), place(2, "Bernardine Garden", "park", 180.0), place(3, "Home bakery", "bakery", 0.0))),
    )

    private val shownSince = MutableStateFlow(0L)
    private val dataVersion = MutableStateFlow(0)

    private fun viewModel(history: FakeHabitualSource = FakeHabitualSource(mapOf(homeCell to 4), listOf(home)), tab: DiscoverTab = DiscoverTab.NewForYou) = DiscoverViewModel(
        history,
        places,
        FakeHiddenPlaceDao(),
        FeedbackRepository(outbox, api, SafeApiCall(NetworkModule.json), consent = { consent }),
        CandidateCells(h3, 9),
        RecommendationEngine(),
        ErrorReporter(log = { _, _ -> }),
        since = { shownSince.value },
        sinceChanges = shownSince,
        dataChanges = dataVersion,
        position = { home },
    ).apply { onTab(tab) }

    private suspend fun DiscoverViewModel.ready() = state.first { it.content is DiscoverContent.Ready }.content as DiscoverContent.Ready

    @Test
    fun ranksUnvisitedPlacesClosestToUsualRoutesFirst() = runTest {
        val vm = viewModel()
        assertEquals(listOf("Cat Cafe", "Bernardine Garden"), vm.ready().items.map { it.place.name })
        assertEquals(19, places.requestedCells.size)
    }

    @Test
    fun searchCategoryAndOrderFilterTheList() = runTest {
        val vm = viewModel()
        vm.onOrder(SortOrder.Closest)
        assertEquals(listOf("Cat Cafe", "Bernardine Garden"), vm.ready().items.map { it.place.name })
        vm.onGroup(CategoryGroup.Nature)
        assertEquals(listOf("Bernardine Garden"), vm.ready().items.map { it.place.name })
        vm.onGroup(CategoryGroup.Food)
        assertEquals(listOf("Cat Cafe", "Bernardine Garden"), vm.ready().items.map { it.place.name })
        vm.onGroup(CategoryGroup.All)
        vm.onQuery("cat")
        assertEquals(listOf("Cat Cafe"), vm.ready().items.map { it.place.name })
    }

    @Test
    fun notNowHidesAndSendsDismissedFeedback() = runTest {
        val vm = viewModel()
        val cafe = vm.ready().items.first { it.place.id == 1L }
        vm.notNow(cafe)
        assertEquals(listOf("Bernardine Garden"), vm.ready().items.map { it.place.name })
        assertEquals("dismissed", api.feedback.single().action)
        vm.undoHide()
        assertEquals(2, vm.ready().items.size)
    }

    @Test
    fun noFeedbackWithoutConsent() = runTest {
        consent = false
        val vm = viewModel()
        vm.go(vm.ready().items.first())
        assertTrue(api.feedback.isEmpty())
        assertTrue(outbox.entries.isEmpty())
    }

    @Test
    fun choosingAnotherPeriodReloadsForThatPeriod() = runTest {
        val history = FakeHabitualSource(mapOf(homeCell to 4), listOf(home))
        val vm = viewModel(history)
        vm.ready()

        shownSince.value = 1_000L
        vm.ready()

        assertEquals(listOf(0L, 1_000L), history.asked)
    }

    @Test
    fun deletingAllHistoryClearsThePlaces() = runTest {
        places.famous = Outcome.Success(listOf(PopularPlace("Q2", "Gediminas Tower", "museum", home.lat, home.lon, 4812, null, "https://www.openstreetmap.org/node/2", "Vilnius")))
        val history = FakeHabitualSource(mapOf(homeCell to 4), listOf(home))
        val vm = viewModel(history)
        assertEquals(2, vm.ready().items.size)

        vm.onTab(DiscoverTab.Popular)
        vm.state.first { it.city == "Vilnius" }

        history.visited = emptyMap()
        dataVersion.value++

        val after = vm.state.first { it.tab == DiscoverTab.ForYou && it.content is DiscoverContent.Ready && DiscoverTab.NewForYou !in it.tabs }
        assertEquals(listOf(DiscoverTab.ForYou, DiscoverTab.Popular), after.tabs)
        assertEquals(listOf("Home bakery", "Gediminas Tower", "Cat Cafe", "Bernardine Garden"), (after.content as DiscoverContent.Ready).items.map { it.place.name })
    }

    @Test
    fun emptyHistoryAsksForWalksFirst() = runTest {
        val vm = viewModel(FakeHabitualSource(emptyMap(), emptyList()))
        assertEquals(DiscoverContent.NoHistory, vm.state.first { it.content != DiscoverContent.Loading }.content)
    }

    @Test
    fun networkFailureShowsRetryableState() = runTest {
        places.result = networkDown
        val vm = viewModel()
        val failed = vm.state.first { it.content is DiscoverContent.Failed }.content as DiscoverContent.Failed
        assertEquals("No connection to the server. Check the internet and try again.", failed.message)
        places.result = Outcome.Success(emptyList())
        vm.load()
        assertEquals(0, vm.ready().total)
    }

    @Test
    fun emptyResultCanLookFurther() = runTest {
        places.result = Outcome.Success(listOf(place(4, "Hill Gallery", "art_gallery", 700.0)))
        val vm = viewModel()
        val near = vm.ready()
        assertEquals(0, near.total)
        assertEquals(500.0, near.radiusMetres, 0.0)
        vm.widen()
        val wider = vm.state.first { (it.content as? DiscoverContent.Ready)?.radiusMetres == 1000.0 }.content as DiscoverContent.Ready
        assertEquals(listOf("Hill Gallery"), wider.items.map { it.place.name })
        assertEquals(61, places.requestedCells.size)
    }

    @Test
    fun theDefaultListWorksWithoutHistory() = runTest {
        val vm = viewModel(FakeHabitualSource(emptyMap(), emptyList()), DiscoverTab.ForYou)

        val state = vm.state.first { it.content is DiscoverContent.Ready }
        assertEquals(listOf(DiscoverTab.ForYou, DiscoverTab.Popular), state.tabs)
        assertEquals(listOf("Home bakery", "Cat Cafe", "Bernardine Garden"), (state.content as DiscoverContent.Ready).items.map { it.place.name })
    }

    @Test
    fun popularKeepsTheMostReviewedFirst() = runTest {
        places.famous = Outcome.Success(
            listOf(
                PopularPlace("Q1", "Quiet chapel", "museum", home.lat, home.lon, 12, null, "https://www.openstreetmap.org/node/1", "Vilnius"),
                PopularPlace("Q2", "Gediminas Tower", "museum", home.lat, home.lon, 4812, null, "https://www.openstreetmap.org/node/2", "Vilnius"),
            ),
        )
        val vm = viewModel(tab = DiscoverTab.Popular)

        val state = vm.state.first { it.tab == DiscoverTab.Popular && it.content is DiscoverContent.Ready }
        assertEquals(listOf("Gediminas Tower", "Quiet chapel"), (state.content as DiscoverContent.Ready).items.map { it.place.name })
        assertEquals("Vilnius", state.city)
        assertEquals(DiscoverTab.entries.toList(), state.tabs)
    }

    @Test
    fun popularAsksAgainWhileTheServerIsStillLooking() = runTest {
        places.stillLooking = 2
        places.famous = Outcome.Success(listOf(PopularPlace("Q2", "Gediminas Tower", "museum", home.lat, home.lon, 48, null, "https://www.openstreetmap.org/node/2", "Vilnius")))
        val vm = viewModel(tab = DiscoverTab.Popular)

        assertEquals(DiscoverContent.LoadingArea, vm.state.first { it.content == DiscoverContent.LoadingArea }.content)
        assertEquals(listOf("Gediminas Tower"), vm.ready().items.map { it.place.name })
        assertEquals(3, places.popularAsked)
    }

    @Test
    fun popularGivesUpWhenTheServerKeepsLooking() = runTest {
        places.stillLooking = Int.MAX_VALUE
        val vm = viewModel(tab = DiscoverTab.Popular)

        assertTrue((vm.state.first { it.content is DiscoverContent.Failed }.content as DiscoverContent.Failed).message.contains("longer than usual"))
        assertEquals(24, places.popularAsked)
    }

    @Test
    fun popularCanBeRetriedAfterAFailure() = runTest {
        places.famous = Outcome.Failure(AppError.Server(null, "Wikidata did not answer."))
        val vm = viewModel(tab = DiscoverTab.Popular)
        vm.state.first { it.content is DiscoverContent.Failed }

        places.famous = Outcome.Success(listOf(PopularPlace("Q2", "Gediminas Tower", "museum", home.lat, home.lon, 48, null, "https://www.openstreetmap.org/node/2", "Vilnius")))
        vm.retry()

        assertEquals(listOf("Gediminas Tower"), vm.ready().items.map { it.place.name })
    }

    @Test
    fun openingAPopularPlaceIsRecordedForThatTab() = runTest {
        places.famous = Outcome.Success(listOf(PopularPlace("Q2", "Gediminas Tower", "museum", home.lat, home.lon, 4812, null, "https://www.openstreetmap.org/node/2", "Vilnius")))
        val vm = viewModel(tab = DiscoverTab.Popular)

        vm.go(vm.ready().items.single())
        vm.routed()

        assertEquals(listOf("opened", "accepted"), api.feedback.map { it.action })
        assertEquals(setOf("popular_place"), api.feedback.map { it.recommendationType }.toSet())
    }

    @Test
    fun newWalksBringPlacesNearThemIntoTheDefaultList() = runTest {
        val history = FakeHabitualSource(emptyMap(), listOf(home))
        val vm = viewModel(history, DiscoverTab.ForYou)
        assertEquals(setOf(Hook.Nearby), vm.ready().items.map { it.hook }.toSet())

        history.visited = mapOf(homeCell to 4)
        dataVersion.value++

        val after = vm.state.first { state -> (state.content as? DiscoverContent.Ready)?.items?.any { it.hook == Hook.OnYourWay || it.hook == Hook.AroundTheCorner } == true }
        assertEquals(listOf("Cat Cafe", "Bernardine Garden"), (after.content as DiscoverContent.Ready).items.map { it.place.name })
    }

    @Test
    fun everyPlaceInTheDefaultListKeepsItsStudyType() = runTest {
        places.famous = Outcome.Success(listOf(PopularPlace("Q2", "Gediminas Tower", "museum", home.lat + 0.001, home.lon, 48, null, "https://www.openstreetmap.org/node/2", "Vilnius")))
        val vm = viewModel(tab = DiscoverTab.ForYou)
        val items = vm.ready().items

        assertEquals(listOf("Cat Cafe", "Gediminas Tower", "Bernardine Garden"), items.map { it.place.name })
        items.forEach(vm::go)
        assertEquals(listOf("nearby_new_place", "popular_place", "nearby_new_place"), api.feedback.map { it.recommendationType })
    }

    @Test
    fun theDefaultListSurvivesFailedPopularPlaces() = runTest {
        places.famous = Outcome.Failure(AppError.Server(null, "Wikidata did not answer."))
        assertEquals(listOf("Cat Cafe", "Bernardine Garden"), viewModel(tab = DiscoverTab.ForYou).ready().items.map { it.place.name })
    }

    @Test
    fun theFilterStartsWithTheChosenInterests() = runTest {
        val vm = DiscoverViewModel(
            FakeHabitualSource(mapOf(homeCell to 4), listOf(home)),
            places,
            FakeHiddenPlaceDao(),
            FeedbackRepository(outbox, api, SafeApiCall(NetworkModule.json), consent = { consent }),
            CandidateCells(h3, 9),
            RecommendationEngine(),
            ErrorReporter(log = { _, _ -> }),
            position = { home },
            interests = MutableStateFlow(setOf(Interest.Parks)),
        ).apply { onTab(DiscoverTab.NewForYou) }

        assertEquals(setOf(CategoryGroup.Nature), vm.state.first { it.content is DiscoverContent.Ready }.groups)
        assertEquals(listOf("Bernardine Garden"), vm.ready().items.map { it.place.name })
    }

    @Test
    fun crashWhileLoadingPlacesShowsAnErrorInsteadOfClosingTheApp() = runTest {
        places.crash = IllegalStateException("database is locked")
        val content = viewModel().state.first { it.content is DiscoverContent.Failed }.content
        assertEquals(DiscoverContent.Failed("Something went wrong. Try again."), content)
    }
}

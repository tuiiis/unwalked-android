package lt.unwalked.feature.privacy

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.uber.h3core.H3Core
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.ErrorReporter
import lt.unwalked.core.error.Outcome
import lt.unwalked.data.history.HistoryRepository
import lt.unwalked.data.history.SampleWalks
import lt.unwalked.data.local.PointEntity
import lt.unwalked.data.local.UnwalkedDatabase
import lt.unwalked.data.route.RouteRepository
import lt.unwalked.data.route.RoutedPath
import lt.unwalked.data.settings.Preferences
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.stats.StatsCalculator
import lt.unwalked.domain.tracking.Fix
import lt.unwalked.feature.map.MapViewModel
import lt.unwalked.testing.FakeAuthRepository
import lt.unwalked.testing.MainDispatcherRule
import lt.unwalked.tracking.GapReason
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DeleteHistoryTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = Room.inMemoryDatabaseBuilder(context, UnwalkedDatabase::class.java).allowMainThreadQueries().build()

    @After
    fun close() = database.close()

    @Test
    fun deletingHistoryDiscardsTheRecordingAndRestartsOnceEverythingIsGone() = runBlocking {
        val events = mutableListOf<String>()
        val restarted = CompletableDeferred<Int>()
        val preferences = Preferences(context).apply { setRecording(true) }
        val dao = database.tracks()
        dao.insertPoint(PointEntity(time = 1, lat = 54.68, lon = 25.28, accuracy = 5f, source = "live"))
        val vm = PrivacyViewModel(
            preferences,
            HistoryRepository(context, dao, H3Core.newInstance()),
            FakeAuthRepository(),
            database.feedbackOutbox(),
            database.hiddenPlaces(),
            ErrorReporter(),
            { events += "recording saved" },
            SampleWalks(routes),
            forgetAreas = { events += "caches forgotten" },
            discardRecording = { events += "recording discarded" },
            restart = {
                events += "restarted"
                restarted.complete(0)
            },
        )

        vm.deleteAll()
        withTimeout(5_000) { restarted.await() }

        assertEquals(listOf("recording discarded", "caches forgotten", "restarted"), events)
        assertEquals(0, dao.pointCount())
        assertFalse(preferences.recording.value)
    }

    @Test
    fun theTrailDisappearsFromTheMapWhenHistoryIsDeleted() = runBlocking {
        val dao = database.tracks()
        val history = HistoryRepository(context, dao, H3Core.newInstance())
        val start = System.currentTimeMillis() - 600_000
        history.importSample(List(20) { Fix(start + it * 15_000L, 54.68 + it * 0.0002, 25.28, 5f) })
        val vm = MapViewModel(history, Preferences(context), MutableStateFlow(null), { GapReason.Unknown }, StatsCalculator(childrenPerArea = 343), routes, ErrorReporter())
        val watching = launch(Dispatchers.Default) { vm.state.collect {} }
        withTimeout(5_000) { vm.state.first { it.streaks.isNotEmpty() } }

        history.deleteAll()

        val cleared = withTimeoutOrNull(5_000) { vm.state.first { !it.hasHistory && it.streaks.isEmpty() } }
        watching.cancel()
        assertNotNull(cleared)
    }

    private val routes = object : RouteRepository {
        override suspend fun walking(waypoints: List<LatLon>): Outcome<RoutedPath> = Outcome.Failure(AppError.NotFound("none"))
    }
}

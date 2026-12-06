package lt.unwalked.feature.privacy

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.uber.h3core.H3Core
import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.ErrorReporter
import lt.unwalked.core.error.Outcome
import lt.unwalked.data.history.HistoryRepository
import lt.unwalked.data.history.SampleWalks
import lt.unwalked.data.local.UnwalkedDatabase
import lt.unwalked.data.route.RouteRepository
import lt.unwalked.data.route.RoutedPath
import lt.unwalked.data.settings.Preferences
import lt.unwalked.domain.route.LatLon
import lt.unwalked.testing.FakeAuthRepository
import lt.unwalked.testing.MainDispatcherRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SignOutTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = Room.inMemoryDatabaseBuilder(context, UnwalkedDatabase::class.java).allowMainThreadQueries().build()

    @After
    fun close() = database.close()

    private val events = mutableListOf<String>()
    private val preferences = Preferences(context).apply { setRecording(true) }
    private val routes = object : RouteRepository {
        override suspend fun walking(waypoints: List<LatLon>): Outcome<RoutedPath> = Outcome.Failure(AppError.NotFound("none"))
    }

    private fun viewModel() =
        PrivacyViewModel(
            preferences,
            HistoryRepository(context, database.tracks(), H3Core.newInstance()),
            FakeAuthRepository(),
            database.feedbackOutbox(),
            database.hiddenPlaces(),
            ErrorReporter(),
            { events += "recording stopped" },
            SampleWalks(routes),
            endWalk = { events += "walk ended" },
        )

    @Test
    fun signingOutStopsRecordingAndEndsTheWalk() {
        viewModel().signOut()

        assertEquals(listOf("recording stopped", "walk ended"), events)
        assertFalse(preferences.recording.value)
    }

    @Test
    fun recordingCanBeStoppedWithoutSigningOut() {
        viewModel().stopRecordingWalks()

        assertEquals(listOf("recording stopped"), events)
        assertFalse(preferences.recording.value)
    }
}

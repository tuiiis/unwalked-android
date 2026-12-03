package lt.ehu.unwalked.feature.privacy

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.uber.h3core.H3Core
import lt.ehu.unwalked.core.error.AppError
import lt.ehu.unwalked.core.error.ErrorReporter
import lt.ehu.unwalked.core.error.Outcome
import lt.ehu.unwalked.data.history.HistoryRepository
import lt.ehu.unwalked.data.history.SampleWalks
import lt.ehu.unwalked.data.local.UnwalkedDatabase
import lt.ehu.unwalked.data.route.RouteRepository
import lt.ehu.unwalked.data.route.RoutedPath
import lt.ehu.unwalked.data.settings.Preferences
import lt.ehu.unwalked.domain.route.LatLon
import lt.ehu.unwalked.testing.FakeAuthRepository
import lt.ehu.unwalked.testing.MainDispatcherRule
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

    @Test
    fun signingOutStopsRecordingAndEndsTheWalk() {
        val events = mutableListOf<String>()
        val preferences = Preferences(context).apply { setRecording(true) }
        val routes = object : RouteRepository {
            override suspend fun walking(waypoints: List<LatLon>): Outcome<RoutedPath> = Outcome.Failure(AppError.NotFound("none"))
        }
        val vm = PrivacyViewModel(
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

        vm.signOut()

        assertEquals(listOf("recording stopped", "walk ended"), events)
        assertFalse(preferences.recording.value)
    }
}

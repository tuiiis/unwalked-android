package lt.ehu.unwalked.feature.privacy

import android.app.Application
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.uber.h3core.H3Core
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import lt.ehu.unwalked.core.error.ErrorReporter
import lt.ehu.unwalked.core.error.Outcome
import lt.ehu.unwalked.core.network.NetworkModule
import lt.ehu.unwalked.core.network.SafeApiCall
import lt.ehu.unwalked.data.history.HistoryRepository
import lt.ehu.unwalked.data.history.SampleWalks
import lt.ehu.unwalked.data.local.HiddenPlaceEntity
import lt.ehu.unwalked.data.local.PointEntity
import lt.ehu.unwalked.data.local.UnwalkedDatabase
import lt.ehu.unwalked.data.route.RemoteRouteRepository
import lt.ehu.unwalked.data.settings.Preferences
import lt.ehu.unwalked.data.settings.Retention
import lt.ehu.unwalked.testing.FakeApi
import lt.ehu.unwalked.testing.FakeAuthRepository
import lt.ehu.unwalked.testing.FakeHiddenPlaceDao
import lt.ehu.unwalked.testing.FakeOutboxDao
import lt.ehu.unwalked.testing.MainDispatcherRule
import lt.ehu.unwalked.testing.networkDown
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DeleteAccountTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = Room.inMemoryDatabaseBuilder(context, UnwalkedDatabase::class.java).allowMainThreadQueries().build()
    private val preferences = Preferences(context)
    private val hidden = FakeHiddenPlaceDao()
    private var stopped = 0
    private var forgotten = 0

    @After
    fun close() = database.close()

    private fun viewModel(auth: FakeAuthRepository, forget: suspend () -> Unit = { forgotten++ }) = PrivacyViewModel(
        preferences,
        HistoryRepository(context, database.tracks(), H3Core.newInstance()) { block -> database.withTransaction { block() } },
        auth,
        FakeOutboxDao(),
        hidden,
        ErrorReporter(log = { _, _ -> }),
        stopRecording = { stopped++ },
        sample = SampleWalks(RemoteRouteRepository(FakeApi(), SafeApiCall(NetworkModule.json))),
        forgetAreas = forget,
    )

    private fun fill() = runBlocking {
        database.tracks().insertPoint(PointEntity(time = 1L, lat = 54.68, lon = 25.27, accuracy = 5f, source = "live"))
        hidden.hide(HiddenPlaceEntity(7L, Long.MAX_VALUE))
        preferences.setRecording(true)
        preferences.setStudyConsent(true)
        preferences.setRetention(Retention.entries.last())
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition() && System.currentTimeMillis() < deadline) Thread.sleep(10)
        assertTrue(condition())
    }

    @Test
    fun erasesThePhoneAndSignsOut() {
        fill()
        val auth = FakeAuthRepository()

        viewModel(auth).deleteAccount()

        waitUntil { auth.signOuts == 1 }
        assertEquals(1, auth.deletions)
        assertEquals(1, stopped)
        assertEquals(1, forgotten)
        runBlocking {
            assertEquals(0, database.tracks().pointCount())
            assertEquals(emptyList<Long>(), hidden.hiddenIds(0L).first())
        }
        val reopened = Preferences(context)
        listOf(preferences, reopened).forEach {
            assertFalse(it.recording.value)
            assertFalse(it.studyConsent.value)
            assertEquals(Retention.Forever, it.retention.value)
        }
    }

    @Test
    fun nothingChangesWhenTheServerCannotBeReached() {
        fill()
        val auth = FakeAuthRepository(result = networkDown)

        viewModel(auth).deleteAccount()

        waitUntil { auth.deletions == 1 }
        assertEquals(0, auth.signOuts)
        assertEquals(0, stopped)
        assertTrue(preferences.recording.value)
        assertEquals(1, runBlocking { database.tracks().pointCount() })
    }

    @Test
    fun signsOutEvenIfThePhoneCannotBeErased() {
        fill()
        val auth = FakeAuthRepository(result = Outcome.Success(Unit))

        viewModel(auth, forget = { error("disk is full") }).deleteAccount()

        waitUntil { auth.signOuts == 1 }
    }
}

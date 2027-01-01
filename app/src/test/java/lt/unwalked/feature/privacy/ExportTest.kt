package lt.unwalked.feature.privacy

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.uber.h3core.H3Core
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import lt.unwalked.core.error.ErrorReporter
import lt.unwalked.core.network.NetworkModule
import lt.unwalked.core.network.SafeApiCall
import lt.unwalked.data.history.HistoryRepository
import lt.unwalked.data.history.SampleWalks
import lt.unwalked.data.local.GuessedVisitEntity
import lt.unwalked.data.local.HiddenPlaceEntity
import lt.unwalked.data.local.NoveltyColumns
import lt.unwalked.data.local.PendingVisitEntity
import lt.unwalked.data.local.PointEntity
import lt.unwalked.data.local.UnwalkedDatabase
import lt.unwalked.data.route.RemoteRouteRepository
import lt.unwalked.data.settings.Preferences
import lt.unwalked.data.settings.Retention
import lt.unwalked.data.settings.ThemeMode
import lt.unwalked.data.share.SharedLink
import lt.unwalked.domain.recommendation.Interest
import lt.unwalked.testing.FakeApi
import lt.unwalked.testing.FakeAuthRepository
import lt.unwalked.testing.MainDispatcherRule
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ExportTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = Room.inMemoryDatabaseBuilder(context, UnwalkedDatabase::class.java).allowMainThreadQueries().build()
    private val preferences = Preferences(context)

    @After
    fun close() = database.close()

    private fun export(): JSONObject = runBlocking {
        val saved = CompletableDeferred<String>()
        val output = object : ByteArrayOutputStream() {
            override fun close() {
                saved.complete(toString(Charsets.UTF_8.name()))
            }
        }
        PrivacyViewModel(
            preferences,
            HistoryRepository(context, database.tracks(), H3Core.newInstance()),
            FakeAuthRepository(),
            database.feedbackOutbox(),
            database.hiddenPlaces(),
            ErrorReporter(log = { _, _ -> }),
            {},
            SampleWalks(RemoteRouteRepository(FakeApi(), SafeApiCall(NetworkModule.json))),
            theme = { ThemeMode.Light },
        ).export(output)
        JSONObject(withTimeout(5_000) { saved.await() })
    }

    @Test
    fun theFileHoldsTheHistoryAndTheDataOfTheApp() {
        preferences.setRetention(Retention.Year)
        preferences.setInterests(setOf(Interest.Parks, Interest.Food))
        preferences.addSharedLink(SharedLink("link", "Past month: ~20 km of new streets", "2027-01-02"))
        runBlocking {
            database.tracks().insertPoint(PointEntity(time = 1L, lat = 54.68, lon = 25.27, accuracy = 5f, source = "live"))
            database.hiddenPlaces().hide(HiddenPlaceEntity(7L, 99L))
            database.feedbackOutbox().awaitVisit(PendingVisitEntity(8L, "place", "cafe", 54.6, 25.2, 5L, NoveltyColumns(), "Vero Cafe"))
            database.feedbackOutbox().guessed(GuessedVisitEntity(9L, "Lokys", "place", "restaurant", 6L, NoveltyColumns(), "confirmed", 4))
        }

        val file = export()
        val app = file.getJSONObject("app")
        val settings = app.getJSONObject("settings")

        assertEquals(1, file.getJSONArray("points").length())
        assertEquals("Light", settings.getString("theme"))
        assertEquals("Year", settings.getString("keepHistory"))
        assertEquals("""["Food","Parks"]""", settings.getJSONArray("interests").toString())
        assertEquals(7L, app.getJSONArray("hiddenPlaces").getJSONObject(0).getLong("placeId"))
        assertEquals("link", app.getJSONArray("sharedLinks").getJSONObject(0).getString("id"))
        assertEquals("Vero Cafe", app.getJSONArray("openedPlaces").getJSONObject(0).getString("name"))
        assertEquals(4, app.getJSONArray("suggestedPlacesVisited").getJSONObject(0).getInt("rating"))
    }

    @Test
    fun anEmptyAppStillExports() {
        val app = export().getJSONObject("app")

        assertTrue(app.has("settings"))
        assertEquals(0, app.getJSONArray("sharedLinks").length())
    }
}

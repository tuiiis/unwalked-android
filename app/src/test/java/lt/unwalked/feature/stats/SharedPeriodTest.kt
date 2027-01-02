package lt.unwalked.feature.stats

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.uber.h3core.H3Core
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.ErrorReporter
import lt.unwalked.core.error.Outcome
import lt.unwalked.data.history.HistoryRepository
import lt.unwalked.data.local.UnwalkedDatabase
import lt.unwalked.data.route.RouteRepository
import lt.unwalked.data.route.RoutedPath
import lt.unwalked.data.settings.Preferences
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.stats.Period
import lt.unwalked.domain.stats.StatsCalculator
import lt.unwalked.feature.map.MapViewModel
import lt.unwalked.testing.MainDispatcherRule
import lt.unwalked.tracking.GapReason
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SharedPeriodTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = Room.inMemoryDatabaseBuilder(context, UnwalkedDatabase::class.java).allowMainThreadQueries().build()
    private val history = HistoryRepository(context, database.tracks(), H3Core.newInstance())
    private val calculator = StatsCalculator(childrenPerArea = 343)

    @After
    fun close() = database.close()

    @Test
    fun mapAndStatsShowTheSamePeriod() = runBlocking {
        val preferences = Preferences(context)
        val map = MapViewModel(history, preferences, MutableStateFlow(null), { GapReason.Unknown }, calculator, routes, ErrorReporter())
        val stats = StatsViewModel(history, calculator, preferences)
        val watching = launch(Dispatchers.Default) {
            launch { map.state.collect {} }
            stats.state.collect {}
        }

        map.selectPeriod(Period.Quarter)
        withTimeout(5_000) { stats.state.first { !it.loading && it.period == Period.Quarter } }
        stats.select(Period.Month)
        withTimeout(5_000) { map.state.first { !it.loading && it.period == Period.Month } }

        watching.cancel()
    }

    @Test
    fun theChosenPeriodIsRememberedAndYearComesFirst() {
        assertEquals(Period.Year, Preferences(context).period.value)

        Preferences(context).setPeriod(Period.AllTime)

        assertEquals(Period.AllTime, Preferences(context).period.value)
    }

    private val routes = object : RouteRepository {
        override suspend fun walking(waypoints: List<LatLon>): Outcome<RoutedPath> = Outcome.Failure(AppError.NotFound("none"))
    }
}

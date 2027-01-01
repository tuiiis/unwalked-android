package lt.unwalked.feature.stats

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.uber.h3core.H3Core
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import lt.unwalked.data.history.HistoryRepository
import lt.unwalked.data.local.PointEntity
import lt.unwalked.data.local.UnwalkedDatabase
import lt.unwalked.domain.stats.StatsCalculator
import lt.unwalked.domain.stats.WalkFilter
import lt.unwalked.testing.MainDispatcherRule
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
class WalksViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val zone = ZoneId.of("Europe/Vilnius")
    private val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnwalkedDatabase::class.java).allowMainThreadQueries().build()
    private val history = HistoryRepository(ApplicationProvider.getApplicationContext(), database.tracks(), H3Core.newInstance())
    private val calculator = StatsCalculator(childrenPerArea = 343, zone = zone)

    @After
    fun close() = database.close()

    private fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private suspend fun move(start: Long, fromLat: Double, metresPerStep: Double, steps: Int = 60): Double {
        repeat(steps) { step -> database.tracks().insertPoint(PointEntity(time = start + step * 15_000L, lat = fromLat + step * metresPerStep / METRES_PER_DEGREE, lon = 25.28, accuracy = 10f, source = "live")) }
        return fromLat + steps * metresPerStep / METRES_PER_DEGREE
    }

    private fun check(filter: WalkFilter, block: suspend (WalksViewModel, WalksUiState) -> Unit) = runBlocking {
        val vm = WalksViewModel(history, calculator, filter, zone)
        val watching = launch { vm.state.collect {} }
        block(vm, withTimeout(5_000) { vm.state.first { !it.loading } })
        watching.cancel()
    }

    @Test
    fun aDayShowsItsWalksNewestFirstAndOneCanBeChosen() = runBlocking {
        move(at(2, 9), 54.68, 20.0)
        move(at(3, 9), 54.75, 20.0)
        move(at(9, 18), 54.68, 20.0)

        check(WalkFilter(0, Long.MAX_VALUE, weekday = DayOfWeek.WEDNESDAY)) { vm, all ->
            assertEquals(listOf(at(9, 18), at(2, 9)), all.walks.map { it.start })
            assertTrue(all.streaks.isNotEmpty() && all.streaks.flatMap { it.points }.all { it.lat < 54.70 })
            assertTrue(all.streaks.any { it.passes > 1 })

            vm.choose(all.walks.last())
            val one = withTimeout(5_000) { vm.state.first { it.chosen != null } }
            assertEquals(2, one.walks.size)
            assertTrue(one.streaks.all { it.startedAt in at(2, 9)..at(2, 10) && it.passes > 1 })

            vm.choose(null)
            assertEquals(all.streaks, withTimeout(5_000) { vm.state.first { it.chosen == null } }.streaks)
        }
    }

    @Test
    fun aRideBetweenTwoWalksIsNotDrawn() = runBlocking {
        val stop = move(at(2, 9), 54.68, 20.0)
        val exit = move(at(2, 9) + 60 * 15_000L, stop, 150.0)
        move(at(2, 9) + 120 * 15_000L, exit, 20.0)

        check(WalkFilter(0, Long.MAX_VALUE, hours = 6..11)) { _, state ->
            assertEquals(2, state.walks.size)
            assertTrue(state.streaks.flatMap { it.points }.none { it.lat in (stop + MARGIN)..(exit - MARGIN) })
        }
    }

    @Test
    fun theLongestWalkOpensAlone() = runBlocking {
        move(at(2, 9), 54.68, 20.0)
        move(at(2, 14), 54.75, 20.0, steps = 100)
        val longest = calculator.walks(history.pointsSince(0)).maxBy { it.kilometres }

        check(WalkFilter(longest.start, longest.end)) { _, state -> assertEquals(listOf(longest), state.walks) }
    }

    private companion object {
        const val METRES_PER_DEGREE = 111_320.0
        const val MARGIN = 0.002
    }
}

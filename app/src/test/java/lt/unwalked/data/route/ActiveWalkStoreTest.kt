package lt.unwalked.data.route

import java.io.File
import lt.unwalked.domain.recommendation.PlaceCandidate
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.route.RouteShape
import lt.unwalked.domain.route.WalkRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ActiveWalkStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "walk.json") }
    private var time = 1_000L
    private val walk = WalkRoute(listOf(LatLon(54.68, 25.27), LatLon(54.69, 25.28)), 3_300.0, 41, RouteShape.Loop, 11, 1, 15, listOf(PlaceCandidate(7, "Park", "park", 54.685, 25.275, 42)), listOf(PlaceCandidate(7, "Park", "park", 54.685, 25.275, 42)), 1)

    private fun store() = ActiveWalkStore(file) { time }

    @Test
    fun walkComesBackAfterTheProcessIsKilled() {
        store().save(walk)
        assertEquals(walk, store().load())
    }

    @Test
    fun endedWalkStaysEnded() {
        store().save(walk)
        store().save(null)
        assertNull(store().load())
    }

    @Test
    fun walkFromYesterdayIsForgotten() {
        store().save(walk)
        time += 13 * 60 * 60_000L
        assertNull(store().load())
    }

    @Test
    fun brokenFileIsIgnored() {
        file.writeText("{")
        assertNull(store().load())
    }
}

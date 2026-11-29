package lt.ehu.unwalked.domain.recommendation

import com.uber.h3core.H3Core
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CandidateCellsTest {
    private val h3 = H3Core.newInstance()

    @Test
    fun includesParentsFirstThenTheirNeighbours() {
        val visited = h3.latLngToCell(54.6872, 25.2797, 11)
        val cells = CandidateCells(h3, 9).around(mapOf(visited to 3))
        assertEquals(h3.h3ToString(h3.cellToParent(visited, 9)), cells.first())
        assertEquals(7, cells.size)
        assertTrue(cells.all { h3.getResolution(it) == 9 })
    }

    @Test
    fun capsTheNumberOfCells() {
        val visited = h3.gridDisk(h3.latLngToCell(54.6872, 25.2797, 9), 15).associate { h3.cellToCenterChild(it, 11) to 1 }
        assertEquals(50, CandidateCells(h3, 9, maxCells = 50).around(visited).size)
    }

    @Test
    fun keepsOnlyTheCityYouAreIn() {
        val vilnius = h3.latLngToCell(54.6872, 25.2797, 11)
        val kaunas = h3.latLngToCell(54.8985, 23.9036, 11)
        val cells = CandidateCells(h3, 9).around(mapOf(vilnius to 1, kaunas to 50), near = HabitualPoint(54.69, 25.28))
        assertTrue(cells.contains(h3.h3ToString(h3.cellToParent(vilnius, 9))))
        assertTrue(cells.none { it == h3.h3ToString(h3.cellToParent(kaunas, 9)) })
    }

    @Test
    fun keepsEverythingWhenNothingIsNearby() {
        val vilnius = h3.latLngToCell(54.6872, 25.2797, 11)
        val cells = CandidateCells(h3, 9).around(mapOf(vilnius to 1), near = HabitualPoint(52.52, 13.40))
        assertEquals(h3.h3ToString(h3.cellToParent(vilnius, 9)), cells.first())
    }

    @Test
    fun emptyHistoryGivesNoCells() {
        assertEquals(emptyList<String>(), CandidateCells(h3, 9).around(emptyMap()))
    }

    @Test
    fun ringsFollowTheCellSize() {
        val visited = mapOf(h3.latLngToCell(54.6872, 25.2797, 11) to 1)
        assertEquals(19, CandidateCells(h3, 9).around(visited, 500.0).size)
        assertEquals(91, CandidateCells(h3, 10).around(visited, 500.0).size)
    }

    @Test
    fun skipsCellsWhoseStreetsAreAllWalked() {
        val home = h3.cellToParent(h3.latLngToCell(54.6872, 25.2797, 11), 10)
        val walked = h3.cellToChildren(home, 11).toSet()
        val cells = CandidateCells(h3, 10).around(walked.associateWith { 5 }, walked = walked)
        assertEquals(6, cells.size)
        assertTrue(h3.h3ToString(home) !in cells)
    }

    @Test
    fun keepsPartlyWalkedCells() {
        val home = h3.cellToParent(h3.latLngToCell(54.6872, 25.2797, 11), 10)
        val walked = h3.cellToChildren(home, 11).drop(1).toSet()
        val cells = CandidateCells(h3, 10).around(walked.associateWith { 5 }, walked = walked)
        assertEquals(h3.h3ToString(home), cells.first())
    }
}

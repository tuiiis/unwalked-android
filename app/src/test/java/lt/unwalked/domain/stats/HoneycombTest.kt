package lt.unwalked.domain.stats

import lt.unwalked.data.history.Cells
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HoneycombTest {
    private val h3 = Cells.h3

    private fun visit(lat: Double, lon: Double, passes: Int = 1): CellVisit {
        val cell = h3.latLngToCell(lat, lon, Cells.RESOLUTION)
        return CellVisit(cell, h3.cellToParent(cell, Cells.AREA_RESOLUTION), 0, 0, passes)
    }

    @Test
    fun nothingIsDrawnWithoutWalks() {
        assertNull(Honeycomb.of(h3, emptyList()))
    }

    @Test
    fun walkedCellsAreFilledByPassesAndTheRestStayEmpty() {
        val comb = Honeycomb.of(h3, listOf(visit(54.6858, 25.2877, 40), visit(54.6950, 25.2700)))!!

        assertEquals(listOf(0f, 1f), comb.walked.map { it.weight }.sorted())
        assertTrue(comb.empty.size > 100)
        assertTrue(comb.walked.none { it.outline in comb.empty })
    }

    @Test
    fun emptyCellsReachBeyondTheWalkedOnesOnEverySide() {
        val comb = Honeycomb.of(h3, listOf(visit(54.67, 25.25), visit(54.70, 25.30)))!!
        val walked = comb.walked.flatMap { it.outline }
        val empty = comb.empty.flatten()

        assertTrue(empty.minOf { it.lat } < walked.minOf { it.lat } && empty.maxOf { it.lat } > walked.maxOf { it.lat })
        assertTrue(empty.minOf { it.lon } < walked.minOf { it.lon } && empty.maxOf { it.lon } > walked.maxOf { it.lon })
    }

    @Test
    fun aWideAreaUsesLargerCellsSoTheirNumberStaysSmall() {
        val town = Honeycomb.of(h3, listOf(visit(54.67, 25.25), visit(54.70, 25.30)))!!
        val region = Honeycomb.of(h3, listOf(visit(54.60, 25.15), visit(54.78, 25.42)))!!

        fun height(comb: Honeycomb) = comb.walked.first().outline.let { points -> points.maxOf { it.lat } - points.minOf { it.lat } }
        assertTrue(height(region) > height(town) * 2)
        assertTrue(region.empty.size in 100..3_500)
        assertTrue(town.empty.size in 100..3_500)
    }
}

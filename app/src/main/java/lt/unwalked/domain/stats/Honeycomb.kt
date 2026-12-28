package lt.unwalked.domain.stats

import com.uber.h3core.AreaUnit
import com.uber.h3core.H3Core
import com.uber.h3core.util.LatLng
import kotlin.math.cos
import kotlin.math.ln
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.tracking.GeoMath

data class Hex(val outline: List<LatLon>, val weight: Float)

data class Honeycomb(val walked: List<Hex>, val empty: List<List<LatLon>>) {
    companion object {
        private const val FINEST = 10
        private const val COARSEST = 8
        private const val MAX_CELLS = 3_000
        private const val MARGIN = 1.25
        private const val MIN_SIDE_METRES = 1_200.0

        fun of(h3: H3Core, cells: List<CellVisit>): Honeycomb? {
            if (cells.isEmpty()) return null
            val centres = cells.map { h3.cellToLatLng(it.cell) }
            val south = centres.minOf { it.lat }
            val north = centres.maxOf { it.lat }
            val west = centres.minOf { it.lng }
            val east = centres.maxOf { it.lng }
            val lat = (south + north) / 2
            val lon = (west + east) / 2
            val side = maxOf(GeoMath.distanceMeters(south, lon, north, lon), GeoMath.distanceMeters(lat, west, lat, east)) * MARGIN + MIN_SIDE_METRES
            val resolution = (FINEST downTo COARSEST).firstOrNull { side * side / h3.getHexagonAreaAvg(it, AreaUnit.m2) <= MAX_CELLS } ?: COARSEST
            val passes = passes(h3, cells, resolution)
            val up = side / 2 / GeoMath.METRES_PER_LAT
            val right = up / cos(Math.toRadians(lat))
            val box = listOf(LatLng(lat - up, lon - right), LatLng(lat - up, lon + right), LatLng(lat + up, lon + right), LatLng(lat + up, lon - right))
            val empty = h3.polygonToCells(box, emptyList(), resolution).filterNot(passes::containsKey)
            return Honeycomb(hexes(h3, passes), empty.map { outline(h3, it) })
        }

        fun hexes(h3: H3Core, cells: List<CellVisit>, resolution: Int): List<Hex> = hexes(h3, passes(h3, cells, resolution))

        fun weight(passes: Int, most: Int): Float = if (most <= 1) 1f else (ln(passes.toDouble()) / ln(most.toDouble())).toFloat().coerceIn(0f, 1f)

        private fun passes(h3: H3Core, cells: List<CellVisit>, resolution: Int): Map<Long, Int> =
            cells.groupingBy { h3.cellToParent(it.cell, resolution) }.fold(0) { passes, visit -> passes + visit.passes }

        private fun hexes(h3: H3Core, passes: Map<Long, Int>): List<Hex> {
            val most = passes.values.maxOrNull() ?: 0
            return passes.map { (cell, count) -> Hex(outline(h3, cell), weight(count, most)) }
        }

        private fun outline(h3: H3Core, cell: Long): List<LatLon> = h3.cellToBoundary(cell).map { LatLon(it.lat, it.lng) }
    }
}

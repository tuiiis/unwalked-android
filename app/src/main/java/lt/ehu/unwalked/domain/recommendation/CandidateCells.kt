package lt.ehu.unwalked.domain.recommendation

import com.uber.h3core.H3Core
import com.uber.h3core.LengthUnit
import kotlin.math.ceil
import lt.ehu.unwalked.domain.tracking.GeoMath

class CandidateCells(private val h3: H3Core, private val queryResolution: Int, private val maxCells: Int = 500) {
    private val ringMetres = h3.getHexagonEdgeLengthAvg(queryResolution, LengthUnit.m) * 1.5

    fun around(visited: Map<Long, Int>, radiusMetres: Double = ringMetres, walked: Set<Long> = emptySet(), near: HabitualPoint? = null): List<String> {
        val rings = ceil(radiusMetres / ringMetres).toInt().coerceAtLeast(1)
        if (visited.isEmpty()) return emptyList()
        val weight = mutableMapOf<Long, Int>()
        inCity(visited, near).forEach { (cell, passes) ->
            val parent = h3.cellToParent(cell, queryResolution)
            weight[parent] = (weight[parent] ?: 0) + passes
        }
        val ordered = weight.entries.sortedByDescending { it.value }.map { it.key }
        val result = LinkedHashSet<Long>()
        ordered.forEach { result += it }
        ordered.forEach { parent -> h3.gridDisk(parent, rings).forEach { result += it } }
        val walkedPerCell = walked.groupingBy { h3.cellToParent(it, queryResolution) }.eachCount()
        val children = walked.firstOrNull()?.let { h3.cellToChildrenSize(h3.cellToParent(it, queryResolution), h3.getResolution(it)) } ?: Long.MAX_VALUE
        return result.asSequence()
            .filter { (walkedPerCell[it] ?: 0) < children }
            .take(maxCells)
            .map { h3.h3ToString(it) }
            .toList()
    }

    fun walked(lat: Double, lon: Double, visited: Set<Long>): Boolean = visited.firstOrNull()?.let { h3.latLngToCell(lat, lon, h3.getResolution(it)) in visited } ?: false

    private fun inCity(visited: Map<Long, Int>, near: HabitualPoint?): Map<Long, Int> {
        if (near == null) return visited
        val close = visited.filterKeys { cell ->
            val centre = h3.cellToLatLng(cell)
            GeoMath.distanceMeters(near.lat, near.lon, centre.lat, centre.lng) <= CITY_METRES
        }
        return close.ifEmpty { visited }
    }

    companion object {
        const val CITY_METRES = 20_000.0
    }
}

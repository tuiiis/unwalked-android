package lt.unwalked.domain.share

import com.uber.h3core.H3Core
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.stats.CellVisit
import lt.unwalked.domain.stats.PeriodRange
import lt.unwalked.domain.stats.PeriodStats

data class ShareCard(
    val title: String,
    val achievement: String,
    val newStreets: Int,
    val newPlaces: Int,
    val walkedKm: Double,
    val hexes: List<List<LatLon>>,
    val home: LatLon?,
)

class ShareCards(private val h3: H3Core) {
    fun card(range: PeriodRange, stats: PeriodStats, local: List<CellVisit>, homeArea: Long?): ShareCard {
        val hexes = local
            .filter { it.lastSeen >= range.start && it.firstSeen <= range.end }
            .map { h3.cellToParent(it.cell, HEX_RESOLUTION) }
            .distinct()
            .map { hex -> h3.cellToBoundary(hex).map { LatLon(it.lat, it.lng) } }
        val home = homeArea?.let { area -> h3.cellToLatLng(area).let { LatLon(it.lat, it.lng) } }
        return ShareCard(range.title, achievement(range.title, stats.newCells), stats.newCells, stats.newPlaces, stats.walkedKm, hexes, home)
    }

    companion object {
        const val HEX_RESOLUTION = 9
        const val MAX_NAME = 80

        fun achievement(title: String, streets: Int): String = "$title: $streets new ${if (streets == 1) "street" else "streets"}".take(MAX_NAME)
    }
}

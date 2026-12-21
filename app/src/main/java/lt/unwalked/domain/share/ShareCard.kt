package lt.unwalked.domain.share

import com.uber.h3core.H3Core
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ln
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.stats.CellVisit
import lt.unwalked.domain.stats.DayBand
import lt.unwalked.domain.stats.FunFact
import lt.unwalked.domain.stats.PeriodRange
import lt.unwalked.domain.stats.PeriodStats
import lt.unwalked.domain.stats.Travel

data class ShareHex(val outline: List<LatLon>, val weight: Float)

data class ShareCountry(val code: String, val name: String)

sealed interface ShareCard {
    val title: String
    val achievement: String

    data class Summary(override val title: String, val area: Area, val highlights: List<ShareCard>) : ShareCard {
        override val achievement get() = named(title, String.format(Locale.US, "%d new %s, %.0f km walked", area.newStreets, plural(area.newStreets, "street"), area.walkedKm))
    }

    data class Area(override val title: String, val newStreets: Int, val newPlaces: Int, val walkedKm: Double, val hexes: List<ShareHex>) : ShareCard {
        override val achievement get() = named(title, "$newStreets new ${plural(newStreets, "street")}")
    }

    data class Explored(override val title: String, val percent: Int, val delta: Int?) : ShareCard {
        override val achievement get() = named(title, "$percent% of my area explored")
    }

    data class Journeys(override val title: String, val cities: List<String>, val countries: List<ShareCountry>, val home: String, val homeShare: Int, val awayDays: Int) : ShareCard {
        override val achievement get() = named(title, if (cities.size == 1) "walking in $home" else "${cities.size} cities, ${countries.size} ${plural(countries.size, "country", "countries")}")
    }

    data class Distance(override val title: String, val kilometres: Double, val landmark: String, val times: Double) : ShareCard {
        override val achievement get() = named(title, String.format(Locale.US, "%.0f km on foot", kilometres))
    }

    data class Adventure(override val title: String, val kilometres: Double, val day: LocalDate, val minutes: Int, val path: List<LatLon>) : ShareCard {
        override val achievement get() = named(title, String.format(Locale.US, "a %.1f km walk", kilometres))
    }

    data class BestDay(override val title: String, val date: LocalDate, val newStreets: Int) : ShareCard {
        override val achievement get() = named(title, "$newStreets new streets on ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}")
    }

    data class Streak(override val title: String, val days: Int) : ShareCard {
        override val achievement get() = named(title, "$days days in a row")
    }

    data class Rhythm(override val title: String, val band: DayBand, val bandShare: Int, val byHour: List<Double>, val day: DayOfWeek?, val dayShare: Int, val byWeekday: List<Double>) : ShareCard {
        override val achievement get() = named(title, band.title)
    }

    data class Pace(override val title: String, val averageKmh: Double, val fastestKmh: Double, val fastestKm: Double) : ShareCard {
        override val achievement get() = named(title, String.format(Locale.US, "%.1f km/h on average", averageKmh))
    }

    companion object {
        const val MAX_NAME = 80

        fun named(title: String, what: String): String = "$title: $what".take(MAX_NAME)

        fun plural(count: Int, one: String, many: String = "${one}s"): String = if (count == 1) one else many
    }
}

class ShareCards(private val h3: H3Core, private val zone: ZoneId = ZoneId.systemDefault()) {
    fun cards(range: PeriodRange, stats: PeriodStats, local: List<CellVisit>): List<ShareCard> {
        val title = range.title
        val facts = stats.facts
        val rhythm = facts.filterIsInstance<FunFact.TimeOfDay>().firstOrNull()?.let { time ->
            val week = facts.filterIsInstance<FunFact.FavouriteDay>().firstOrNull()
            ShareCard.Rhythm(title, time.band, time.share, time.byHour, week?.day, week?.share ?: 0, week?.byWeekday ?: emptyList())
        }
        val area = area(range, stats, local)
        val highlights = listOfNotNull(
            stats.exploredPercent.takeIf { it > 0 }?.let { ShareCard.Explored(title, it, stats.exploredDelta) },
            stats.travel?.let { journeys(title, it) },
            facts.filterIsInstance<FunFact.Distance>().firstOrNull()?.let { ShareCard.Distance(title, it.kilometres, it.landmark.name, it.times) },
            stats.longestWalk?.takeIf { stats.longestPath.size > 1 }?.let { walk ->
                ShareCard.Adventure(title, walk.kilometres, Instant.ofEpochMilli(walk.start).atZone(zone).toLocalDate(), ((walk.end - walk.start) / MINUTE).toInt(), stats.longestPath)
            },
            facts.filterIsInstance<FunFact.BestDay>().firstOrNull()?.let { ShareCard.BestDay(title, it.date, it.newStreets) },
            facts.filterIsInstance<FunFact.Streak>().firstOrNull()?.let { ShareCard.Streak(title, it.days) },
            rhythm,
            facts.filterIsInstance<FunFact.Pace>().firstOrNull()?.let { ShareCard.Pace(title, it.averageKmh, it.fastestKmh, it.fastestKm) },
        )
        if (highlights.isEmpty()) return listOf(area)
        return listOf(ShareCard.Summary(title, area, highlights), area) + highlights
    }

    fun area(range: PeriodRange, stats: PeriodStats, local: List<CellVisit>): ShareCard.Area {
        val visits = local
            .filter { it.lastSeen >= range.start && it.firstSeen <= range.end }
            .groupingBy { h3.cellToParent(it.cell, HEX_RESOLUTION) }
            .fold(0) { passes, visit -> passes + visit.passes }
        val most = visits.values.maxOrNull() ?: 0
        val hexes = visits.map { (hex, passes) -> ShareHex(h3.cellToBoundary(hex).map { LatLon(it.lat, it.lng) }, weight(passes, most)) }
        return ShareCard.Area(range.title, stats.newCells, stats.newPlaces, stats.walkedKm, hexes)
    }

    private fun journeys(title: String, travel: Travel) = ShareCard.Journeys(
        title,
        travel.cities.map { it.city.name },
        travel.countries.map { ShareCountry(it.code, it.name) },
        travel.home.name,
        travel.homeShare,
        travel.awayDays,
    )

    companion object {
        const val HEX_RESOLUTION = 9
        private const val MINUTE = 60_000L

        fun weight(passes: Int, most: Int): Float = if (most <= 1) 1f else (ln(passes.toDouble()) / ln(most.toDouble())).toFloat().coerceIn(0f, 1f)
    }
}

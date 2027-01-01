package lt.unwalked.domain.stats

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

data class WalkFilter(val from: Long, val to: Long, val weekday: DayOfWeek? = null, val hours: IntRange? = null) {
    val single: Boolean get() = weekday == null && hours == null

    fun keeps(walk: Walk, zone: ZoneId): Boolean {
        val start = Instant.ofEpochMilli(walk.start).atZone(zone)
        return walk.kilometres >= FunFacts.MIN_HABIT_KM &&
            (weekday == null || start.dayOfWeek == weekday) &&
            (hours == null || start.hour in hours)
    }

    companion object {
        val dayParts = listOf(0..5, 6..11, 12..17, 18..23)
    }
}

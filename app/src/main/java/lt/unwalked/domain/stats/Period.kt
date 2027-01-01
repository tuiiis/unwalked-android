package lt.unwalked.domain.stats

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

enum class Period { Month, Quarter, Year, AllTime }

data class PeriodRange(val start: Long, val end: Long, val previousStart: Long?, val title: String, val subtitle: String)

object Periods {
    fun range(period: Period, nowMillis: Long, zone: ZoneId, firstDataMillis: Long?): PeriodRange {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return when (period) {
            Period.Month -> lastMonths(1, "Past month", today, nowMillis, zone)

            Period.Quarter -> lastMonths(3, "Past 3 months", today, nowMillis, zone)

            Period.Year -> lastMonths(12, "Past 12 months", today, nowMillis, zone)

            Period.AllTime -> PeriodRange(
                start = 0L,
                end = nowMillis,
                previousStart = null,
                title = "All time",
                subtitle = firstDataMillis?.let { since(Instant.ofEpochMilli(it).atZone(zone).toLocalDate()) } ?: "No walks recorded yet",
            )
        }
    }

    private fun lastMonths(months: Long, title: String, today: LocalDate, nowMillis: Long, zone: ZoneId): PeriodRange {
        val first = today.minusMonths(months)
        return PeriodRange(
            start = startOf(first, zone),
            end = nowMillis,
            previousStart = startOf(first.minusMonths(months), zone),
            title = title,
            subtitle = since(first),
        )
    }

    private fun since(date: LocalDate): String = "Since ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${date.year}"

    private fun startOf(date: LocalDate, zone: ZoneId): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()
}

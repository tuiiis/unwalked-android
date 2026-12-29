package lt.unwalked.data.photos

import java.time.Instant
import java.time.Month
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

enum class Season {
    Summer,
    Green,
    Unclear,
    Bare,
    ;

    companion object {
        private val DATE = Regex("""\b(?:19|20)\d{2}[-:](\d{2})\b""")
        private val MONTHS = Month.entries.map { it.getDisplayName(TextStyle.FULL, Locale.ENGLISH) }

        fun at(millis: Long, lat: Double): Season = of(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).monthValue, lat)

        fun from(date: String?, lat: Double): Season {
            val text = date.orEmpty()
            val month = DATE.find(text)?.groupValues?.get(1)?.toInt() ?: (MONTHS.indexOfFirst { it in text } + 1)
            return if (month in 1..12) of(month, lat) else Unclear
        }

        private fun of(month: Int, lat: Double): Season =
            when (if (lat < 0) (month + 5) % 12 + 1 else month) {
                6, 7, 8 -> Summer
                5, 9 -> Green
                4, 10 -> Unclear
                else -> Bare
            }
    }
}

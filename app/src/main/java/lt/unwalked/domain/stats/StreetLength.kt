package lt.unwalked.domain.stats

import java.util.Locale

object StreetLength {
    private const val METRES_PER_CELL = 37.0
    private const val WHOLE_KM = 9.95

    fun kilometres(cells: Int): Double = cells * METRES_PER_CELL / 1000

    fun text(kilometres: Double): String = String.format(Locale.US, if (kilometres < WHOLE_KM) "%.1f km" else "%.0f km", kilometres)

    fun about(cells: Int): String = "~" + text(kilometres(cells))
}

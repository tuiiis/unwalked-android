package lt.unwalked.feature.intro

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.random.Random
import lt.unwalked.domain.recommendation.Interest
import lt.unwalked.domain.validation.WalkLength

data class IntroPin(val x: Int, val y: Int, val at: Offset, val interest: Interest)

data class IntroWalk(val points: List<Offset>, val stops: List<IntroPin>)

object IntroCity {
    const val WIDTH = 280f
    private const val STEP_X = 46f
    private const val STEP_Y = 48f
    private const val SEED = 7
    private val COLUMNS = -4..12
    private val ROWS = -4..16
    private const val START_X = 3
    private const val START_Y = 7
    const val MAX_KM = 5.0
    private const val UNCHOSEN_DETOUR = 4
    val REACHES = ((MAX_KM - WalkLength.MIN_KM) / WalkLength.STEP_KM).toInt() + 1

    private val nodes: Map<Pair<Int, Int>, Offset>
    val streets: List<Pair<Offset, Offset>>

    init {
        val random = Random(SEED)
        val wobble = { (random.nextFloat() - 0.5f) * 20f }
        nodes = COLUMNS.flatMap { x -> ROWS.map { y -> (x to y) to Offset(x * STEP_X + wobble(), y * STEP_Y + wobble()) } }.toMap()
        streets = nodes.keys.flatMap { (x, y) ->
            listOf(x + 1 to y, x to y + 1).filter { it in nodes && random.nextFloat() > 0.12f }.map { at(x, y) to nodes.getValue(it) }
        }
    }

    val start = at(START_X, START_Y)

    val walks = listOf(
        route(3 to 9, 3 to 8, 3 to 7, 4 to 7, 4 to 6, 4 to 5),
        route(3 to 9, 2 to 9, 2 to 8, 1 to 8, 1 to 7, 2 to 7, 2 to 6, 2 to 5),
        route(3 to 7, 2 to 7),
        route(4 to 6, 5 to 6, 5 to 5, 5 to 4, 4 to 4),
    )

    val loop = route(3 to 7, 3 to 6, 3 to 5, 3 to 4, 3 to 3, 4 to 3, 5 to 3, 5 to 4, 5 to 5, 5 to 6, 5 to 7, 4 to 7, 3 to 7)

    val pins = listOf(
        pin(3, 4, Interest.Food),
        pin(4, 3, Interest.Shops),
        pin(5, 3, Interest.Culture),
        pin(5, 6, Interest.Parks),
        pin(1, 4, Interest.Parks),
        pin(2, 4, Interest.Culture),
        pin(1, 5, Interest.Food),
        pin(2, 3, Interest.Shops),
        pin(4, 6, Interest.Food),
        pin(6, 5, Interest.Culture),
        pin(0, 6, Interest.Parks),
        pin(6, 2, Interest.Food),
        pin(1, 1, Interest.Culture),
        pin(7, 4, Interest.Shops),
        pin(3, 0, Interest.Parks),
        pin(-1, 3, Interest.Food),
        pin(8, 1, Interest.Parks),
        pin(0, -1, Interest.Shops),
        pin(5, -2, Interest.Culture),
    )

    private val planned = HashMap<Pair<Int, Set<Interest>>, IntroWalk>()

    fun reachFor(kilometres: Double): Int = ((kilometres - WalkLength.MIN_KM) / WalkLength.STEP_KM).roundToInt().coerceIn(0, REACHES - 1)

    fun walk(reach: Int, chosen: Set<Interest>): IntroWalk = planned.getOrPut(reach to chosen) {
        val stops = order(chosen).take(reach + 1)
        val corners = listOf(START_X to START_Y) + stops.map { it.x to it.y } + (START_X to START_Y)
        val cells = mutableListOf(corners.first())
        corners.zipWithNext().forEachIndexed { leg, (from, to) -> cells += staircase(from, to, leg % 2 == 0) }
        IntroWalk(cells.map { (cx, cy) -> at(cx, cy) }, stops)
    }

    private fun order(chosen: Set<Interest>): List<IntroPin> {
        val left = pins.toMutableList()
        val stops = mutableListOf<IntroPin>()
        var x = START_X
        var y = START_Y
        while (left.isNotEmpty()) {
            val next = left.minBy { (abs(it.x - x) + abs(it.y - y)) * if (chosen.isEmpty() || it.interest in chosen) 1 else UNCHOSEN_DETOUR }
            left -= next
            stops += next
            x = next.x
            y = next.y
        }
        return stops
    }

    fun passed(reach: Int, chosen: Set<Interest>): List<IntroPin> = walk(reach, chosen).stops.filter { chosen.isEmpty() || it.interest in chosen }

    fun frame(points: List<Offset>): Pair<Offset, Size> {
        val (minX, maxX) = points.minOf { it.x } to points.maxOf { it.x }
        val (minY, maxY) = points.minOf { it.y } to points.maxOf { it.y }
        return Offset((minX + maxX) / 2, (minY + maxY) / 2) to Size(maxX - minX, maxY - minY)
    }

    private fun staircase(from: Pair<Int, Int>, to: Pair<Int, Int>, acrossFirst: Boolean): List<Pair<Int, Int>> {
        var (x, y) = from
        var across = acrossFirst
        val cells = mutableListOf<Pair<Int, Int>>()
        while (x != to.first || y != to.second) {
            if ((across && x != to.first) || y == to.second) x += (to.first - x).sign else y += (to.second - y).sign
            across = !across
            cells += x to y
        }
        return cells
    }

    fun length(points: List<Offset>): Float = points.zipWithNext { a, b -> (b - a).getDistance() }.sum()

    fun cut(points: List<Offset>, length: Float): List<Offset> {
        val out = mutableListOf(points.first())
        var left = length
        points.zipWithNext { a, b ->
            val step = (b - a).getDistance()
            if (left > 0f) out += if (left >= step) b else a + (b - a) * (left / step)
            left -= step
        }
        return out
    }

    private fun pin(x: Int, y: Int, interest: Interest) = IntroPin(x, y, at(x, y), interest)

    private fun at(x: Int, y: Int): Offset = nodes.getValue(x to y)

    private fun route(vararg stops: Pair<Int, Int>): List<Offset> = stops.map { (x, y) -> at(x, y) }
}

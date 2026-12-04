package lt.unwalked.feature.intro

import lt.unwalked.domain.validation.WalkLength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroCityTest {
    private val steps = generateSequence(WalkLength.MIN_KM) { it + WalkLength.STEP_KM }.takeWhile { it <= IntroCity.MAX_KM }.toList()

    @Test
    fun everyHalfKilometreShowsItsOwnWalk() {
        val reaches = steps.map(IntroCity::reachFor)
        assertEquals(steps.size, reaches.toSet().size)
        assertEquals(steps.size, reaches.map { IntroCity.walk(it, emptySet()) }.toSet().size)
    }

    @Test
    fun aLongerWalkNeverPassesFewerPlaces() {
        val counts = steps.map { IntroCity.passed(IntroCity.reachFor(it), emptySet()).size }
        assertTrue("$counts", counts.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun everyWalkEndsWhereItStarts() {
        (0 until IntroCity.REACHES).map { IntroCity.walk(it, emptySet()).points }.forEach {
            assertEquals(IntroCity.start, it.first())
            assertEquals(IntroCity.start, it.last())
        }
    }
}

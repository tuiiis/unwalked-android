package lt.ehu.unwalked.data.photos

import org.junit.Assert.assertEquals
import org.junit.Test

class StreetShotTest {
    private val place = 54.6858 to 25.2877
    private val now = 1_795_900_000_000L
    private val year = 365L * 24 * 60 * 60 * 1000

    private fun shot(url: String, quality: Double? = 0.8, yearsOld: Int = 1, pano: Boolean = false, metresSouth: Double = 20.0) =
        StreetShot(url, place.first - metresSouth / 111_320.0, place.second, 0.0, quality, now - yearsOld * year, pano)

    private fun best(vararg shots: StreetShot) = shots.minBy { it.score(place.first, place.second, now) }.url

    @Test
    fun prefersASharpShotOverABlurryOne() {
        assertEquals("sharp", best(shot("blurry", quality = 0.1), shot("sharp", quality = 0.9)))
    }

    @Test
    fun prefersARecentShot() {
        assertEquals("new", best(shot("old", yearsOld = 9), shot("new", yearsOld = 1)))
    }

    @Test
    fun avoidsPanoramas() {
        assertEquals("flat", best(shot("pano", pano = true, quality = 0.95), shot("flat", quality = 0.6)))
    }

    @Test
    fun aMuchCloserShotStillWins() {
        assertEquals("close", best(shot("far", quality = 0.9, metresSouth = 58.0), shot("close", quality = 0.6, metresSouth = 5.0)))
    }
}

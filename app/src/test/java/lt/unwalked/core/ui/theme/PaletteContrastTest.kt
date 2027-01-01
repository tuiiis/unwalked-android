package lt.unwalked.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.pow
import kotlin.math.sqrt
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteContrastTest {
    private val themes = mapOf("dark" to DarkColors, "light" to LightColors)

    private fun contrast(a: Color, b: Color): Double {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    private fun check(minimum: Double, pairs: (PaletteColors) -> List<Triple<String, Color, Color>>) {
        val failures = themes.flatMap { (theme, p) ->
            pairs(p).mapNotNull { (name, a, b) -> contrast(a, b).takeIf { it < minimum }?.let { "$theme $name ${"%.2f".format(it)}" } }
        }
        assertTrue("Below $minimum:1: $failures", failures.isEmpty())
    }

    @Test
    fun textIsReadableOnEverySurface() = check(4.5) { p ->
        val texts = listOf("foreground" to p.foreground, "muted" to p.muted, "accent" to p.accent, "warning" to p.warning, "danger" to p.danger, "alert" to p.alert)
        val surfaces = listOf("background" to p.background, "panel" to p.panel, "panelHigh" to p.panelHigh)
        texts.flatMap { (text, colour) -> surfaces.map { (surface, back) -> Triple("$text on $surface", colour, back) } } +
            listOf(
                Triple("onAccent on accent", p.onAccent, p.accent),
                Triple("onDanger on danger", p.onDanger, p.danger),
                Triple("warning on warningBackground", p.warning, p.warningBackground),
                Triple("foreground on accentDeep", p.foreground, p.accentDeep),
                Triple("accent on accentDeep", p.accent, p.accentDeep),
            )
    }

    @Test
    fun controlsAndMarksStandOut() = check(3.0) { p ->
        listOf("background" to p.background, "panel" to p.panel).flatMap { (surface, back) ->
            listOf(
                Triple("outline on $surface", p.outline, back),
                Triple("nature on $surface", p.nature, back),
                Triple("culture on $surface", p.culture, back),
                Triple("food on $surface", p.food, back),
                Triple("shops on $surface", p.shops, back),
                Triple("otherPlace on $surface", p.otherPlace, back),
            )
        } + listOf(
            Triple("selected chip against unselected", p.accent, p.panelHigh),
            Triple("selected chip on background", p.accent, p.background),
            Triple("pin on background", p.pin, p.background),
            Triple("icon on pin", p.onPin, p.pin),
        ) + listOf("nature" to p.nature, "culture" to p.culture, "food" to p.food, "shops" to p.shops, "otherPlace" to p.otherPlace).map { (kind, fill) ->
            Triple("icon on $kind pin", p.onPin, fill)
        }
    }

    @Test
    fun routeStandsOut() {
        val failures = themes.flatMap { (theme, p) ->
            listOf("background" to p.background, "panel" to p.panel)
                .filter { (_, back) -> contrast(p.route, back) < if (p.isDark) 3.0 else LIGHT_ROUTE_MINIMUM }
                .map { (surface, _) -> "$theme $surface" }
        }
        assertTrue("Route is too faint: $failures", failures.isEmpty())
    }

    @Test
    fun placeKindsDoNotLookLikeTheRoute() {
        val failures = themes.flatMap { (theme, p) ->
            listOf("nature" to p.nature, "culture" to p.culture, "food" to p.food, "shops" to p.shops, "otherPlace" to p.otherPlace)
                .filter { (_, fill) -> distance(fill, p.route) < MIN_DISTANCE }
                .map { (kind, _) -> "$theme $kind" }
        }
        assertTrue("Too close to the route: $failures", failures.isEmpty())
    }

    private fun distance(a: Color, b: Color) = sqrt((a.red - b.red).pow(2) + (a.green - b.green).pow(2) + (a.blue - b.blue).pow(2))

    private companion object {
        const val MIN_DISTANCE = 70f / 255f
        const val LIGHT_ROUTE_MINIMUM = 2.3
    }
}

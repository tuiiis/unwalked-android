package lt.ehu.unwalked.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
        val texts = listOf("foreground" to p.foreground, "muted" to p.muted, "accent" to p.accent, "warning" to p.warning, "danger" to p.danger)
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
                Triple("route on $surface", p.route, back),
                Triple("nature on $surface", p.nature, back),
                Triple("culture on $surface", p.culture, back),
            )
        } + listOf(
            Triple("selected chip against unselected", p.accent, p.panelHigh),
            Triple("selected chip on background", p.accent, p.background),
        ) + p.pins.flatMapIndexed { index, pin ->
            listOf(
                Triple("pin $index on background", pin, p.background),
                Triple("icon on pin $index", p.onPin, pin),
            )
        }
    }
}

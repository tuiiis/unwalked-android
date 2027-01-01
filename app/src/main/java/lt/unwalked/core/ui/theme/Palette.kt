package lt.unwalked.core.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class PaletteColors(
    val background: Color,
    val panel: Color,
    val panelHigh: Color,
    val line: Color,
    val outline: Color,
    val foreground: Color,
    val muted: Color,
    val accent: Color,
    val accentDeep: Color,
    val onAccent: Color,
    val warning: Color,
    val warningBackground: Color,
    val danger: Color,
    val alert: Color,
    val onDanger: Color,
    val route: Color,
    val nature: Color,
    val culture: Color,
    val food: Color,
    val shops: Color,
    val otherPlace: Color,
    val pin: Color,
    val onPin: Color,
    val heat: List<Color>,
    val button: List<Color>,
    val isDark: Boolean,
)

val DarkColors = PaletteColors(
    background = Color(0xFF0B0F18),
    panel = Color(0xFF141A26),
    panelHigh = Color(0xFF1B2333),
    line = Color(0xFF2A3446),
    outline = Color(0xFF66758E),
    foreground = Color(0xFFE3E9F2),
    muted = Color(0xFFA9B4C6),
    accent = Color(0xFF8EC5FF),
    accentDeep = Color(0xFF1F3A5C),
    onAccent = Color(0xFF0B1A2C),
    warning = Color(0xFFF6C177),
    warningBackground = Color(0xFF3A2C14),
    danger = Color(0xFFF2B8B5),
    alert = Color(0xFFFF7B72),
    onDanger = Color(0xFF3B1513),
    route = Color(0xFFF6C177),
    nature = Color(0xFF7FD8A6),
    culture = Color(0xFFC9A7FF),
    food = Color(0xFFFF7B72),
    shops = Color(0xFF7DD3E8),
    otherPlace = Color(0xFFA9B4C6),
    pin = Color(0xFFF5D27A),
    onPin = Color(0xFF1A1206),
    heat = listOf(Color(0xFF1F4E8C), Color(0xFF3B82D6), Color(0xFF8EC5FF), Color(0xFFEAF4FF)),
    button = listOf(Color(0xFF8EC5FF), Color(0xFFEAF4FF)),
    isDark = true,
)

val LightColors = PaletteColors(
    background = Color(0xFFF7F9FC),
    panel = Color(0xFFFFFFFF),
    panelHigh = Color(0xFFEEF2F7),
    line = Color(0xFFC9D2E0),
    outline = Color(0xFF7D889B),
    foreground = Color(0xFF141B26),
    muted = Color(0xFF4A5568),
    accent = Color(0xFF1F5FAF),
    accentDeep = Color(0xFFDCE9FA),
    onAccent = Color(0xFFFFFFFF),
    warning = Color(0xFFA85500),
    warningBackground = Color(0xFFFFF1DE),
    danger = Color(0xFFB3261E),
    alert = Color(0xFFB3261E),
    onDanger = Color(0xFFFFFFFF),
    route = Color(0xFFF28C00),
    nature = Color(0xFF1E7A4C),
    culture = Color(0xFF7A4CC2),
    food = Color(0xFFD13B32),
    shops = Color(0xFF0E7490),
    otherPlace = Color(0xFF64748B),
    pin = Color(0xFFD6336C),
    onPin = Color(0xFFFFFFFF),
    heat = listOf(Color(0xFFCFE1F7), Color(0xFF8EC5FF), Color(0xFF3B82D6), Color(0xFF1F4E8C)),
    button = listOf(Color(0xFF1F4E8C), Color(0xFF2A6CC0)),
    isDark = false,
)

val LocalPalette = staticCompositionLocalOf { DarkColors }

object Palette {
    val Background: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.background
    val Panel: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.panel
    val PanelHigh: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.panelHigh
    val Line: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.line
    val Outline: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.outline
    val Foreground: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.foreground
    val Muted: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.muted
    val Accent: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.accent
    val AccentDeep: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.accentDeep
    val OnAccent: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.onAccent
    val Warning: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.warning
    val WarningBackground: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.warningBackground
    val Danger: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.danger
    val Alert: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.alert
    val OnDanger: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.onDanger
    val Route: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.route
    val Heat: List<Color>
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.heat
}

package lt.ehu.unwalked.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lt.ehu.unwalked.R

private fun darkScheme(p: PaletteColors) = darkColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.accentDeep,
    onPrimaryContainer = p.foreground,
    secondary = p.accent,
    onSecondary = p.onAccent,
    secondaryContainer = p.accentDeep,
    onSecondaryContainer = p.foreground,
    tertiary = p.warning,
    onTertiary = p.onAccent,
    background = p.background,
    onBackground = p.foreground,
    surface = p.background,
    onSurface = p.foreground,
    surfaceVariant = p.panel,
    onSurfaceVariant = p.muted,
    surfaceContainerLowest = p.background,
    surfaceContainerLow = p.panel,
    surfaceContainer = p.panel,
    surfaceContainerHigh = p.panelHigh,
    surfaceContainerHighest = p.panelHigh,
    outline = p.outline,
    outlineVariant = p.line,
    error = p.danger,
    onError = p.onDanger,
    inverseSurface = p.foreground,
    inverseOnSurface = p.background,
)

private fun lightScheme(p: PaletteColors) = lightColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.accentDeep,
    onPrimaryContainer = p.foreground,
    secondary = p.accent,
    onSecondary = p.onAccent,
    secondaryContainer = p.accentDeep,
    onSecondaryContainer = p.foreground,
    tertiary = p.warning,
    onTertiary = p.onAccent,
    background = p.background,
    onBackground = p.foreground,
    surface = p.background,
    onSurface = p.foreground,
    surfaceVariant = p.panel,
    onSurfaceVariant = p.muted,
    surfaceContainerLowest = p.background,
    surfaceContainerLow = p.panel,
    surfaceContainer = p.panel,
    surfaceContainerHigh = p.panelHigh,
    surfaceContainerHighest = p.panelHigh,
    outline = p.outline,
    outlineVariant = p.line,
    error = p.danger,
    onError = p.onDanger,
    inverseSurface = p.foreground,
    inverseOnSurface = p.background,
)

@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: FontWeight) = Font(R.font.nunito, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val nunito = FontFamily(nunito(FontWeight.Normal), nunito(FontWeight.Medium), nunito(FontWeight.SemiBold), nunito(FontWeight.Bold))

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Medium) = TextStyle(fontFamily = nunito, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val typography = Typography(
    displayLarge = style(56, 62),
    displayMedium = style(56, 62),
    displaySmall = style(48, 54),
    headlineLarge = style(32, 38, FontWeight.SemiBold),
    headlineMedium = style(30, 36, FontWeight.SemiBold),
    headlineSmall = style(26, 32, FontWeight.SemiBold),
    titleLarge = style(24, 30, FontWeight.SemiBold),
    titleMedium = style(18, 24, FontWeight.SemiBold),
    titleSmall = style(16, 22, FontWeight.SemiBold),
    bodyLarge = style(16, 24),
    bodyMedium = style(15, 22),
    bodySmall = style(14, 21),
    labelLarge = style(15, 20, FontWeight.Bold),
    labelMedium = style(14, 18, FontWeight.SemiBold),
    labelSmall = style(13, 18, FontWeight.SemiBold),
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(18.dp),
    small = RoundedCornerShape(18.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun UnwalkedTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val palette = if (dark) DarkColors else LightColors
    val scheme = if (dark) darkScheme(palette) else lightScheme(palette)
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes) {
            Surface(color = palette.background, contentColor = palette.foreground, content = content)
        }
    }
}

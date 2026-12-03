package lt.ehu.unwalked.core.ui.theme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp

val BLUR_SUPPORTED = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Stable
class Backdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
}

@Stable
class BackdropHolder {
    var current by mutableStateOf<Backdrop?>(null)
}

val LocalBackdrop = staticCompositionLocalOf<BackdropHolder?> { null }

@Composable
fun Modifier.glassBackdrop(): Modifier {
    val holder = LocalBackdrop.current
    if (holder == null || !BLUR_SUPPORTED) return this
    val layer = rememberGraphicsLayer()
    val backdrop = remember(layer) { Backdrop(layer) }
    DisposableEffect(backdrop) {
        holder.current = backdrop
        onDispose { if (holder.current === backdrop) holder.current = null }
    }
    return onGloballyPositioned { backdrop.origin = it.positionInWindow() }.drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }
}

@Composable
fun Modifier.glass(shape: Shape): Modifier {
    val palette = LocalPalette.current
    val backdrop = LocalBackdrop.current?.current
    val blurred = rememberGraphicsLayer()
    var position by remember { mutableStateOf(Offset.Zero) }
    val alpha = if (backdrop == null) SOLID_ALPHA else GLASS_ALPHA
    val tint = Brush.linearGradient(listOf(palette.panelHigh.copy(alpha = alpha), palette.panel.copy(alpha = alpha)))
    return onGloballyPositioned { position = it.positionInWindow() }
        .clip(shape)
        .drawBehind {
            if (backdrop != null) {
                val radius = BLUR_RADIUS.toPx()
                val shift = backdrop.origin - position
                blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                blurred.record {
                    drawRect(palette.background)
                    translate(shift.x, shift.y) { drawLayer(backdrop.layer) }
                }
                drawLayer(blurred)
            }
            drawRect(tint)
        }
        .border(1.dp, glassEdge(palette), shape)
}

@Composable
fun Modifier.softCard(shape: Shape): Modifier {
    val palette = LocalPalette.current
    return background(Brush.linearGradient(listOf(palette.panelHigh.copy(alpha = GLASS_ALPHA), palette.panel.copy(alpha = GLASS_ALPHA))), shape)
        .border(1.dp, glassEdge(palette), shape)
}

@Composable
fun Modifier.softBackground(): Modifier {
    val palette = LocalPalette.current
    return background(palette.background).drawBehind {
        fun glow(color: Color, x: Float, y: Float, radius: Float) {
            val centre = Offset(size.width * x, size.height * y)
            drawRect(Brush.radialGradient(listOf(color, Color.Transparent), centre, radius.dp.toPx()))
        }
        glow(palette.heat[GLOW_STEP].copy(alpha = 0.38f), 0.95f, 0.06f, 260f)
        glow(palette.accent.copy(alpha = 0.16f), 0f, 0.45f, 240f)
        glow(palette.heat[GLOW_STEP].copy(alpha = 0.28f), 0.9f, 0.94f, 260f)
    }
}

private fun glassEdge(palette: PaletteColors): Brush = if (palette.isDark) {
    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f)))
} else {
    Brush.verticalGradient(listOf(Color.White, palette.line.copy(alpha = 0.6f)))
}

private val BLUR_RADIUS = 20.dp
private const val GLASS_ALPHA = 0.72f
private const val SOLID_ALPHA = 0.95f
private const val GLOW_STEP = 1

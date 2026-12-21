package lt.unwalked.core.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.pow
import kotlin.math.sqrt
import lt.unwalked.core.ui.components.colorOf
import lt.unwalked.core.ui.theme.PaletteColors
import lt.unwalked.domain.recommendation.CategoryGroup
import org.maplibre.android.maps.Style

val PinGroups = listOf(CategoryGroup.Food, CategoryGroup.Nature, CategoryGroup.Culture, CategoryGroup.Shops, CategoryGroup.Other)

fun pinImage(group: CategoryGroup, selected: Boolean): String = "pin-${group.name}" + if (selected) "-selected" else ""

fun pinFrame(group: CategoryGroup, frame: Int): String = "pin-${group.name}-$frame"

fun Style.addPins(palette: PaletteColors, icons: Map<CategoryGroup, Painter>, density: Density) {
    PinGroups.forEach { group ->
        val icon = icons.getValue(group)
        val fill = palette.colorOf(group)
        (1 until PIN_FRAMES).forEach { frame ->
            addImage(pinFrame(group, frame), pin(icon, fill, palette.onPin, palette.background, 1f, false, density, frame / (PIN_FRAMES - 1f)))
        }
        addImage(pinImage(group, true), pin(icon, fill, palette.onPin, palette.background, SELECTED_SCALE, true, density))
    }
}

private fun pin(icon: Painter, fill: Color, iconColor: Color, edge: Color, scale: Float, ringed: Boolean, density: Density, grown: Float = 1f): android.graphics.Bitmap {
    val pinWidth = with(density) { (PIN_WIDTH_DP * scale).dp.toPx() }
    val margin = if (ringed) with(density) { (RING_GAP_DP + RING_DP).dp.toPx() } else 0f
    val width = pinWidth + margin * 2
    val tall = with(density) { (PIN_HEIGHT_DP * scale).dp.toPx() } + margin
    val edgeWidth = with(density) { EDGE_DP.dp.toPx() }
    val dot = with(density) { PIN_DOT_DP.dp.toPx() } * (1f - smoothStep((grown - DOT_FILLED) / (1f - DOT_FILLED)))
    val bitmap = ImageBitmap(width.toInt(), (tall * 2).toInt())
    val fullRadius = pinWidth / 2 - edgeWidth
    val tip = Offset(width / 2, tall)
    val drained = with(density) { PIN_DOT_DP.dp.toPx() } * DRAINED_HEAD
    val radius = drained + (fullRadius - drained) * grown.pow(HEAD_SHRINK)
    val centre = Offset(tip.x, tip.y - (tall - margin - 2 * edgeWidth - fullRadius) * grown.pow(HEAD_FALL))
    val neck = dot * NECK_SHARE * (1f - smoothStep(grown * NECK_SPEED))
    val neckY = tip.y - sqrt((dot * dot - neck * neck).coerceAtLeast(0f))
    val pinch = (1f - grown) * grown * 4 * radius * PINCH_SHARE
    val left = Offset(centre.x - radius * 0.6f, centre.y + radius * 0.8f)
    val right = Offset(centre.x + radius * 0.6f, centre.y + radius * 0.8f)
    val shape = Path().apply {
        moveTo(tip.x - neck, neckY)
        cubicTo(
            lerp(tip.x - neck, left.x, 1 / 3f) + pinch,
            lerp(neckY, left.y, 1 / 3f),
            lerp(tip.x - neck, left.x, 2 / 3f) + pinch / 2,
            lerp(neckY, left.y, 2 / 3f),
            left.x,
            left.y,
        )
        arcTo(Rect(centre, radius), 126.87f, 286.26f, false)
        cubicTo(
            lerp(tip.x + neck, right.x, 2 / 3f) - pinch / 2,
            lerp(neckY, right.y, 2 / 3f),
            lerp(tip.x + neck, right.x, 1 / 3f) - pinch,
            lerp(neckY, right.y, 1 / 3f),
            tip.x + neck,
            neckY,
        )
        close()
    }
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(width, tall * 2)) {
        if (ringed) {
            val ring = with(density) { RING_DP.dp.toPx() }
            drawCircle(fill.copy(alpha = RING_ALPHA), radius + edgeWidth + margin - ring / 2, centre, style = Stroke(ring))
        }
        drawPath(shape, edge, style = Stroke(edgeWidth * 2 * (grown * EDGE_GROWTH).coerceAtMost(1f)))
        if (dot > 0f) {
            val glow = dot * GLOW_SCALE
            drawCircle(Brush.radialGradient(listOf(fill.copy(alpha = GLOW_ALPHA), fill.copy(alpha = 0f)), tip, glow), glow, tip)
            drawCircle(fill, dot, tip)
        }
        drawPath(shape, fill)
        val iconAlpha = ((grown - ICON_FROM) / (1f - ICON_FROM)).coerceIn(0f, 1f)
        val iconSize = radius * ICON_SHARE
        translate(centre.x - iconSize / 2, centre.y - iconSize / 2) {
            with(icon) { draw(Size(iconSize, iconSize), alpha = iconAlpha, colorFilter = ColorFilter.tint(iconColor)) }
        }
    }
    return bitmap.asAndroidBitmap()
}

private const val PIN_WIDTH_DP = 26f
private const val PIN_HEIGHT_DP = 34f
private const val EDGE_DP = 1.5f
private const val ICON_SHARE = 1.15f
private const val SELECTED_SCALE = 1.3f
private const val RING_DP = 2.5f
private const val RING_GAP_DP = 3f
private const val RING_ALPHA = 0.6f
private const val PIN_DOT_DP = 3.5f
private const val DRAINED_HEAD = 0.8f
private const val DOT_FILLED = 0.6f
private const val GLOW_SCALE = 2.2f
private const val GLOW_ALPHA = 0.35f
private const val HEAD_SHRINK = 1.7f
private const val HEAD_FALL = 0.55f
private const val NECK_SHARE = 0.95f
private const val NECK_SPEED = 1.4f
private const val PINCH_SHARE = 0.35f
private const val EDGE_GROWTH = 3f
private const val ICON_FROM = 0.55f
const val PIN_FRAMES = 12

private fun smoothStep(value: Float): Float = value.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

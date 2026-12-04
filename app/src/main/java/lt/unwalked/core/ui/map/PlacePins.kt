package lt.unwalked.core.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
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
import lt.unwalked.core.ui.components.colorOf
import lt.unwalked.core.ui.theme.PaletteColors
import lt.unwalked.domain.recommendation.CategoryGroup
import org.maplibre.android.maps.Style

val PinGroups = listOf(CategoryGroup.Food, CategoryGroup.Nature, CategoryGroup.Culture, CategoryGroup.Shops, CategoryGroup.Other)

fun pinImage(group: CategoryGroup, selected: Boolean): String = "pin-${group.name}" + if (selected) "-selected" else ""

fun Style.addPins(palette: PaletteColors, icons: Map<CategoryGroup, Painter>, density: Density) {
    PinGroups.forEach { group ->
        val icon = icons.getValue(group)
        val fill = palette.colorOf(group)
        addImage(pinImage(group, false), pin(icon, fill, palette.onPin, palette.background, 1f, false, density))
        addImage(pinImage(group, true), pin(icon, fill, palette.onPin, palette.background, SELECTED_SCALE, true, density))
    }
}

private fun pin(icon: Painter, fill: Color, iconColor: Color, edge: Color, scale: Float, ringed: Boolean, density: Density): android.graphics.Bitmap {
    val pinWidth = with(density) { (PIN_WIDTH_DP * scale).dp.toPx() }
    val margin = if (ringed) with(density) { (RING_GAP_DP + RING_DP).dp.toPx() } else 0f
    val width = pinWidth + margin * 2
    val height = with(density) { (PIN_HEIGHT_DP * scale).dp.toPx() } + margin
    val edgeWidth = with(density) { EDGE_DP.dp.toPx() }
    val bitmap = ImageBitmap(width.toInt(), height.toInt())
    val radius = pinWidth / 2 - edgeWidth
    val centre = Offset(width / 2, margin + radius + edgeWidth)
    val shape = Path().apply {
        moveTo(centre.x, height - edgeWidth)
        lineTo(centre.x - radius * 0.6f, centre.y + radius * 0.8f)
        arcTo(Rect(centre, radius), 126.87f, 286.26f, false)
        close()
    }
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(width, height)) {
        if (ringed) {
            val ring = with(density) { RING_DP.dp.toPx() }
            drawCircle(fill.copy(alpha = RING_ALPHA), radius + edgeWidth + margin - ring / 2, centre, style = Stroke(ring))
        }
        drawPath(shape, edge, style = Stroke(edgeWidth * 2))
        drawPath(shape, fill)
        val iconSize = radius * ICON_SHARE
        translate(centre.x - iconSize / 2, centre.y - iconSize / 2) {
            with(icon) { draw(Size(iconSize, iconSize), colorFilter = ColorFilter.tint(iconColor)) }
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

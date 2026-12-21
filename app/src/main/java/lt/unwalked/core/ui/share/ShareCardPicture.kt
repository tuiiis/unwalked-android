package lt.unwalked.core.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lt.unwalked.R
import lt.unwalked.core.ui.map.MapFrame
import lt.unwalked.core.ui.map.mapPicture
import lt.unwalked.core.ui.theme.PaletteColors
import lt.unwalked.domain.share.ShareCard

suspend fun shareCardJpeg(context: Context, card: ShareCard, palette: PaletteColors): ByteArray? {
    val points = card.hexes.flatten()
    val frame = points.takeIf { it.isNotEmpty() }?.let { MapFrame(it, WIDTH.toFloat(), MAP_HEIGHT.toFloat(), INSET) }
    val base = frame?.let { mapPicture(context, it, WIDTH, MAP_HEIGHT, DENSITY, palette.isDark)?.asAndroidBitmap() }
    val font = runCatching { ResourcesCompat.getFont(context, R.font.nunito) }.getOrNull() ?: Typeface.DEFAULT
    return withContext(Dispatchers.Default) {
        val picture = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        canvas.drawColor(palette.background.toArgb())
        if (frame != null) {
            val map = Bitmap.createBitmap(WIDTH, MAP_HEIGHT, Bitmap.Config.ARGB_8888)
            val mapCanvas = Canvas(map)
            mapCanvas.drawColor(palette.background.toArgb())
            base?.let { mapCanvas.drawBitmap(it, null, android.graphics.Rect(0, 0, WIDTH, MAP_HEIGHT), Paint(Paint.FILTER_BITMAP_FLAG)) }
            drawHexes(mapCanvas, frame, card, palette)
            card.home?.let { home -> blurAround(map, frame.place(home).let { it.x to it.y }, frame.pixels(HOME_BLUR_METRES).coerceAtLeast(MIN_BLUR_PX)) }
            canvas.drawBitmap(map, 0f, 0f, null)
            drawAttribution(canvas, palette, font)
        }
        drawPanel(canvas, card, palette, font)
        jpegUnderLimit(picture)
    }
}

private fun drawHexes(canvas: Canvas, frame: MapFrame, card: ShareCard, palette: PaletteColors) {
    val accent = palette.accent.toArgb()
    val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        alpha = GLOW_ALPHA
        maskFilter = BlurMaskFilter(GLOW_RADIUS, BlurMaskFilter.Blur.NORMAL)
    }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        alpha = FILL_ALPHA
    }
    val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        alpha = EDGE_ALPHA
        style = Paint.Style.STROKE
        strokeWidth = EDGE_WIDTH
        strokeJoin = Paint.Join.ROUND
    }
    card.hexes.forEach { hex ->
        val path = Path()
        hex.forEachIndexed { index, point ->
            val at = frame.place(point)
            if (index == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
        }
        path.close()
        canvas.drawPath(path, glow)
        canvas.drawPath(path, fill)
        canvas.drawPath(path, edge)
    }
}

private fun blurAround(map: Bitmap, centre: Pair<Float, Float>, radius: Float) {
    val small = Bitmap.createScaledBitmap(map, map.width / BLUR_STEP, map.height / BLUR_STEP, true)
    val smaller = Bitmap.createScaledBitmap(small, small.width / BLUR_STEP_SECOND, small.height / BLUR_STEP_SECOND, true)
    val blurred = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(smaller, small.width, small.height, true), map.width, map.height, true)
    val layer = Bitmap.createBitmap(map.width, map.height, Bitmap.Config.ARGB_8888)
    Canvas(layer).apply {
        drawBitmap(blurred, 0f, 0f, null)
        drawRect(
            0f,
            0f,
            map.width.toFloat(),
            map.height.toFloat(),
            Paint().apply {
                shader = RadialGradient(centre.first, centre.second, radius, intArrayOf(OPAQUE, OPAQUE, CLEAR), floatArrayOf(0f, SOLID_SHARE, 1f), Shader.TileMode.CLAMP)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            },
        )
    }
    Canvas(map).drawBitmap(layer, 0f, 0f, null)
}

private fun drawAttribution(canvas: Canvas, palette: PaletteColors, font: Typeface) {
    val paint = text(font, ATTRIBUTION_SIZE, palette.muted.toArgb(), bold = false).apply { textAlign = Paint.Align.RIGHT }
    canvas.drawText("© OpenStreetMap, OpenFreeMap", WIDTH - MARGIN, MAP_HEIGHT - FADE - ATTRIBUTION_SIZE, paint)
}

private fun drawPanel(canvas: Canvas, card: ShareCard, palette: PaletteColors, font: Typeface) {
    val background = palette.background.toArgb()
    canvas.drawRect(
        0f,
        (MAP_HEIGHT - FADE).toFloat(),
        WIDTH.toFloat(),
        MAP_HEIGHT.toFloat(),
        Paint().apply { shader = LinearGradient(0f, (MAP_HEIGHT - FADE).toFloat(), 0f, MAP_HEIGHT.toFloat(), background and CLEAR_RGB, background, Shader.TileMode.CLAMP) },
    )
    canvas.drawRect(0f, MAP_HEIGHT.toFloat(), WIDTH.toFloat(), HEIGHT.toFloat(), Paint().apply { color = background })
    val top = MAP_HEIGHT.toFloat()
    canvas.drawText(card.title, MARGIN, top + TITLE_SIZE * 0.4f, text(font, TITLE_SIZE, palette.foreground.toArgb(), bold = true))
    canvas.drawText("Unwalked", WIDTH - MARGIN, top + TITLE_SIZE * 0.4f, text(font, LABEL_SIZE, palette.muted.toArgb(), bold = true).apply { textAlign = Paint.Align.RIGHT })
    val stats = listOf(
        card.newStreets.toString() to "new streets",
        card.newPlaces.toString() to "new places",
        String.format(Locale.US, "%.0f km", card.walkedKm) to "walked",
    )
    val column = (WIDTH - 2 * MARGIN) / stats.size
    stats.forEachIndexed { index, (value, label) ->
        val x = MARGIN + index * column
        canvas.drawText(value, x, top + VALUE_OFFSET, text(font, VALUE_SIZE, palette.accent.toArgb(), bold = true))
        canvas.drawText(label, x, top + LABEL_OFFSET, text(font, LABEL_SIZE, palette.muted.toArgb(), bold = false))
    }
}

private fun text(font: Typeface, size: Float, colour: Int, bold: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = font
    fontVariationSettings = "'wght' ${if (bold) BOLD_WEIGHT else REGULAR_WEIGHT}"
    textSize = size
    color = colour
}

private fun jpegUnderLimit(picture: Bitmap): ByteArray? {
    var quality = START_QUALITY
    while (quality >= MIN_QUALITY) {
        val bytes = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
        if (bytes.size <= MAX_BYTES) return bytes
        quality -= QUALITY_STEP
    }
    return null
}

private const val WIDTH = 1080
private const val MAP_HEIGHT = 1080
private const val HEIGHT = 1350
private const val INSET = 120f
private const val DENSITY = 2.5f
private const val HOME_BLUR_METRES = 600.0
private const val MIN_BLUR_PX = 140f
private const val BLUR_STEP = 8
private const val BLUR_STEP_SECOND = 4
private const val SOLID_SHARE = 0.55f
private const val OPAQUE = 0xFF000000.toInt()
private const val CLEAR = 0x00000000
private const val CLEAR_RGB = 0x00FFFFFF
private const val GLOW_ALPHA = 110
private const val GLOW_RADIUS = 14f
private const val FILL_ALPHA = 70
private const val EDGE_ALPHA = 210
private const val EDGE_WIDTH = 3f
private const val FADE = 140
private const val MARGIN = 64f
private const val TITLE_SIZE = 56f
private const val VALUE_SIZE = 64f
private const val LABEL_SIZE = 32f
private const val ATTRIBUTION_SIZE = 22f
private const val VALUE_OFFSET = 150f
private const val LABEL_OFFSET = 200f
private const val BOLD_WEIGHT = 700
private const val REGULAR_WEIGHT = 400
private const val START_QUALITY = 88
private const val MIN_QUALITY = 40
private const val QUALITY_STEP = 8
private const val MAX_BYTES = 300 * 1024

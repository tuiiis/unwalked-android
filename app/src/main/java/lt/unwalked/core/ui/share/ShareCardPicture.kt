package lt.unwalked.core.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import java.io.ByteArrayOutputStream
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lt.unwalked.R
import lt.unwalked.core.ui.map.MapFrame
import lt.unwalked.core.ui.map.mapPicture
import lt.unwalked.core.ui.theme.PaletteColors
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.share.ShareCard

suspend fun shareCardJpeg(context: Context, card: ShareCard, palette: PaletteColors): ByteArray? {
    val font = runCatching { ResourcesCompat.getFont(context, R.font.nunito) }.getOrNull() ?: Typeface.DEFAULT
    val hexes = when (card) {
        is ShareCard.Area -> card
        is ShareCard.Summary -> card.area
        else -> null
    }
    val mapHeight = if (card is ShareCard.Summary) SUMMARY_MAP_HEIGHT else MAP_HEIGHT
    val frame = hexes?.hexes?.flatMap { it.outline }?.takeIf { it.isNotEmpty() }?.let { MapFrame(it, WIDTH.toFloat(), mapHeight.toFloat(), if (card is ShareCard.Summary) SUMMARY_INSET else INSET) }
    val base = frame?.let { mapPicture(context, it, WIDTH, mapHeight, DENSITY, palette.isDark)?.asAndroidBitmap() }
    return withContext(Dispatchers.Default) {
        val picture = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val ink = Ink(palette, font)
        when (card) {
            is ShareCard.Area -> drawArea(canvas, card, frame, base, ink)
            is ShareCard.Summary -> drawSummary(canvas, card, frame, base, ink)
            else -> drawPoster(canvas, poster(card, ink), card.title, ink)
        }
        jpegUnderLimit(picture)
    }
}

private class Ink(palette: PaletteColors, val font: Typeface) {
    val background = palette.background.toArgb()
    val panel = palette.panelHigh.toArgb()
    val line = palette.line.toArgb()
    val foreground = palette.foreground.toArgb()
    val muted = palette.muted.toArgb()
    val accent = palette.accent.toArgb()
    val onAccent = palette.onAccent.toArgb()

    fun text(size: Float, colour: Int, bold: Boolean, align: Paint.Align = Paint.Align.LEFT) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = font
        fontVariationSettings = "'wght' ${if (bold) BOLD_WEIGHT else REGULAR_WEIGHT}"
        textSize = size
        color = colour
        textAlign = align
    }

    fun stroke(colour: Int, width: Float, alpha: Int = OPAQUE) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colour
        this.alpha = alpha
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun fill(colour: Int, alpha: Int = OPAQUE) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colour
        this.alpha = alpha
    }
}

private class Poster(val headline: String, val caption: String?, val draw: (Canvas, RectF) -> Unit)

private fun poster(card: ShareCard, ink: Ink): Poster = when (card) {
    is ShareCard.Area, is ShareCard.Summary -> error("Cards with hexagons are drawn on the map")

    is ShareCard.Explored -> Poster(
        "of your usual area is out of the fog",
        listOfNotNull(card.delta?.takeIf { it != 0 }?.let { if (it > 0) "Up $it% this period." else "Down ${-it}% this period." }, "Clear streets are the ones you walked.").joinToString(" "),
    ) { canvas, area -> drawRing(canvas, area, card.percent, ink) }

    is ShareCard.Journeys -> Poster(
        if (card.cities.size == 1) "Home turf: ${card.home}" else "${card.cities.size} cities, ${card.countries.size} ${ShareCard.plural(card.countries.size, "country", "countries")}",
        when {
            card.awayDays == 0 -> "A true local: every walk in ${card.home}"
            card.homeShare >= LOCAL_SHARE -> "Mostly local: ${card.homeShare}% of days in ${card.home}, ${card.awayDays} ${ShareCard.plural(card.awayDays, "day")} away"
            else -> "Explorer: ${card.awayDays} ${ShareCard.plural(card.awayDays, "day")} walking outside ${card.home}"
        },
    ) { canvas, area -> drawFlags(canvas, area, card, ink) }

    is ShareCard.Distance -> Poster(
        if (card.times < ABOUT_ONCE) "That is about ${card.landmark}" else String.format(Locale.US, "That is %.0f times %s", card.times, card.landmark),
        null,
    ) { canvas, area -> drawDistance(canvas, area, card, ink) }

    is ShareCard.Adventure -> Poster(
        String.format(Locale.US, "%.1f km, your longest walk", card.kilometres),
        listOfNotNull("${card.day.dayOfMonth} ${card.day.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}", card.minutes.takeIf { it > 0 }?.let(::duration)).joinToString(", "),
    ) { canvas, area -> drawPath(canvas, area, card.path, ink) }

    is ShareCard.BestDay -> Poster(
        "${card.newStreets} new streets in one day",
        "${card.date.dayOfMonth} ${card.date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${card.date.year}, your best day",
    ) { canvas, area -> drawCalendar(canvas, area, card, ink) }

    is ShareCard.Streak -> Poster("${card.days} days in a row with a walk", null) { canvas, area -> drawStreak(canvas, area, card.days, ink) }

    is ShareCard.Rhythm -> Poster(
        card.band.title,
        listOfNotNull("${card.bandShare}% of your distance ${card.band.phrase}.", card.day?.let { "${it.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} is your walking day." }).joinToString(" "),
    ) { canvas, area -> drawRhythm(canvas, area, card, ink) }

    is ShareCard.Pace -> Poster(
        when {
            card.averageKmh < RELAXED_KMH -> "Relaxed stroller"
            card.averageKmh < BRISK_KMH -> "Steady walker"
            else -> "Brisk walker"
        },
        String.format(Locale.US, "Fastest walk: %.1f km at %.1f km/h. A typical walking pace is about 5 km/h.", card.fastestKm, card.fastestKmh),
    ) { canvas, area -> drawGauge(canvas, area, card.averageKmh, ink) }
}

private fun drawPoster(canvas: Canvas, poster: Poster, title: String, ink: Ink) {
    canvas.drawColor(ink.background)
    canvas.drawRect(
        0f,
        0f,
        WIDTH.toFloat(),
        HEIGHT.toFloat(),
        Paint().apply { shader = RadialGradient(WIDTH / 2f, GLOW_Y, GLOW_RADIUS, intArrayOf(withAlpha(ink.accent, GLOW_ALPHA), withAlpha(ink.accent, 0)), null, Shader.TileMode.CLAMP) },
    )
    canvas.drawText(title, MARGIN, HEADER_Y, ink.text(HEADER_SIZE, ink.foreground, bold = true))
    canvas.drawText("Unwalked", WIDTH - MARGIN, HEADER_Y, ink.text(LABEL_SIZE, ink.muted, bold = true, align = Paint.Align.RIGHT))
    poster.draw(canvas, RectF(MARGIN, GRAPHIC_TOP, WIDTH - MARGIN, GRAPHIC_BOTTOM))
    val below = block(canvas, poster.headline, ink.text(HEADLINE_SIZE, ink.foreground, bold = true), MARGIN, HEADLINE_TOP, WIDTH - 2 * MARGIN, HEADLINE_LINES)
    poster.caption?.let { block(canvas, it, ink.text(CAPTION_SIZE, ink.muted, bold = false), MARGIN, below + CAPTION_GAP, WIDTH - 2 * MARGIN, CAPTION_LINES) }
}

private fun drawRing(canvas: Canvas, area: RectF, percent: Int, ink: Ink) {
    val radius = min(area.width(), area.height()) / 2 - RING_WIDTH
    val box = RectF(area.centerX() - radius, area.centerY() - radius, area.centerX() + radius, area.centerY() + radius)
    canvas.drawArc(box, 0f, FULL_TURN, false, ink.stroke(ink.line, RING_WIDTH))
    val sweep = FULL_TURN * percent.coerceIn(0, 100) / 100
    canvas.drawArc(box, -QUARTER_TURN, sweep, false, ink.stroke(ink.accent, RING_WIDTH * 2, SOFT_ALPHA))
    canvas.drawArc(box, -QUARTER_TURN, sweep, false, ink.stroke(ink.accent, RING_WIDTH))
    canvas.drawText("$percent%", area.centerX(), area.centerY() + RING_TEXT_SIZE / 3, ink.text(RING_TEXT_SIZE, ink.foreground, bold = true, align = Paint.Align.CENTER))
}

private fun drawFlags(canvas: Canvas, area: RectF, card: ShareCard.Journeys, ink: Ink) {
    val shown = card.countries.take(MAX_FLAGS)
    val columns = min(shown.size, FLAG_COLUMNS).coerceAtLeast(1)
    val rows = ceil(shown.size / columns.toFloat()).toInt()
    val names = card.cities.take(MAX_CITIES).joinToString(" · ")
    val namesHeight = CITY_SIZE * CITY_LINES * LINE_HEIGHT
    val top = area.top + (area.height() - rows * FLAG_CELL - namesHeight - FLAG_GAP) / 2
    val flagPaint = ink.text(FLAG_SIZE, ink.foreground, bold = false, align = Paint.Align.CENTER)
    shown.forEachIndexed { index, country ->
        val row = index / columns
        val inRow = if (row == rows - 1) shown.size - row * columns else columns
        val left = area.centerX() - inRow * FLAG_CELL / 2
        val x = left + (index % columns) * FLAG_CELL + FLAG_CELL / 2
        val y = top + row * FLAG_CELL + FLAG_CELL / 2
        canvas.drawCircle(x, y, FLAG_CELL / 2 - FLAG_PADDING, ink.fill(ink.panel))
        canvas.drawText(flag(country.code).ifEmpty { country.code }, x, y + FLAG_SIZE / 3, flagPaint)
    }
    block(canvas, names, ink.text(CITY_SIZE, ink.muted, bold = false), area.left, top + rows * FLAG_CELL + FLAG_GAP, area.width(), CITY_LINES, Layout.Alignment.ALIGN_CENTER)
}

private fun drawDistance(canvas: Canvas, area: RectF, card: ShareCard.Distance, ink: Ink) {
    canvas.drawText(String.format(Locale.US, "%.0f km", card.kilometres), area.centerX(), area.top + DISTANCE_TEXT_Y, ink.text(DISTANCE_TEXT_SIZE, ink.accent, bold = true, align = Paint.Align.CENTER))
    val shown = card.times.coerceAtMost(MAX_BARS.toDouble())
    val bars = ceil(shown).toInt().coerceAtLeast(1)
    val width = (area.width() - (bars - 1) * BAR_GAP) / bars
    val y = area.top + BARS_Y
    repeat(bars) { index ->
        val left = area.left + index * (width + BAR_GAP)
        canvas.drawRoundRect(RectF(left, y, left + width, y + BAR_HEIGHT), BAR_HEIGHT / 2, BAR_HEIGHT / 2, ink.fill(ink.line))
        val filled = (shown - index).coerceIn(0.0, 1.0).toFloat()
        if (filled > 0f) canvas.drawRoundRect(RectF(left, y, left + width * filled, y + BAR_HEIGHT), BAR_HEIGHT / 2, BAR_HEIGHT / 2, ink.fill(ink.accent))
    }
    val legend = if (card.times > MAX_BARS) "each bar is ${card.landmark}, the first $MAX_BARS shown" else "each bar is ${card.landmark}"
    block(canvas, legend, ink.text(CITY_SIZE, ink.muted, bold = false), area.left, y + BAR_HEIGHT + BAR_LEGEND_GAP, area.width(), CITY_LINES, Layout.Alignment.ALIGN_CENTER)
}

private fun drawPath(canvas: Canvas, area: RectF, path: List<LatLon>, ink: Ink) {
    val inner = RectF(area.left + PATH_INSET, area.top + PATH_INSET, area.right - PATH_INSET, area.bottom - PATH_INSET)
    val squeeze = cos(Math.toRadians(path.map { it.lat }.average()))
    val west = path.minOf { it.lon }
    val east = path.maxOf { it.lon }
    val south = path.minOf { it.lat }
    val north = path.maxOf { it.lat }
    val wide = ((east - west) * squeeze).coerceAtLeast(MIN_SPAN)
    val tall = (north - south).coerceAtLeast(MIN_SPAN)
    val scale = min(inner.width() / wide, inner.height() / tall)
    val dx = inner.left + (inner.width() - wide * scale).toFloat() / 2
    val dy = inner.top + (inner.height() - tall * scale).toFloat() / 2
    val points = path.map { (dx + ((it.lon - west) * squeeze * scale).toFloat()) to (dy + ((north - it.lat) * scale).toFloat()) }
    val shape = Path().apply {
        moveTo(points.first().first, points.first().second)
        points.zipWithNext().forEach { (from, to) -> quadTo(from.first, from.second, (from.first + to.first) / 2, (from.second + to.second) / 2) }
        lineTo(points.last().first, points.last().second)
    }
    canvas.drawPath(shape, ink.stroke(ink.accent, PATH_GLOW, SOFT_ALPHA))
    canvas.drawPath(shape, ink.stroke(ink.accent, PATH_WIDTH))
    listOf(points.first(), points.last()).forEach { canvas.drawCircle(it.first, it.second, PATH_DOT, ink.fill(ink.foreground)) }
}

private fun drawCalendar(canvas: Canvas, area: RectF, card: ShareCard.BestDay, ink: Ink) {
    val tile = RectF(area.centerX() - TILE_WIDTH / 2, area.centerY() - TILE_HEIGHT / 2, area.centerX() + TILE_WIDTH / 2, area.centerY() + TILE_HEIGHT / 2)
    canvas.drawRoundRect(tile, TILE_CORNER, TILE_CORNER, ink.fill(ink.panel))
    canvas.save()
    canvas.clipRect(tile.left, tile.top, tile.right, tile.top + TILE_BAND)
    canvas.drawRoundRect(tile, TILE_CORNER, TILE_CORNER, ink.fill(ink.accent))
    canvas.restore()
    val month = card.date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase(Locale.ENGLISH)
    canvas.drawText(month, tile.centerX(), tile.top + TILE_BAND / 2 + MONTH_SIZE / 3, ink.text(MONTH_SIZE, ink.onAccent, bold = true, align = Paint.Align.CENTER))
    canvas.drawText(card.date.dayOfMonth.toString(), tile.centerX(), tile.top + TILE_BAND + DAY_Y, ink.text(DAY_SIZE, ink.foreground, bold = true, align = Paint.Align.CENTER))
    canvas.drawText(card.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH), tile.centerX(), tile.bottom - WEEKDAY_BOTTOM, ink.text(CITY_SIZE, ink.muted, bold = false, align = Paint.Align.CENTER))
}

private fun drawStreak(canvas: Canvas, area: RectF, days: Int, ink: Ink) {
    val shown = days.coerceAtMost(MAX_DOTS)
    val rows = ceil(shown / WEEK.toFloat()).toInt()
    val top = area.centerY() - rows * DOT_CELL / 2
    val left = area.centerX() - WEEK * DOT_CELL / 2
    repeat(rows * WEEK) { index ->
        val x = left + (index % WEEK) * DOT_CELL + DOT_CELL / 2
        val y = top + (index / WEEK) * DOT_CELL + DOT_CELL / 2
        if (index < shown) {
            canvas.drawCircle(x, y, DOT_RADIUS * 1.5f, ink.fill(ink.accent, SOFT_ALPHA))
            canvas.drawCircle(x, y, DOT_RADIUS, ink.fill(ink.accent))
        } else {
            canvas.drawCircle(x, y, DOT_RADIUS, ink.stroke(ink.line, DOT_EDGE))
        }
    }
    if (days > MAX_DOTS) canvas.drawText("+${days - MAX_DOTS}", area.centerX(), top + rows * DOT_CELL + CITY_SIZE * 1.5f, ink.text(CITY_SIZE, ink.muted, bold = true, align = Paint.Align.CENTER))
}

private fun drawRhythm(canvas: Canvas, area: RectF, card: ShareCard.Rhythm, ink: Ink) {
    val week = card.byWeekday.takeIf { it.size == WEEK }
    val chartHeight = if (week == null) area.height() - AXIS_SPACE else (area.height() - 2 * AXIS_SPACE - CHART_GAP) / 2
    val hours = RectF(area.left, area.top, area.right, area.top + chartHeight)
    bars(canvas, hours, card.byHour, ink) { card.band.contains(it) }
    axis(canvas, hours, listOf("0", "6", "12", "18", "24"), spread = true, ink)
    week?.let {
        val days = RectF(area.left, hours.bottom + AXIS_SPACE + CHART_GAP, area.right, hours.bottom + AXIS_SPACE + CHART_GAP + chartHeight)
        bars(canvas, days, it, ink) { index -> card.day?.value == index + 1 }
        axis(canvas, days, DayOfWeek.entries.map { day -> day.getDisplayName(TextStyle.NARROW, Locale.ENGLISH) }, spread = false, ink)
    }
}

private fun bars(canvas: Canvas, box: RectF, values: List<Double>, ink: Ink, highlight: (Int) -> Boolean) {
    val most = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val slot = box.width() / values.size
    val width = slot * BAR_SHARE
    values.forEachIndexed { index, value ->
        val height = ((value / most) * box.height()).toFloat().coerceAtLeast(MIN_BAR)
        val left = box.left + index * slot + (slot - width) / 2
        canvas.drawRoundRect(RectF(left, box.bottom - height, left + width, box.bottom), width / 2, width / 2, ink.fill(if (highlight(index)) ink.accent else ink.line))
    }
}

private fun axis(canvas: Canvas, box: RectF, labels: List<String>, spread: Boolean, ink: Ink) {
    val paint = ink.text(AXIS_SIZE, ink.muted, bold = false, align = Paint.Align.CENTER)
    val y = box.bottom + AXIS_SIZE * 1.4f
    labels.forEachIndexed { index, label ->
        val x = if (spread) box.left + box.width() * index / (labels.size - 1) else box.left + box.width() * (index + 0.5f) / labels.size
        canvas.drawText(label, x, y, paint)
    }
}

private fun drawGauge(canvas: Canvas, area: RectF, kmh: Double, ink: Ink) {
    val radius = min(area.width() / 2, area.height() * GAUGE_HEIGHT_SHARE) - RING_WIDTH
    val centre = area.centerY() + radius / 2
    val box = RectF(area.centerX() - radius, centre - radius, area.centerX() + radius, centre + radius)
    canvas.drawArc(box, HALF_TURN, HALF_TURN, false, ink.stroke(ink.line, RING_WIDTH))
    val share = ((kmh - GAUGE_MIN) / (GAUGE_MAX - GAUGE_MIN)).toFloat().coerceIn(0f, 1f)
    canvas.drawArc(box, HALF_TURN, HALF_TURN * share, false, ink.stroke(ink.accent, RING_WIDTH * 2, SOFT_ALPHA))
    canvas.drawArc(box, HALF_TURN, HALF_TURN * share, false, ink.stroke(ink.accent, RING_WIDTH))
    canvas.drawText(String.format(Locale.US, "%.1f", kmh), area.centerX(), centre - GAUGE_TEXT_LIFT, ink.text(RING_TEXT_SIZE, ink.foreground, bold = true, align = Paint.Align.CENTER))
    canvas.drawText("km/h", area.centerX(), centre + CAPTION_SIZE, ink.text(CAPTION_SIZE, ink.muted, bold = false, align = Paint.Align.CENTER))
}

private fun drawMap(canvas: Canvas, card: ShareCard.Area, frame: MapFrame?, base: Bitmap?, height: Int, ink: Ink) {
    canvas.drawColor(ink.background)
    if (frame != null) {
        val map = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val mapCanvas = Canvas(map)
        mapCanvas.drawColor(ink.background)
        base?.let { mapCanvas.drawBitmap(it, null, Rect(0, 0, WIDTH, height), Paint(Paint.FILTER_BITMAP_FLAG)) }
        drawHexes(mapCanvas, frame, card, ink)
        canvas.drawBitmap(map, 0f, 0f, null)
        canvas.drawText("© OpenStreetMap, OpenFreeMap", WIDTH - MARGIN, (height - FADE).toFloat() - ATTRIBUTION_SIZE, ink.text(ATTRIBUTION_SIZE, ink.muted, bold = false, align = Paint.Align.RIGHT))
    }
    canvas.drawRect(
        0f,
        (height - FADE).toFloat(),
        WIDTH.toFloat(),
        height.toFloat(),
        Paint().apply { shader = LinearGradient(0f, (height - FADE).toFloat(), 0f, height.toFloat(), withAlpha(ink.background, 0), ink.background, Shader.TileMode.CLAMP) },
    )
    canvas.drawRect(0f, height.toFloat(), WIDTH.toFloat(), HEIGHT.toFloat(), ink.fill(ink.background))
}

private fun drawSummary(canvas: Canvas, card: ShareCard.Summary, frame: MapFrame?, base: Bitmap?, ink: Ink) {
    drawMap(canvas, card.area, frame, base, SUMMARY_MAP_HEIGHT, ink)
    val top = SUMMARY_MAP_HEIGHT.toFloat()
    canvas.drawText(card.title, MARGIN, top + TITLE_SIZE * 0.4f, ink.text(TITLE_SIZE, ink.foreground, bold = true))
    canvas.drawText("Unwalked", WIDTH - MARGIN, top + TITLE_SIZE * 0.4f, ink.text(LABEL_SIZE, ink.muted, bold = true, align = Paint.Align.RIGHT))
    val rhythm = card.highlights.filterIsInstance<ShareCard.Rhythm>().firstOrNull()
    rhythm?.let { found ->
        val line = listOfNotNull(found.band.title, found.day?.let { "${it.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}s" }).joinToString(" · ")
        canvas.drawText(line, MARGIN, top + SUBTITLE_Y, ink.text(LABEL_SIZE, ink.accent, bold = true))
    }
    val tiles = tiles(card)
    val width = (WIDTH - 2 * MARGIN - (TILE_COLUMNS - 1) * TILE_GAP) / TILE_COLUMNS
    val first = top + if (rhythm == null) TILES_Y - SUBTITLE_SPACE else TILES_Y
    tiles.forEachIndexed { index, (value, label) ->
        val left = MARGIN + (index % TILE_COLUMNS) * (width + TILE_GAP)
        val y = first + (index / TILE_COLUMNS) * (SUMMARY_TILE_HEIGHT + TILE_GAP)
        canvas.drawRoundRect(RectF(left, y, left + width, y + SUMMARY_TILE_HEIGHT), SUMMARY_TILE_CORNER, SUMMARY_TILE_CORNER, ink.fill(ink.panel, TILE_ALPHA))
        canvas.drawText(value, left + TILE_PADDING, y + TILE_VALUE_Y, ink.text(TILE_VALUE_SIZE, ink.accent, bold = true))
        block(canvas, label, ink.text(TILE_LABEL_SIZE, ink.muted, bold = false), left + TILE_PADDING, y + TILE_LABEL_Y, width - 2 * TILE_PADDING, 2)
    }
}

private fun tiles(card: ShareCard.Summary): List<Pair<String, String>> {
    val area = card.area
    val tiles = mutableListOf(
        area.newStreets.toString() to "new ${ShareCard.plural(area.newStreets, "street")}",
        area.newPlaces.toString() to "new ${ShareCard.plural(area.newPlaces, "place")}",
        String.format(Locale.US, "%.0f km", area.walkedKm) to "walked",
    )
    card.highlights.forEach { highlight ->
        when (highlight) {
            is ShareCard.Explored -> tiles += "${highlight.percent}%" to "of your area explored"
            is ShareCard.Journeys -> tiles += highlight.cities.size.toString() to "${ShareCard.plural(highlight.cities.size, "city", "cities")} in ${highlight.countries.size} ${ShareCard.plural(highlight.countries.size, "country", "countries")}"
            is ShareCard.Adventure -> tiles += String.format(Locale.US, "%.1f km", highlight.kilometres) to "longest walk"
            is ShareCard.BestDay -> tiles += highlight.newStreets.toString() to "streets on ${highlight.date.dayOfMonth} ${highlight.date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
            is ShareCard.Streak -> tiles += highlight.days.toString() to "days in a row"
            is ShareCard.Pace -> tiles += String.format(Locale.US, "%.1f", highlight.averageKmh) to "km/h on average"
            else -> Unit
        }
    }
    return tiles.take(MAX_TILES)
}

private fun drawArea(canvas: Canvas, card: ShareCard.Area, frame: MapFrame?, base: Bitmap?, ink: Ink) {
    drawMap(canvas, card, frame, base, MAP_HEIGHT, ink)
    val top = MAP_HEIGHT.toFloat()
    canvas.drawText(card.title, MARGIN, top + TITLE_SIZE * 0.4f, ink.text(TITLE_SIZE, ink.foreground, bold = true))
    canvas.drawText("Unwalked", WIDTH - MARGIN, top + TITLE_SIZE * 0.4f, ink.text(LABEL_SIZE, ink.muted, bold = true, align = Paint.Align.RIGHT))
    val stats = listOf(
        card.newStreets.toString() to "new streets",
        card.newPlaces.toString() to "new places",
        String.format(Locale.US, "%.0f km", card.walkedKm) to "walked",
    )
    val column = (WIDTH - 2 * MARGIN) / stats.size
    stats.forEachIndexed { index, (value, label) ->
        val x = MARGIN + index * column
        canvas.drawText(value, x, top + VALUE_OFFSET, ink.text(VALUE_SIZE, ink.accent, bold = true))
        canvas.drawText(label, x, top + LABEL_OFFSET, ink.text(LABEL_SIZE, ink.muted, bold = false))
    }
}

private fun drawHexes(canvas: Canvas, frame: MapFrame, card: ShareCard.Area, ink: Ink) {
    val fill = ink.fill(ink.accent)
    val edge = ink.stroke(ink.accent, EDGE_WIDTH)
    card.hexes.forEach { hex ->
        val path = Path()
        hex.outline.forEachIndexed { index, point ->
            val at = frame.place(point)
            if (index == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
        }
        path.close()
        fill.alpha = alpha(FILL_ALPHA_MIN, FILL_ALPHA_MAX, hex.weight)
        edge.alpha = alpha(EDGE_ALPHA_MIN, EDGE_ALPHA_MAX, hex.weight)
        canvas.drawPath(path, fill)
        canvas.drawPath(path, edge)
    }
}

private fun block(canvas: Canvas, text: String, paint: TextPaint, left: Float, top: Float, width: Float, lines: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): Float {
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint.apply { textAlign = Paint.Align.LEFT }, width.toInt())
        .setAlignment(align)
        .setMaxLines(lines)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()
    canvas.save()
    canvas.translate(left, top)
    layout.draw(canvas)
    canvas.restore()
    return top + layout.height
}

private fun flag(code: String): String =
    if (code.length == 2 && code.all { it in 'A'..'Z' }) code.map { Character.toChars(REGIONAL_A + (it - 'A')).concatToString() }.joinToString("") else ""

private fun duration(minutes: Int) = if (minutes < HOUR) "$minutes min" else "${minutes / HOUR} h" + if (minutes % HOUR > 0) " ${minutes % HOUR} min" else ""

private fun alpha(least: Int, most: Int, weight: Float): Int = (least + (most - least) * weight).toInt()

private fun withAlpha(colour: Int, alpha: Int): Int = (colour and RGB) or (alpha shl ALPHA_SHIFT)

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
private const val SUMMARY_MAP_HEIGHT = 600
private const val SUMMARY_INSET = 40f
private const val SUBTITLE_Y = 80f
private const val SUBTITLE_SPACE = 50f
private const val TILES_Y = 120f
private const val TILE_COLUMNS = 3
private const val MAX_TILES = 9
private const val TILE_GAP = 20f
private const val SUMMARY_TILE_HEIGHT = 186f
private const val SUMMARY_TILE_CORNER = 32f
private const val TILE_ALPHA = 200
private const val TILE_PADDING = 28f
private const val TILE_VALUE_Y = 76f
private const val TILE_VALUE_SIZE = 56f
private const val TILE_LABEL_Y = 98f
private const val TILE_LABEL_SIZE = 28f
private const val INSET = 120f
private const val DENSITY = 2.5f
private const val FILL_ALPHA_MIN = 25
private const val FILL_ALPHA_MAX = 190
private const val EDGE_ALPHA_MIN = 70
private const val EDGE_ALPHA_MAX = 230
private const val EDGE_WIDTH = 3f
private const val FADE = 140
private const val MARGIN = 64f
private const val TITLE_SIZE = 56f
private const val VALUE_SIZE = 64f
private const val LABEL_SIZE = 32f
private const val ATTRIBUTION_SIZE = 22f
private const val VALUE_OFFSET = 150f
private const val LABEL_OFFSET = 200f
private const val HEADER_Y = 130f
private const val HEADER_SIZE = 48f
private const val GLOW_Y = 420f
private const val GLOW_RADIUS = 760f
private const val GLOW_ALPHA = 0x38
private const val GRAPHIC_TOP = 210f
private const val GRAPHIC_BOTTOM = 920f
private const val HEADLINE_TOP = 980f
private const val HEADLINE_SIZE = 64f
private const val HEADLINE_LINES = 2
private const val CAPTION_SIZE = 38f
private const val CAPTION_LINES = 3
private const val CAPTION_GAP = 20f
private const val LINE_HEIGHT = 1.3f
private const val RING_WIDTH = 52f
private const val RING_TEXT_SIZE = 170f
private const val FULL_TURN = 360f
private const val HALF_TURN = 180f
private const val QUARTER_TURN = 90f
private const val SOFT_ALPHA = 50
private const val OPAQUE = 255
private const val MAX_FLAGS = 12
private const val FLAG_COLUMNS = 4
private const val FLAG_CELL = 200f
private const val FLAG_PADDING = 14f
private const val FLAG_SIZE = 110f
private const val FLAG_GAP = 40f
private const val MAX_CITIES = 6
private const val CITY_SIZE = 36f
private const val CITY_LINES = 2
private const val DISTANCE_TEXT_Y = 260f
private const val DISTANCE_TEXT_SIZE = 180f
private const val MAX_BARS = 10
private const val BARS_Y = 400f
private const val BAR_HEIGHT = 40f
private const val BAR_GAP = 14f
private const val BAR_LEGEND_GAP = 40f
private const val PATH_INSET = 40f
private const val PATH_GLOW = 40f
private const val PATH_WIDTH = 12f
private const val PATH_DOT = 16f
private const val MIN_SPAN = 1e-5
private const val TILE_WIDTH = 460f
private const val TILE_HEIGHT = 540f
private const val TILE_CORNER = 56f
private const val TILE_BAND = 150f
private const val MONTH_SIZE = 64f
private const val DAY_SIZE = 260f
private const val DAY_Y = 270f
private const val WEEKDAY_BOTTOM = 44f
private const val WEEK = 7
private const val MAX_DOTS = 28
private const val DOT_CELL = 120f
private const val DOT_RADIUS = 36f
private const val DOT_EDGE = 4f
private const val AXIS_SPACE = 60f
private const val AXIS_SIZE = 30f
private const val CHART_GAP = 70f
private const val BAR_SHARE = 0.62f
private const val MIN_BAR = 8f
private const val GAUGE_HEIGHT_SHARE = 0.75f
private const val GAUGE_TEXT_LIFT = 40f
private const val GAUGE_MIN = 2.0
private const val GAUGE_MAX = 7.0
private const val RELAXED_KMH = 4.0
private const val BRISK_KMH = 5.5
private const val LOCAL_SHARE = 80
private const val ABOUT_ONCE = 1.5
private const val REGIONAL_A = 0x1F1E6
private const val HOUR = 60
private const val RGB = 0x00FFFFFF
private const val ALPHA_SHIFT = 24
private const val BOLD_WEIGHT = 700
private const val REGULAR_WEIGHT = 400
private const val START_QUALITY = 88
private const val MIN_QUALITY = 40
private const val QUALITY_STEP = 8
private const val MAX_BYTES = 300 * 1024

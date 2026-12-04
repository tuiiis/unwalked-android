package lt.unwalked.feature.intro

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import lt.unwalked.core.ui.components.colorOf
import lt.unwalked.core.ui.theme.LocalPalette
import lt.unwalked.core.ui.theme.PaletteColors
import lt.unwalked.domain.recommendation.Interest

data class IntroProgress(val page: Float, val walked: Float, val found: Float, val locked: Float, val swap: Float)

fun Interest.introColor(palette: PaletteColors): Color = palette.colorOf(group)

@Composable
fun IntroMap(progress: () -> IntroProgress, chosen: Set<Interest>, reach: Pair<Int, Int>, focusY: Float, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(0f, 1f, infiniteRepeatable(tween(PULSE_MILLIS, easing = LinearEasing), RepeatMode.Restart), label = "pulse")
    val city = remember {
        Path().apply {
            IntroCity.streets.forEach { (a, b) ->
                moveTo(a.x, a.y)
                lineTo(b.x, b.y)
            }
        }
    }
    val loopLength = remember { IntroCity.length(IntroCity.loop) }
    val walkLengths = remember { IntroCity.walks.map(IntroCity::length) }
    Canvas(modifier.clipToBounds()) {
        val now = progress()
        val weight = { page: Int -> (1f - abs(now.page - page)).coerceIn(0f, 1f) }
        val locked = now.locked * weight(LOCK_PAGE)
        val cameras = listOf(
            Camera(Offset(IntroCity.WIDTH / 2, 330f), lerp(1.9f, 1f, now.walked)),
            Camera(Offset(160f, 250f), 1f),
            Camera(Offset(150f, 300f), lerp(1f, PHONE_ZOOM, now.locked)),
            Camera(Offset(150f, 260f), 0.8f),
            reachCamera(IntroCity.REACHES - 1, chosen),
        )
        val index = now.page.toInt().coerceIn(0, cameras.lastIndex)
        val camera = cameras[index].towards(cameras[minOf(index + 1, cameras.lastIndex)], now.page - index)
        val unit = minOf(size.width / IntroCity.WIDTH, size.height / MIN_HEIGHT) * camera.zoom
        withTransform({
            translate(size.width / 2, size.height * focusY)
            scale(unit, unit, Offset.Zero)
            translate(-camera.centre.x, -camera.centre.y)
        }) {
            val phone = phone(camera.centre)
            val drawCity = {
                drawPath(city, palette.line.copy(alpha = if (palette.isDark) 0.55f else 0.7f), style = line(3f))
                glowingWalks(palette, now, walkLengths, alpha = 1f - 0.5f * weight(1) - 0.5f * maxOf(weight(INTEREST_PAGE), weight(LENGTH_PAGE)))
            }
            if (locked > 0f) {
                drawPhoneShadow(phone, palette.nature.copy(alpha = locked * (0.05f + 0.025f * sin(pulse * 2 * PI).toFloat())))
                clipPath(phone) { drawCity() }
                outsidePhone(phone, camera.centre, palette.background.copy(alpha = locked), drawCity, 1f - locked)
                drawPath(phone, palette.foreground.copy(alpha = locked), style = Stroke(6f))
                lock(camera.centre, palette, ((locked - 0.55f) / 0.45f).coerceIn(0f, 1f))
            } else {
                drawCity()
            }
            if (weight(1) > 0f) discovery(palette, loopLength, now.found, pulse, weight(1))
            if (weight(INTEREST_PAGE) > 0f) interests(palette, chosen, pulse, weight(INTEREST_PAGE))
            if (weight(LENGTH_PAGE) > 0f) reach(palette, chosen, reach, now.swap, pulse, weight(LENGTH_PAGE))
        }
        val lift = QUESTION_LIFT * maxOf(weight(INTEREST_PAGE), weight(LENGTH_PAGE))
        drawRect(
            Brush.verticalGradient(
                0f to palette.background.copy(alpha = 0.75f),
                0.14f to Color.Transparent,
                (focusY + 0.12f - lift) to Color.Transparent,
                (focusY + 0.3f - lift) to palette.background,
            ),
        )
    }
}

private fun reachCamera(reach: Int, chosen: Set<Interest>): Camera {
    val (centre, size) = IntroCity.frame(IntroCity.walk(reach, chosen).points)
    return Camera(centre, minOf(REACH_ZOOM, REACH_WIDTH / (size.width + REACH_MARGIN), REACH_HEIGHT / (size.height + REACH_MARGIN)))
}

private data class Camera(val centre: Offset, val zoom: Float) {
    fun towards(next: Camera, share: Float) = Camera(centre + (next.centre - centre) * share, lerp(zoom, next.zoom, share))
}

private fun line(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun path(points: List<Offset>) = Path().apply {
    points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
}

private fun DrawScope.glow(points: List<Offset>, color: Color, core: Color, alpha: Float, width: Float) {
    val path = path(points)
    for (step in GLOW_STEPS downTo 1) drawPath(path, color.copy(alpha = 0.1f * alpha), style = line(width + step * 3.5f))
    drawPath(path, color.copy(alpha = alpha), style = line(width + 1.5f))
    drawPath(path, core.copy(alpha = alpha), style = line(width * 0.6f))
}

private fun DrawScope.light(at: Offset, radius: Float, color: Color, alpha: Float = 1f) {
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.5f * alpha), Color.Transparent), at, radius * 3), radius * 3, at)
    drawCircle(color.copy(alpha = alpha), radius, at)
}

private fun DrawScope.glowingWalks(palette: PaletteColors, now: IntroProgress, lengths: List<Float>, alpha: Float) {
    var left = now.walked * lengths.sum()
    val core = if (palette.isDark) palette.heat.last() else palette.accent
    IntroCity.walks.forEachIndexed { i, walk ->
        if (left > 0f) {
            val shown = IntroCity.cut(walk, left)
            glow(shown, palette.accent, core, alpha, 3f)
            if (left < lengths[i]) light(shown.last(), 5f, palette.foreground)
        }
        left -= lengths[i]
    }
}

private fun DrawScope.discovery(palette: PaletteColors, length: Float, found: Float, pulse: Float, alpha: Float) {
    val walked = found * length
    if (walked <= 0f) return
    val shown = IntroCity.cut(IntroCity.loop, walked)
    glow(shown, palette.route, palette.route, alpha, 4f)
    IntroCity.pins.take(LOOP_PINS).forEach { pin ->
        val at = IntroCity.length(IntroCity.loop.take(IntroCity.loop.indexOf(pin.at) + 1))
        val size = ((walked - at) / POP_LENGTH).coerceIn(0f, 1f)
        if (size > 0f) {
            val color = pin.interest.introColor(palette)
            drawCircle(color.copy(alpha = (1f - pulse) * 0.6f * alpha), (9f + 16f * pulse) * size, pin.at, style = Stroke(2f))
            light(pin.at, 8f * size, color, alpha)
        }
    }
    if (found < 1f) light(shown.last(), 5f, palette.foreground, alpha)
}

private fun DrawScope.interests(palette: PaletteColors, chosen: Set<Interest>, pulse: Float, alpha: Float) {
    IntroCity.pins.forEachIndexed { i, pin -> pinLight(pin, if (pin.interest in chosen) 1f else 0f, i, palette, pulse, alpha) }
}

private fun DrawScope.reach(palette: PaletteColors, chosen: Set<Interest>, reach: Pair<Int, Int>, swap: Float, pulse: Float, alpha: Float) {
    val (from, to) = reach
    val shares = mapOf(from to 1f - swap, to to swap).filterValues { it > 0f }
    shares.forEach { (index, share) -> glow(IntroCity.walk(index, chosen).points, palette.route, palette.route, alpha * share, 4f) }
    val passed = shares.map { (index, share) -> IntroCity.passed(index, chosen) to share }
    IntroCity.pins.forEachIndexed { i, pin ->
        pinLight(pin, passed.sumOf { (pins, share) -> if (pin in pins) share.toDouble() else 0.0 }.toFloat(), i, palette, pulse, alpha)
    }
}

private fun DrawScope.pinLight(pin: IntroPin, on: Float, index: Int, palette: PaletteColors, pulse: Float, alpha: Float) {
    val color = pin.interest.introColor(palette)
    if (on < 1f) drawCircle(color.copy(alpha = 0.35f * alpha * (1f - on)), 4f, pin.at)
    if (on > 0f) light(pin.at, (8f + 1.2f * sin((pulse + index * 0.13f) * 2 * PI).toFloat()) * lerp(0.5f, 1f, on), color, alpha * on)
}

private fun phone(centre: Offset) = Path().apply {
    addRoundRect(RoundRect(Rect(centre - Offset(PHONE_WIDTH / 2, PHONE_HEIGHT / 2), Size(PHONE_WIDTH, PHONE_HEIGHT)), CornerRadius(46f)))
}

private fun DrawScope.drawPhoneShadow(phone: Path, color: Color) {
    for (step in SHADOW_STEPS downTo 1) drawPath(phone, color, style = line(step * 6f))
}

private fun DrawScope.outsidePhone(phone: Path, centre: Offset, cover: Color, drawCity: () -> Unit, shown: Float) {
    if (shown <= 0f) return
    clipPath(phone, ClipOp.Difference) {
        drawCity()
        drawCircle(cover, COVER_RADIUS, centre)
    }
}

private fun DrawScope.lock(centre: Offset, palette: PaletteColors, shown: Float) {
    if (shown <= 0f) return
    scale(1.7f * shown, centre) {
        drawArc(palette.nature, 180f, 180f, false, centre + Offset(-19f, -33f), Size(38f, 38f), style = Stroke(9f))
        drawRoundRect(palette.nature, centre + Offset(-32f, -14f), Size(64f, 50f), CornerRadius(12f))
        drawCircle(palette.background, 7f, centre + Offset(0f, 11f))
    }
}

private const val MIN_HEIGHT = 420f
private const val PULSE_MILLIS = 1_800
private const val GLOW_STEPS = 4
private const val SHADOW_STEPS = 9
private const val QUESTION_LIFT = 0.12f
private const val LOOP_PINS = 4
private const val REACH_ZOOM = 0.9f
private const val REACH_WIDTH = 230f
private const val REACH_HEIGHT = 290f
private const val REACH_MARGIN = 50f
private const val POP_LENGTH = 30f
private const val LOCK_PAGE = 2
private const val INTEREST_PAGE = 3
private const val LENGTH_PAGE = 4
private const val PHONE_ZOOM = 0.55f
private const val PHONE_WIDTH = 240f
private const val PHONE_HEIGHT = 420f
private const val COVER_RADIUS = 1_500f

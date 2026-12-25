package pro.depworks.frostmost.ui.main.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

private const val WIDTH = 411f
private const val CENTER = WIDTH / 2
private const val STONES = 15
private const val WATER_LEVEL = 229f

/**
 * "Bridge", the default: stones come from both banks and the medallion with the logo is the keystone, which
 * settles only after the server has answered. The mountains and the banks go on to the sides of a wide window.
 */
internal class BridgeScene(width: Float, height: Float) : SceneDrawing {
    private class Shape(val path: Path, val quiet: Float, val light: Float)

    /** A stone of the bridge; [order] is the share of the link at which it begins to fall into place. */
    private class Stone(val path: Path, val quiet: Float, val light: Float, val order: Float, val side: Float)

    private val units = sceneVisibleUnits(HomeSceneKind.BRIDGE, height)
    // In a low place the mountains give way, the bridge does not.
    private val peak = min(1f, (units - 64f) / 168f)
    private val spread = sqrt(peak)
    private val unit = min(height / units, width / 330f)
    private val margin = (width / unit - WIDTH) / 2
    private val left = width / 2 - CENTER * unit
    private val top = height - SCENE_UNITS * unit

    private val back = buildList {
        val repeats = ceil(margin / WIDTH).toInt()
        for (i in -repeats..repeats) {
            val shift = i * WIDTH
            mountain(30f + shift, 178f, 96f, 168f, 0.075f, 0.07f)
            mountain(118f + shift, 178f, 118f, 176f, 0.075f, 0.07f)
            mountain(300f + shift, 178f, 124f, 184f, 0.075f, 0.07f)
            mountain(392f + shift, 178f, 92f, 150f, 0.075f, 0.07f)
            if (i != 0) mountain(205f + shift, 186f, 140f, 236f, 0.12f, 0f)
        }
        mountain(CENTER, 190f, 168f, 262f, 0.13f, 0.02f)
        polygon(0.1f, -0.1f, 84f, 184f, 327f, 184f, 327f, 232f, 84f, 232f)
    }
    private val banks = buildList { bank(mirrored = false); bank(mirrored = true) }
    private val stones = buildList {
        for (i in 0 until STONES step 2) {
            if (i == STONES / 2) continue
            val c = share(i)
            val x = CENTER + c * 97f
            val bottom = WATER_LEVEL - sqrt(max(0f, 1 - ((x - CENTER) / 101f).let { it * it })) * 45f
            if (bottom - 178f > 4f) {
                stone(c, 0.38f, 0.3f, x - 2.2f, 178f, x + 2.2f, 178f, x + 2.2f, bottom + 2f, x - 2.2f, bottom + 2f)
            }
        }
        for (i in 0 until STONES) {
            val from = PI.toFloat() * i / STONES + 0.012f
            val to = PI.toFloat() * (i + 1) / STONES - 0.012f
            stone(
                share(i), if (i % 2 == 1) 0.46f else 0.54f, if (i % 2 == 1) 0.42f else 0.52f,
                arcX(from, 101f), arcY(from, 45f), arcX(to, 101f), arcY(to, 45f),
                arcX(to, 88f), arcY(to, 33f), arcX(from, 88f), arcY(from, 33f),
            )
        }
        val slab = 227f / STONES
        for (i in 0 until STONES) {
            val x = 92f + i * slab
            stone(share(i), 0.62f, 0.66f, x + 0.5f, 171f, x + slab - 0.5f, 171f, x + slab - 0.5f, 178f, x + 0.5f, 178f)
        }
    }
    private val plan = Path().apply {
        arcTo(androidx.compose.ui.geometry.Rect(CENTER - 101f, WATER_LEVEL - 45f, CENTER + 101f, WATER_LEVEL + 45f), 180f, 180f, true)
        moveTo(92f, 176f)
        lineTo(319f, 176f)
    }
    private val planStroke = Stroke(1.4f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f)))
    // A low place shows less sky. The light shrinks with it: cut off, it would end in a straight line.
    private val skyTop = SCENE_UNITS - units
    private val skyLevel = max(108f, skyTop + 48f)
    private val sky = SceneGlow(200f, min(106f, skyLevel - skyTop), 0.75f)
    private val lamp = SceneGlow(17f, 17f, 0.75f)
    private val runner = SceneGlow(20f, 20f, 0.75f)
    private val hover = max(132f, SCENE_UNITS - units + 20f)

    override fun DrawScope.draw(frame: SceneFrame, ink: SceneInk) = withTransform({
        translate(left, top)
        scale(unit, unit, Offset.Zero)
    }) {
        val lit = frame.lit
        with(sky) { draw(CENTER, skyLevel, lit * 0.85f) }
        back.forEach { drawPath(it.path, ink.tone(it.quiet, it.light, lit)) }
        drawRect(ink.tone(0.17f, -0.22f, lit), Offset(-margin - 4f, 228f), Size(WIDTH + 2 * margin + 8f, 26f))
        val ripple = ink.tone(0.06f, 0.22f, lit)
        for (i in RIPPLES.indices step 3) {
            drawRoundRect(ripple, Offset(RIPPLES[i], RIPPLES[i + 1]), Size(RIPPLES[i + 2], 1.6f), CornerRadius(0.8f))
        }
        drawPath(plan, ink.tone(0.42f, 0.45f, lit), alpha = (1 - frame.link) * 0.9f, style = planStroke)

        val laid = frame.link * 1.14f
        stones.forEach {
            val v = ((laid - it.order) / 0.14f).coerceIn(0f, 1f)
            if (v > 0f) translateBy((1 - v) * -5f * it.side, -(1 - easeOutCubic(v)) * 18f) {
                drawPath(it.path, ink.tone(it.quiet, it.light, lit), alpha = v)
            }
        }
        banks.forEach { drawPath(it.path, ink.tone(it.quiet, it.light, lit)) }
        for (x in LAMPS) {
            with(lamp) { draw(x, 157f, lit) }
            drawRoundRect(ink.tone(0.6f, 0.5f, lit), Offset(x - 1.1f, 158f), Size(2.2f, 16f), CornerRadius(1f))
            drawCircle(ink.tone(0.62f, 1f, lit), 3.6f, Offset(x, 157f))
        }
        if (frame.error > 0f) {
            val gap = max((1 - (laid - 0.02f).coerceIn(0f, 1f)) * 113f, 10f)
            val color = ink.error(frame.danger)
            drawCircle(color, 4.2f, Offset(CENTER - gap, 174f), frame.error)
            drawCircle(color, 4.2f, Offset(CENTER + gap, 174f), frame.error)
        }
        if (frame.spark > 0f && frame.spark < 1f) {
            val alpha = sqrt(sin(frame.spark * PI.toFloat()))
            val x = mix(60f, 351f, frame.spark)
            with(runner) { draw(x, 167f, alpha) }
            drawCircle(Color.White, 3.4f, Offset(x, 167f), alpha)
        }
        val settled = ((frame.link - 0.9f) / 0.1f).coerceIn(0f, 1f)
        val bob = frame.busy * sin(frame.time * 2.6f) * 3f * min(1f, peak + 0.3f)
        with(ink) {
            medallion(
                Offset(CENTER, mix(hover, 178f, easeOutCubic(settled)) + bob), 15f,
                rotation = frame.error * -11f,
                scale = mix(0.94f, 1f, settled),
                alpha = mix(0.94f, 1f, settled),
            )
        }
    }

    private fun MutableList<Shape>.polygon(quiet: Float, light: Float, vararg points: Float) {
        add(Shape(polygonPath(points), quiet, light))
    }

    private fun MutableList<Stone>.stone(c: Float, quiet: Float, light: Float, vararg points: Float) {
        add(Stone(polygonPath(points), quiet, light, 1 - abs(c), sign(c)))
    }

    /** A faceted peak with its top at ([x], [base] - [fullHeight]), lowered with the rest of the range. */
    private fun MutableList<Shape>.mountain(x: Float, base: Float, fullHeight: Float, fullWidth: Float, quiet: Float, light: Float) {
        val h = fullHeight * peak
        val w = fullWidth * spread
        val y = base - h
        val ridge = floatArrayOf(x + 0.09f * w, base, x - 0.03f * w, base - 0.38f * h, x + 0.05f * w, base - 0.64f * h)
        polygon(quiet, light, x, y, x - w / 2, base, *ridge)
        polygon(quiet * 1.75f, light - 0.09f, x, y, x + w / 2, base, *ridge)
        polygon(
            quiet * 0.45f, light + 0.2f, x, y, x - w / 2 * 0.30f, y + h * 0.30f,
            x - 0.075f * w, base - 0.755f * h, x - 0.03f * w, base - 0.66f * h, x + 0.05f * w, base - 0.64f * h,
        )
        polygon(
            quiet * 0.8f, light + 0.1f, x, y, x + w / 2 * 0.26f, y + h * 0.26f,
            x + 0.085f * w, base - 0.70f * h, x + 0.05f * w, base - 0.64f * h,
        )
    }

    private fun MutableList<Shape>.bank(mirrored: Boolean) {
        fun at(x: Float) = if (mirrored) WIDTH - x else x
        val far = at(-margin - 4f)
        polygon(
            0.3f, -0.34f, far, 174f, at(92f), 174f, at(100f), 190f, at(96f), 208f, at(106f), 226f, at(104f), 256f, far, 256f,
        )
        polygon(0.2f, -0.12f, far, 174f, at(92f), 174f, at(95f), 180f, far, 180f)
    }

    private fun polygonPath(points: FloatArray) = Path().apply {
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
        close()
    }

    /** Where stone [i] stands between the left bank (-1) and the right one (1). */
    private fun share(i: Int): Float = (i + 0.5f) / STONES * 2 - 1
    private fun arcX(angle: Float, radius: Float) = CENTER - cos(angle) * radius
    private fun arcY(angle: Float, radius: Float) = WATER_LEVEL - sin(angle) * radius

    private companion object {
        val LAMPS = floatArrayOf(88f, 323f)
        /** x, y and width of each. */
        val RIPPLES = floatArrayOf(150f, 236f, 70f, 232f, 236f, 34f, 176f, 242f, 92f, 128f, 247f, 40f, 262f, 246f, 30f)
    }
}

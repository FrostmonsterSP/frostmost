package pro.depworks.frostmost.ui.main.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** The height of the box a ray's brush is made for; each ray is stretched from it. */
private const val RAY_BOX = 100f

/** "Aurora": points grow into rays; at a break the rays in the middle go out. */
internal class AuroraScene(width: Float, private val height: Float) : SceneDrawing {
    private class Ray(val x: Float, val color: Int, val base: Float, val reach: Float, val fromCenter: Float)

    private val unit = height / sceneVisibleUnits(HomeSceneKind.AURORA, height)
    private val middle = width / 2
    private val rays = buildList {
        val step = 7.6f * unit
        val count = ceil(width / step).toInt()
        for (i in 0..count) {
            val x = middle + (i - count / 2f) * step
            val color = floor((sin((x - middle) / (88f * unit)) * 0.5f + 0.5f) * 3.99f).toInt()
            add(Ray(x, color, horizon(x), reach(x), abs(x - middle) / unit))
        }
    }
    private val half = width / 2
    private val nearHill = hill(width) { height - 16f * unit - 8f * unit * sin((it - middle) / (95f * unit) - 0.7f) }
    private val farHill = hill(width) { horizon(it) + 7f * unit }
    private val brushes = arrayOfNulls<Brush>(4)
    private var brushesLit = -1f
    private var brushesInk: SceneInk? = null

    private fun horizon(x: Float) =
        height - 46f * unit - 13f * unit * sin((x - middle) / (150f * unit) + 1.2f) + 5f * unit * sin((x - middle) / (61f * unit))

    private fun reach(x: Float): Float {
        val z = (x - middle) / unit
        return unit * (58f + 86f * (0.5f + 0.5f * sin(z * 0.021f + 0.9f)) * (0.62f + 0.38f * sin(z * 0.0523f + 2f)) + 24f * sin(z * 0.11f))
    }

    private inline fun hill(width: Float, y: (Float) -> Float) = Path().apply {
        moveTo(-2f, height + 2f)
        var x = -2f
        while (x <= width + 4f) {
            lineTo(x, y(x))
            x += 6f
        }
        lineTo(width + 2f, height + 2f)
        close()
    }

    override fun DrawScope.draw(frame: SceneFrame, ink: SceneInk) {
        // The brushes change only while the page fills with colour.
        if (brushesLit != frame.lit || brushesInk !== ink) {
            for (i in brushes.indices) {
                brushes[i] = Brush.verticalGradient(
                    0f to ink.ray(i, 0, frame.lit), 0.45f to ink.ray(i, 1, frame.lit), 1f to ink.ray(i, 2, frame.lit),
                    startY = 0f, endY = RAY_BOX,
                )
            }
            brushesLit = frame.lit
            brushesInk = ink
        }
        val mark = if (frame.error > 0.5f) SolidColor(ink.error(frame.danger)) else null
        val grown = frame.link.pow(2.1f)
        val alpha = mix(mix(0.7f, 1f, frame.link), 1f, frame.lit)
        val radius = 1.9f * unit
        rays.forEach { ray ->
            val gap = frame.error * (1 - (ray.fromCenter - 34f) / 16f).coerceIn(0f, 1f)
            val crest = max(0f, sin(frame.time * 3.4f - ray.fromCenter / 34f))
            val wave = frame.busy * crest * crest
            val light = if (frame.spark > 0f && frame.spark < 1f) {
                (1 - abs(frame.spark * 1.3f - ray.fromCenter * unit / half - 0.1f) / 0.16f).coerceIn(0f, 1f)
            } else 0f
            val h = max(4.6f * unit, ray.reach * grown * (1 - gap) * (1 + light * 0.16f) + wave * 46f * unit * (1 - grown * 0.6f))
            withTransform({
                translate(ray.x - radius, ray.base - h)
                scale(1f, h / RAY_BOX, Offset.Zero)
            }) {
                drawRoundRect(
                    mark?.takeIf { gap > 0.5f } ?: brushes[ray.color]!!,
                    Offset.Zero, Size(radius * 2, RAY_BOX), CornerRadius(radius, radius * RAY_BOX / h), alpha,
                )
            }
        }
        drawPath(farHill, ink.tone(0.17f, -0.2f, frame.lit))
        drawPath(nearHill, ink.tone(0.27f, -0.36f, frame.lit))
        with(ink) { medallion(Offset(middle, horizon(middle) - 16f * unit), 24f * unit) }
    }
}

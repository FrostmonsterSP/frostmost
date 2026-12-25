package pro.depworks.frostmost.ui.main.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The arches that carry the link; the ones behind them only fill a wide window. */
private const val LINK_ARCHES = 6

/** "Arches": each closes at its top, from the logo outwards; the one at the break does not meet. */
internal class ArchesScene(width: Float, height: Float) : SceneDrawing {
    private val unit = height / sceneVisibleUnits(HomeSceneKind.ARCHES, height)
    private val middle = width / 2
    private val ground = height - 22f * unit
    private val span = width
    private val count = max(LINK_ARCHES, ceil((width / 2 / unit - 54f) / 27f).toInt() + 1)
    private val stroke = Stroke(11f * unit)
    private val glow = SceneGlow(190f * unit, 86f * unit, 0.6f)

    private fun radiusX(k: Int) = (56f + 27f * k) * unit

    override fun DrawScope.draw(frame: SceneFrame, ink: SceneInk) {
        with(glow) { draw(middle, ground - 66f * unit, frame.lit * 0.7f) }
        val broken = min(LINK_ARCHES - 1, floor(frame.link * LINK_ARCHES).toInt())
        for (k in count - 1 downTo 0) {
            val far = (k / max(5f, count - 1f)).coerceIn(0f, 1f)
            val closed = (frame.link * LINK_ARCHES - min(k, LINK_ARCHES - 1)).coerceIn(0f, 1f)
            arch(k, ink.tone(mix(0.13f, 0.05f, far), mix(0.12f, 0.03f, far), frame.lit), 1f)
            if (closed > 0f) {
                val wave = frame.busy * (0.5f + 0.5f * sin(frame.time * 4.2f - k * 0.95f))
                val light = if (frame.spark > 0f && frame.spark < 1f) {
                    (1 - abs(frame.spark * (count + 2) - 1 - k) / 1.3f).coerceIn(0f, 1f)
                } else 0f
                val color = ink.tone(
                    (mix(0.62f, 0.22f, far) + wave * 0.2f).coerceIn(0f, 1f),
                    (mix(0.72f, 0.16f, far) + light * 0.4f).coerceIn(0f, 1f),
                    frame.lit,
                )
                arch(k, color, closed)
            }
            if (k == broken && frame.error > 0f) {
                val angle = (1 - closed) * PI.toFloat() / 2
                val x = sin(angle) * radiusX(k)
                val y = ground - cos(angle) * radiusX(k) * FLATTEN
                val mark = ink.error(frame.danger)
                drawCircle(mark, 6f * unit, Offset(middle - x, y), frame.error)
                drawCircle(mark, 6f * unit, Offset(middle + x, y), frame.error)
            }
        }
        drawRect(ink.tone(0.34f, 0.55f, frame.lit), Offset(0f, ground), Size(span, 3f * unit))
        with(ink) { medallion(Offset(middle, ground - 29f * unit), 29f * unit) }
    }

    /** Both halves of arch [k], grown from the ground by [share]. */
    private fun DrawScope.arch(k: Int, color: Color, share: Float) {
        val rx = radiusX(k)
        val ry = rx * FLATTEN
        val corner = Offset(middle - rx, ground - ry)
        val box = Size(rx * 2, ry * 2)
        drawArc(color, 180f, 90f * share, false, corner, box, style = stroke)
        drawArc(color, 0f, -90f * share, false, corner, box, style = stroke)
    }

    private companion object {
        const val FLATTEN = 0.9f
    }
}

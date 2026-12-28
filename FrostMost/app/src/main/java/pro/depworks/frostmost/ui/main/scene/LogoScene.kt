package pro.depworks.frostmost.ui.main.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.min
import kotlin.math.sin

private const val BUTTON = 58f
private const val RING = 71f
private const val PLATE = 82f

/**
 * "No picture": the logo as a round button in a soft light, and nothing around it. The light breathes, the ring turns
 * while something is waited for and takes the colour of a problem.
 */
internal class LogoScene(width: Float, height: Float) : SceneDrawing {
    private val side = min(width, height)
    private val unit = side / sceneVisibleUnits(null, side)
    private val at = Offset(width / 2, height / 2)
    // It ends at the edge of the place, where a cut would show.
    private val reach = side / 2
    private val glow = SceneGlow(reach, reach, 0.8f)
    private val ring = Stroke(3.2f * unit, cap = StrokeCap.Round)
    private var halo: Brush? = null
    private var haloInk: SceneInk? = null

    override fun DrawScope.draw(frame: SceneFrame, ink: SceneInk) {
        val accent = ink.tone(1f, 0f, 0f)
        if (haloInk !== ink) {
            halo = Brush.radialGradient(
                0f to accent.copy(alpha = 0.55f), 0.5f to accent.copy(alpha = 0.26f), 1f to accent.copy(alpha = 0f),
                center = at, radius = reach,
            )
            haloInk = ink
        }
        val wait = 0.5f + 0.5f * sin(frame.time * 3.4f)
        val breath = mix(mix(frame.breath, wait, frame.busy), 0.2f, frame.error)
        drawCircle(halo!!, reach, at, (1 - frame.lit) * mix(0.45f, 1f, breath))
        with(glow) { draw(at.x, at.y, frame.lit * mix(0.5f, 1f, breath)) }
        drawCircle(ink.tone(0.16f, 0.16f, frame.lit), mix(PLATE - 3f, PLATE + 3f, breath) * unit, at, 0.7f)

        val radius = RING * unit
        if (frame.busy > 0f) {
            val box = Size(radius * 2, radius * 2)
            drawArc(ink.tone(1f, 1f, frame.lit), frame.time * 150f, 96f, false, at - Offset(radius, radius), box, frame.busy, ring)
        }
        if (frame.error > 0f) drawCircle(ink.error(frame.danger), radius, at, frame.error, ring)
        if (frame.spark > 0f && frame.spark < 1f) {
            drawCircle(Color.White, mix(BUTTON * unit, reach, frame.spark), at, (1 - frame.spark) * 0.6f, ring)
        }

        drawCircle(mixColor(accent, Color.White, frame.lit), BUTTON * unit, at)
        with(ink) { logo(at, BUTTON * 1.24f * unit, mixColor(Color.White, accent, frame.lit)) }
    }
}

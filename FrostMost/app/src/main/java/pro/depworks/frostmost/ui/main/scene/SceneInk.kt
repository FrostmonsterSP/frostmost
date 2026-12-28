package pro.depworks.frostmost.ui.main.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath

internal val SHADE = Color(8, 12, 34)
private val GLOW = Color(0xFFD3F7EA)

/** A mix of the sRGB values, as the design was drawn; `lerp` goes through another colour space. */
internal fun mixColor(from: Color, to: Color, t: Float): Color =
    Color(mix(from.red, to.red, t), mix(from.green, to.green, t), mix(from.blue, to.blue, t))

/**
 * The outline of a one-colour logo. A vector painter keeps a bitmap of the size it is asked for, and a picture asks
 * in its own small units before the canvas enlarges them, so the logo came out blurred. A path has no size.
 */
internal class SceneMark(logo: ImageVector) {
    val path = Path().apply { addGroup(logo.root) }
    val viewport = logo.viewportWidth

    private fun Path.addGroup(group: VectorGroup) {
        for (node in group) when (node) {
            is VectorPath -> addPath(node.pathData.toPath())
            is VectorGroup -> addGroup(node)
        }
    }
}

/** Every colour of a picture, made from the accent of the subscription and the page behind it. */
internal open class SceneInk(
    private val accent: Color,
    private val page: Color,
    private val dark: Boolean,
    private val mark: SceneMark,
) {
    /**
     * The colour of one part: [quiet] of the accent over the page while the VPN is off, and the accent moved
     * by [light] towards white (above zero) or towards shadow (below it) while the page is [lit].
     */
    open fun tone(quiet: Float, light: Float, lit: Float): Color {
        val off = mixColor(page, accent, if (dark) (quiet * 1.5f + 0.06f).coerceAtMost(1f) else quiet)
        val on = if (light >= 0f) mixColor(accent, Color.White, light) else mixColor(accent, SHADE, -light)
        return mixColor(off, on, lit)
    }

    open fun ray(share: Int, stop: Int, lit: Float): Color {
        val off = mixColor(page, accent, if (dark) 0.95f else 0.55f + 0.1f * share)
        return mixColor(off, mixColor(accent, RAYS[share], RAY_LIGHT[stop]), lit).copy(alpha = RAY_ALPHA[stop])
    }

    fun error(danger: Boolean): Color = when {
        danger -> if (dark) Color(0xFFFFB3AC) else Color(0xFFC0352B)
        else -> if (dark) Color(0xFFF5C97A) else Color(0xFFC98200)
    }

    /** The plate of the logo. */
    protected open val plate: Color = Color.White

    /** The logo on its white plate; it reads on every accent and in both themes. */
    fun DrawScope.medallion(center: Offset, radius: Float, rotation: Float = 0f, scale: Float = 1f, alpha: Float = 1f) {
        withTransform({
            translate(center.x, center.y)
            rotate(rotation, Offset.Zero)
            scale(scale, scale, Offset.Zero)
        }) {
            drawCircle(plate, radius, Offset.Zero, alpha)
            logo(Offset.Zero, radius * MARK_SHARE, accent, alpha)
        }
    }

    fun DrawScope.logo(center: Offset, side: Float, color: Color, alpha: Float = 1f) = withTransform({
        translate(center.x - side / 2, center.y - side / 2)
        scale(side / mark.viewport, side / mark.viewport, Offset.Zero)
    }) { drawPath(mark.path, color, alpha) }

    private companion object {
        const val MARK_SHARE = 1.24f
        val RAYS = arrayOf(Color.White, Color(214, 250, 236), Color(186, 240, 228), Color(200, 228, 255))
        val RAY_LIGHT = floatArrayOf(0.3f, 0.6f, 0.95f)
        val RAY_ALPHA = floatArrayOf(0f, 0.42f, 1f)
    }
}

internal inline fun DrawScope.translateBy(x: Float, y: Float, block: DrawScope.() -> Unit) =
    withTransform({ translate(x, y) }, block)

/** A soft round light. The brush is made once around zero and moved into place. */
internal class SceneGlow(private val radiusX: Float, private val radiusY: Float, strength: Float) {
    private val brush = Brush.radialGradient(
        0f to GLOW.copy(alpha = strength),
        0.45f to GLOW.copy(alpha = strength * 0.42f),
        1f to GLOW.copy(alpha = 0f),
        center = Offset.Zero,
        radius = radiusX,
    )

    fun DrawScope.draw(x: Float, y: Float, alpha: Float) {
        if (alpha <= 0f) return
        withTransform({
            translate(x, y)
            scale(1f, radiusY / radiusX, Offset.Zero)
        }) { drawCircle(brush, radiusX, Offset.Zero, alpha.coerceAtMost(1f)) }
    }
}

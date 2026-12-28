package pro.depworks.frostmost.ui.main.scene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.LayoutDirection
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostBackdrop
import pro.depworks.frostmost.ui.compose.FrostBackdropPlace
import pro.depworks.frostmost.ui.compose.ThemeManager
import kotlin.math.min
import kotlin.math.sqrt

/** How much white the lightest part of a picture adds to the accent. A title stands on it; at the foot a plate can too. */
internal const val BACKDROP_HEAD_LIGHT = 0.10f
internal const val BACKDROP_FOOT_LIGHT = 0.05f

/** How much of the shadow tone its darkest part takes. Behind a title a dark ground would read as a stripe. */
private const val HEAD_SHADE = 0.2f
private const val FOOT_SHADE = 0.5f

/** The middle of a picture in a head, as a share of the width: the title begins at the other side. */
private const val HEAD_MIDDLE = 0.74f

/** Where a head begins to melt into the page, as a share of its height. */
private const val HEAD_MELTS_FROM = 0.6f

/** The part of a window a picture at its foot takes, and its height in widths of the window. */
private const val FOOT_HEIGHT = 0.5f
private const val FOOT_ASPECT = 0.8f

/**
 * The tones of a picture that lies behind text: every part is the accent moved a little towards white or shadow. The
 * parts are opaque, so no overlap is lighter than [most].
 */
internal class QuietInk(private val accent: Color, mark: SceneMark, private val most: Float, private val shade: Float) :
    SceneInk(accent, accent, dark = false, mark) {
    override val plate: Color = tone(0f, 1f, 0f)

    // The square root lifts the mountains, which the bright picture keeps close to the page.
    override fun tone(quiet: Float, light: Float, lit: Float): Color =
        if (light >= 0f) mixColor(accent, Color.White, most * sqrt(light))
        else mixColor(accent, SHADE, -light * shade)

    override fun ray(share: Int, stop: Int, lit: Float): Color = plate.copy(alpha = stop / 2f)
}

/** The most of the accent a picture behind text adds to a neutral page: a title is unreadable on the whole of it. */
private const val NEUTRAL_SHARE = 0.6f

/** The tones of the picture of a disconnected home screen, quieter: a neutral [ground] a little closer to the [accent]. */
internal class NeutralQuietInk(ground: Color, accent: Color, mark: SceneMark) :
    SceneInk(mixColor(ground, accent, NEUTRAL_SHARE), ground, dark = ground.luminance() < 0.5f, mark) {
    override val plate: Color = tone(0.3f, 0f, 0f)

    override fun tone(quiet: Float, light: Float, lit: Float): Color = super.tone(quiet, light, lit = 0f)

    override fun ray(share: Int, stop: Int, lit: Float): Color = plate.copy(alpha = stop / 2f)
}

/** [kind] as the drawing behind the heads of pages and windows. */
internal class SceneBackdrop(private val kind: HomeSceneKind, private val mark: SceneMark) : FrostBackdrop {
    override fun CacheDrawScope.prepare(ground: Color, accent: Color, place: FrostBackdropPlace): DrawScope.() -> Unit {
        val head = place == FrostBackdropPlace.Head
        val pixels = density
        val width = size.width / pixels
        val full = size.height / pixels
        val height = if (head) full else min(full * FOOT_HEIGHT, width * FOOT_ASPECT)
        val rtl = layoutDirection == LayoutDirection.Rtl
        // A picture stands in the middle of its place, so a wider place moves it to the side; the rest is cut.
        val room = if (head) width * 2 * HEAD_MIDDLE else width
        val drawing = sceneDrawing(kind, room, height, BACKDROP_SEED)
        val left = if (rtl) width - room else 0f
        val ink = when {
            ground != accent -> NeutralQuietInk(ground, accent, mark)
            head -> QuietInk(accent, mark, BACKDROP_HEAD_LIGHT, HEAD_SHADE)
            else -> QuietInk(accent, mark, BACKDROP_FOOT_LIGHT, FOOT_SHADE)
        }
        // The link is closed and the page is not lit: a light of its own would be brighter than the ink allows.
        val frame = SceneFrame().apply { snapTo(SceneTarget(link = 1f)) }
        // Under a head the page goes on, so its ground must not end in a line.
        val melt = Brush.verticalGradient(listOf(ground.copy(alpha = 0f), ground), size.height * HEAD_MELTS_FROM, size.height)
        return {
            clipRect {
                withTransform({
                    scale(pixels, pixels, Offset.Zero)
                    translate(left, full - height)
                }) { with(drawing) { draw(frame, ink) } }
                if (head) drawRect(melt)
            }
        }
    }

    private companion object {
        /** One crystal for the whole app: a window belongs to no subscription in particular. */
        const val BACKDROP_SEED = 7
    }
}

/** The backdrop for the picture chosen in the settings; without a picture the heads and the menu stay plain. */
@Composable
internal fun rememberSceneBackdrop(): FrostBackdrop? {
    val stored by ThemeManager.homeScene.collectAsState()
    val logo = ImageVector.vectorResource(R.drawable.ic_brand_mark)
    return remember(stored, logo) { resolveScene(stored)?.let { SceneBackdrop(it, SceneMark(logo)) } }
}

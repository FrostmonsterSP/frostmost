package pro.depworks.frostmost.ui.main.scene

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.main.HomeStatus
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay

/** One picture, prepared for one size. Everything is in dp; [draw] must not create a path. */
internal interface SceneDrawing {
    fun DrawScope.draw(frame: SceneFrame, ink: SceneInk)
}

internal fun sceneDrawing(kind: HomeSceneKind?, width: Float, height: Float, seed: Int): SceneDrawing = when (kind) {
    HomeSceneKind.BRIDGE -> BridgeScene(width, height)
    HomeSceneKind.ARCHES -> ArchesScene(width, height)
    HomeSceneKind.AURORA -> AuroraScene(width, height)
    HomeSceneKind.CRYSTAL -> CrystalScene(width, height, seed)
    null -> LogoScene(width, height)
}

/** Which edges of a picture melt into the page. */
internal enum class SceneFade { NONE, BOTTOM, SIDES }

/**
 * The picture above the card: it builds a link while the VPN connects and shows where it broke. It only draws;
 * its presses and their names come with the [modifier] of the home screen.
 *
 * It draws a frame only while something changes. The logo, which is all there is without a [kind], also breathes at
 * rest. The system setting that removes animations makes every change instant, the wait included,
 * and stops the breath.
 */
@Composable
internal fun HomeScene(
    kind: HomeSceneKind?,
    status: HomeStatus,
    accent: Color,
    page: Color,
    dark: Boolean,
    seed: Int,
    modifier: Modifier = Modifier,
    fade: SceneFade = SceneFade.NONE,
) {
    val frame = remember { SceneFrame().apply { snapTo(sceneTarget(status)) } }
    val shown = remember { arrayOf(status) }
    // Read while drawing: a new frame redraws the picture and recomposes nothing.
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(status) {
        if (shown[0] == status && !sceneTarget(status).busy) return@LaunchedEffect
        shown[0] = status
        val speed = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        if (speed == 0f) {
            frame.snapTo(sceneTarget(status))
            tick++
            return@LaunchedEffect
        }
        val motion = SceneMotion(status, frame)
        val start = withFrameNanos { it }
        do {
            val moving = withFrameNanos { now ->
                motion.advance((now - start) / 1_000_000f / speed).also { tick = now }
            }
        } while (moving)
    }
    LaunchedEffect(kind == null) {
        if (kind != null || currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        val start = withInfiniteAnimationFrameNanos { it }
        while (true) {
            delay(BREATH_STEP_MS)
            withInfiniteAnimationFrameNanos { now ->
                frame.breath = sceneBreath((now - start) / 1_000_000f)
                tick = now
            }
        }
    }
    SceneCanvas(kind, frame, { tick }, accent, page, dark, seed, modifier.sceneFade(fade))
}

/** The breath is slow, so about thirty frames a second are enough. */
private const val BREATH_STEP_MS = 30L

/** A still picture of a [status], for the choice in the settings. */
@Composable
internal fun HomeScenePreview(kind: HomeSceneKind?, accent: Color, seed: Int, modifier: Modifier = Modifier) {
    val frame = remember { SceneFrame().apply { snapTo(sceneTarget(HomeStatus.CONNECTED)) } }
    SceneCanvas(kind, frame, { 0L }, accent, accent, dark = false, seed, modifier)
}

@Composable
private fun SceneCanvas(
    kind: HomeSceneKind?,
    frame: SceneFrame,
    tick: () -> Long,
    accent: Color,
    page: Color,
    dark: Boolean,
    seed: Int,
    modifier: Modifier,
) {
    val logo = ImageVector.vectorResource(R.drawable.ic_brand_mark)
    val mark = remember(logo) { SceneMark(logo) }
    val ink = remember(accent, page, dark, mark) { SceneInk(accent, page, dark, mark) }
    // The hills and the arches are wider than the place they are shown in.
    Canvas(modifier.clipToBounds().drawWithCache {
        val drawing = sceneDrawing(kind, size.width / density, size.height / density, seed)
        onDrawBehind {
            tick()
            scale(density, density, Offset.Zero) { with(drawing) { draw(frame, ink) } }
        }
    }) {}
}

private val BottomFade = Brush.verticalGradient(0.86f to Color.Black, 1f to Color.Transparent)
private val SidesFade = Brush.horizontalGradient(
    0f to Color.Transparent, 0.09f to Color.Black, 0.91f to Color.Black, 1f to Color.Transparent,
)

private fun Modifier.sceneFade(fade: SceneFade): Modifier {
    val brush = when (fade) {
        SceneFade.NONE -> return this
        SceneFade.BOTTOM -> BottomFade
        SceneFade.SIDES -> SidesFade
    }
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(brush, blendMode = BlendMode.DstIn)
        }
}

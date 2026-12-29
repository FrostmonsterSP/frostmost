package pro.depworks.frostmost.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/** Where a [FrostBackdrop] stands: behind the title of a page or a window, or at the foot of the menu. */
internal enum class FrostBackdropPlace { Head, Foot }

/**
 * The picture the user chose for the home screen as a quiet drawing on the ground of a page or a window. The pictures belong to the home
 * screen, which provides them here; without one nothing is drawn.
 */
internal interface FrostBackdrop {
    /**
     * Prepares the drawing for one size: what it returns runs for every frame and must not create a path. The [ground] is
     * the [accent] itself or a neutral page, light or dark.
     */
    fun CacheDrawScope.prepare(ground: Color, accent: Color, place: FrostBackdropPlace): DrawScope.() -> Unit
}

internal val LocalFrostBackdrop = compositionLocalOf<FrostBackdrop?> { null }

/** Draws the chosen picture behind the content, on the ground of the windows. */
@Composable
internal fun Modifier.frostBackdrop(place: FrostBackdropPlace): Modifier {
    val backdrop = LocalFrostBackdrop.current ?: return this
    val colors = LocalFrostWindowColors.current ?: return this
    return drawWithCache {
        val draw = with(backdrop) { prepare(colors.head.container, colors.accent, place) }
        onDrawBehind { draw() }
    }
}

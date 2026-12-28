package pro.depworks.frostmost.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/** Where a [FrostBackdrop] stands: behind the title of a page or a window, or at the foot of a window filled with the accent. */
internal enum class FrostBackdropPlace { Head, Foot }

/**
 * The picture the user chose for the home screen as a quiet drawing on the accent. The pictures belong to the home
 * screen, which provides them here; without one nothing is drawn.
 */
internal interface FrostBackdrop {
    /** Prepares the drawing for one size: what it returns runs for every frame and must not create a path. */
    fun CacheDrawScope.prepare(accent: Color, place: FrostBackdropPlace): DrawScope.() -> Unit
}

internal val LocalFrostBackdrop = compositionLocalOf<FrostBackdrop?> { null }

/** Draws the chosen picture behind the content, on a ground filled with the accent of the windows. */
@Composable
internal fun Modifier.frostBackdrop(place: FrostBackdropPlace): Modifier {
    val backdrop = LocalFrostBackdrop.current ?: return this
    val accent = LocalFrostWindowColors.current?.accent ?: return this
    return drawWithCache {
        val draw = with(backdrop) { prepare(accent, place) }
        onDrawBehind { draw() }
    }
}

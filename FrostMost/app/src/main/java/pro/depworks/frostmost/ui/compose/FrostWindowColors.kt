package pro.depworks.frostmost.ui.compose

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/** The accent of the app itself, for a window that belongs to no subscription. */
internal val FROST_BRAND_LIGHT = Color(0xFF3D57B2)
internal val FROST_BRAND_DARK = Color(0xFF3550B8)

/**
 * The colours of a window and of the open rail. Its head is the [accent] with white on it, like the card of the home
 * screen; under it lies a page in the roles of [scheme]. [onAccent] says that this page is the accent too.
 */
internal data class FrostWindowColors(val scheme: ColorScheme, val accent: Color, val onAccent: Boolean) {
    val head: FrostSurfaceColors get() = FrostSurfaceColors(accent, Color.White)
}

/** The colours of the windows over the current page. Null, outside of the home screen, means the accent of the app. */
internal val LocalFrostWindowColors = compositionLocalOf<FrostWindowColors?> { null }

/**
 * A window over a neutral page: the grounds and the plates take a little of [accent], as the mountains of the home
 * screen do, and what was the blue of the theme becomes the accent itself. A dark ground needs it in a light tone.
 */
internal fun frostNeutralWindowColors(base: ColorScheme, accent: Color, dark: Boolean): FrostWindowColors {
    fun tinted(ground: Color, share: Float) = accent.copy(alpha = share).compositeOver(ground)
    val ink = if (dark) Color.White.copy(alpha = 0.62f).compositeOver(accent) else accent
    fun step(light: Float, night: Float) = tinted(base.surface, if (dark) night else light)
    return FrostWindowColors(
        scheme = base.copy(
            primary = ink,
            onPrimary = if (dark) Color.Black.copy(alpha = 0.62f).compositeOver(accent) else Color.White,
            primaryContainer = step(0.16f, 0.46f),
            onPrimaryContainer = if (dark) Color.White else Color.Black.copy(alpha = 0.30f).compositeOver(accent),
            background = tinted(base.background, if (dark) 0.14f else 0.09f),
            surface = step(0f, 0.22f),
            surfaceVariant = step(0.14f, 0.32f),
            surfaceContainerLowest = step(0f, 0.12f),
            surfaceContainerLow = step(0.05f, 0.18f),
            surfaceContainer = step(0.14f, 0.28f),
            surfaceContainerHigh = step(0.20f, 0.36f),
            surfaceContainerHighest = step(0.23f, 0.42f),
        ),
        accent = accent,
        onAccent = false,
    )
}

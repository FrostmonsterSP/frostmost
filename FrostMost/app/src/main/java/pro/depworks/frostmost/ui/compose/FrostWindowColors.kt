package pro.depworks.frostmost.ui.compose

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/** The accent of the app itself, for a window that belongs to no subscription. */
internal val FROST_BRAND_LIGHT = Color(0xFF3D57B2)
internal val FROST_BRAND_DARK = Color(0xFF3550B8)

/**
 * The colours of everything the home screen opens: the windows, the rail and the screens behind it. They look like the
 * page they were opened from. While the VPN is connected that is a page filled with the [accent] ([onAccent]), otherwise
 * the light or the dark page of the theme, on which the [accent] only marks what is chosen or pressed.
 */
internal data class FrostWindowColors(val scheme: ColorScheme, val accent: Color, val onAccent: Boolean) {
    val head: FrostSurfaceColors
        get() = if (onAccent) FrostSurfaceColors(accent, Color.White) else FrostSurfaceColors(scheme.background, scheme.onBackground)
}

/** The colours of the windows over the current page. Null, outside of the home screen, means the accent of the app. */
internal val LocalFrostWindowColors = compositionLocalOf<FrostWindowColors?> { null }

/**
 * A window over a neutral page: its grounds and plates are those of the page, and what was the blue of the theme becomes
 * the [accent] itself. A dark ground needs it in a light tone.
 */
internal fun frostNeutralWindowColors(base: ColorScheme, accent: Color, dark: Boolean): FrostWindowColors {
    val ink = if (dark) Color.White.copy(alpha = 0.62f).compositeOver(accent) else accent
    return FrostWindowColors(
        scheme = base.copy(
            primary = ink,
            onPrimary = if (dark) Color.Black.copy(alpha = 0.62f).compositeOver(accent) else Color.White,
            primaryContainer = accent.copy(alpha = if (dark) 0.46f else 0.16f).compositeOver(base.surface),
            onPrimaryContainer = if (dark) Color.White else Color.Black.copy(alpha = 0.30f).compositeOver(accent),
        ),
        accent = accent,
        onAccent = false,
    )
}

package pro.depworks.frostmost.ui.main

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import pro.depworks.frostmost.ui.compose.StatusColors

/**
 * The scheme of a window over a page filled with [accent]: the window is the accent itself, its rows are the plates of
 * the page and its wells the panel of the card. Every tone is opaque, as a sheet slides over other content.
 *
 * The buttons, the fields and the rows ask for a role and never for a colour, so this is all they need. [danger] is the
 * chip of the status: red text has no readable tone on any accent.
 */
internal fun homeWindowScheme(base: ColorScheme, accent: Color, danger: StatusColors): ColorScheme {
    val plate = Color.White.copy(alpha = HOME_ON_ACCENT_OVERLAY).compositeOver(accent)
    fun well(depth: Float) = Color.Black.copy(alpha = depth).compositeOver(accent)
    return base.copy(
        primary = ACCENT_ON_PAGE,
        onPrimary = accent,
        primaryContainer = well(0.22f),
        onPrimaryContainer = ACCENT_ON_PAGE,
        background = accent,
        onBackground = ACCENT_ON_PAGE,
        surface = plate,
        onSurface = ACCENT_ON_PAGE,
        surfaceVariant = plate,
        onSurfaceVariant = ACCENT_ON_PAGE_MUTED,
        surfaceContainerLowest = accent,
        surfaceContainerLow = well(0.08f),
        surfaceContainer = well(0.14f),
        surfaceContainerHigh = well(0.22f),
        surfaceContainerHighest = well(0.30f),
        outline = Color.White.copy(alpha = 0.70f),
        outlineVariant = Color.White.copy(alpha = 0.30f),
        error = Color(0xFFFFEDEA),
        onError = Color(0xFF5C0F0A),
        errorContainer = danger.chip,
        onErrorContainer = danger.onChip,
    )
}

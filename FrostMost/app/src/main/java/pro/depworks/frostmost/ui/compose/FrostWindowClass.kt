package pro.depworks.frostmost.ui.compose

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal enum class FrostWindowClass { Compact, Medium, Expanded }

internal fun frostWindowClass(width: Dp) = when {
    width < FROST_MODAL_CENTER_MIN_WIDTH -> FrostWindowClass.Compact
    width < 840.dp -> FrostWindowClass.Medium
    else -> FrostWindowClass.Expanded
}

internal val LocalFrostWindowClass = staticCompositionLocalOf { FrostWindowClass.Compact }

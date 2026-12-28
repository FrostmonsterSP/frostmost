package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import pro.depworks.frostmost.ui.compose.FrostHead
import pro.depworks.frostmost.ui.compose.FrostWindowColors
import pro.depworks.frostmost.ui.compose.FROST_BRAND_DARK
import pro.depworks.frostmost.ui.compose.FROST_BRAND_LIGHT
import pro.depworks.frostmost.ui.compose.LocalDarkTheme
import pro.depworks.frostmost.ui.compose.LocalFrostBackdrop
import pro.depworks.frostmost.ui.compose.LocalFrostHead
import pro.depworks.frostmost.ui.compose.LocalFrostOnAccent
import pro.depworks.frostmost.ui.compose.LocalFrostWindowColors
import pro.depworks.frostmost.ui.compose.LocalStatusColors
import pro.depworks.frostmost.ui.main.scene.rememberSceneBackdrop

/** The accent of the app in the current theme, for what belongs to no subscription. */
@Composable
internal fun brandAccent(): Color = if (LocalDarkTheme.current) FROST_BRAND_DARK else FROST_BRAND_LIGHT

/**
 * A screen behind the home one: the [accent] fills it as it fills the menu, and its cards are the plates of the home
 * page. The screens ask for theme roles only, so everything about the look is here and in the top bar.
 */
@Composable
internal fun AccentPage(accent: Color, content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val danger = LocalStatusColors.current.danger
    val colors = remember(base, accent, danger) { FrostWindowColors(homeWindowScheme(base, accent, danger), accent, onAccent = true) }
    val head = remember { FrostHead() }
    MaterialTheme(colorScheme = colors.scheme) {
        CompositionLocalProvider(
            LocalFrostWindowColors provides colors,
            LocalFrostOnAccent provides true,
            LocalFrostBackdrop provides rememberSceneBackdrop(),
            LocalFrostHead provides head,
            LocalContentColor provides colors.scheme.onBackground,
        ) {
            Box(Modifier.fillMaxSize().background(accent).nestedScroll(head)) { content() }
        }
    }
}

/**
 * Keep the system icons readable against the current frame of the page. Both bars: the accent fills
 * the page behind the navigation buttons as well as behind the clock.
 */
@Composable
internal fun SystemBarIcons(darkIcons: Boolean) {
    val view = LocalView.current
    val latestDark by rememberUpdatedState(LocalDarkTheme.current)
    // SideEffect, not an effect keyed once: AppTheme resets the icons in its own SideEffect, and a
    // child's SideEffect runs after the parent's in the same frame, so this one wins.
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = darkIcons
            isAppearanceLightNavigationBars = darkIcons
        }
    }
    DisposableEffect(view) {
        onDispose {
            val window = (view.context as? android.app.Activity)?.window ?: return@onDispose
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !latestDark
                isAppearanceLightNavigationBars = !latestDark
            }
        }
    }
}

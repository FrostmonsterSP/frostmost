package pro.depworks.frostmost.ui.main

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.ui.compose.DarkColor
import pro.depworks.frostmost.ui.compose.DarkStatusDanger
import pro.depworks.frostmost.ui.compose.FROST_BRAND_DARK
import pro.depworks.frostmost.ui.compose.FROST_BRAND_LIGHT
import pro.depworks.frostmost.ui.compose.FROST_MUTED_ALPHA
import pro.depworks.frostmost.ui.compose.LightColor
import pro.depworks.frostmost.ui.compose.LightStatusDanger
import pro.depworks.frostmost.ui.compose.frostNeutralWindowColors
import pro.depworks.frostmost.ui.main.scene.BACKDROP_FOOT_LIGHT
import pro.depworks.frostmost.ui.main.scene.BACKDROP_HEAD_LIGHT

/** Every pair of roles the windows draw text with stays readable on every accent a subscription can have. */
class HomeWindowColorsTest {
    @Test
    fun theTextsOfAWindowAreReadableOnEveryAccent() {
        for (dark in listOf(false, true)) for (index in 0 until 6) {
            val accent = Color(accentColor(index, dark))
            val scheme = homeWindowScheme(lightColorScheme(), accent, if (dark) DarkStatusDanger else LightStatusDanger)
            val grounds = with(scheme) {
                listOf(
                    background, surface, surfaceVariant, surfaceContainerLowest, surfaceContainerLow, surfaceContainer,
                    surfaceContainerHigh, surfaceContainerHighest,
                )
            }
            for (ground in grounds) {
                assertTrue(ground.alpha == 1f, "a sheet must cover the page")
                for (text in listOf(scheme.onSurface, scheme.onSurfaceVariant, scheme.primary, scheme.error)) {
                    val ratio = ratio(text, ground)
                    assertTrue(ratio >= 4.5f, "$ratio:1 for accent $index, dark=$dark")
                }
                assertTrue(ratio(scheme.outline, ground) >= 3f, "the ring of a radio button on accent $index, dark=$dark")
            }
            assertTrue(ratio(scheme.onPrimary, scheme.primary) >= 4.5f)
            assertTrue(ratio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5f)
            assertTrue(ratio(scheme.onErrorContainer, scheme.errorContainer) >= 4.5f)
        }
    }

    @Test
    fun theTextsOfAWindowOverANeutralPageAreReadableToo() {
        for (dark in listOf(false, true)) for (index in 0 until 6) {
            val accent = Color(accentColor(index, dark))
            val colors = frostNeutralWindowColors(if (dark) DarkColor else LightColor, accent, dark)
            val scheme = colors.scheme
            val grounds = with(scheme) {
                listOf(
                    background, surface, surfaceVariant, surfaceContainerLowest, surfaceContainerLow, surfaceContainer,
                    surfaceContainerHigh, surfaceContainerHighest,
                )
            }
            for (ground in grounds) {
                assertTrue(ground.alpha == 1f, "a sheet must cover the page")
                for (text in listOf(scheme.onSurface.copy(alpha = FROST_MUTED_ALPHA), scheme.onSurfaceVariant, scheme.primary, scheme.error)) {
                    val ratio = ratio(text, ground)
                    assertTrue(ratio >= 4.5f, "$ratio:1 for $text on $ground, accent $index, dark=$dark")
                }
                assertTrue(ratio(scheme.outline, ground) >= 3f, "the ring of a radio button on $ground, accent $index, dark=$dark")
            }
            assertTrue(ratio(scheme.onPrimary, scheme.primary) >= 4.5f)
            assertTrue(ratio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5f)
            assertTrue(ratio(scheme.surfaceContainerHigh, scheme.background) >= 1.10f, "a field stands out, accent $index, dark=$dark")
            // The window is the page it opens from.
            assertEquals(scheme.background, colors.head.container)
            assertEquals((if (dark) DarkColor else LightColor).background, scheme.background)
            assertTrue(ratio(colors.head.content, colors.head.container) >= 4.5f)

            val lit = colors.copy(onAccent = true)
            // The title over the lightest part of the picture.
            val ridge = Color.White.copy(alpha = BACKDROP_HEAD_LIGHT).compositeOver(accent)
            assertTrue(ratio(lit.head.content, ridge) >= 4.5f)
            // A tile of the menu over the lightest part of the picture, in a low window.
            val range = Color.White.copy(alpha = BACKDROP_FOOT_LIGHT).compositeOver(accent)
            assertTrue(ratio(lit.head.content, Color.White.copy(alpha = HOME_ON_ACCENT_OVERLAY).compositeOver(range)) >= 4.5f)
        }
    }

    @Test
    fun aWindowOfNoSubscriptionHasTheFirstAccent() {
        assertEquals(Color(accentColor(0, dark = false)), FROST_BRAND_LIGHT)
        assertEquals(Color(accentColor(0, dark = true)), FROST_BRAND_DARK)
    }

    private fun ratio(text: Color, ground: Color): Float {
        val a = text.compositeOver(ground).luminance()
        val b = ground.luminance()
        return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
    }
}

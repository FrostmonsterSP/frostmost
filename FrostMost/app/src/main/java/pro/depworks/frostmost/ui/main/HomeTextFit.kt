package pro.depworks.frostmost.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp

/**
 * Whether a text of the home screen fits whole. A block that has no room drops its least important part or
 * moves it to another line instead of cutting a word. The text itself is measured, because a width that is
 * enough depends on the language, the text size and the names the user gave.
 */
internal class HomeTextFit(private val measurer: TextMeasurer, private val density: Density) {
    /** The width of [text] on one line. */
    fun width(text: String, style: TextStyle): Dp = with(density) {
        // One pixel more: a text given exactly its rounded width can still wrap.
        (measurer.measure(text, style, softWrap = false, maxLines = 1).size.width + 1).toDp()
    }

    /** Whether [text] fits [width] in [maxLines] lines without a cut or a break inside a word. */
    fun whole(text: String, style: TextStyle, width: Dp, maxLines: Int): Boolean {
        if (text.split(' ').any { width(it, style) > width }) return false
        val constraints = Constraints(maxWidth = with(density) { width.roundToPx() }.coerceAtLeast(0))
        return measurer.measure(text, style, constraints = constraints).lineCount <= maxLines
    }
}

@Composable
internal fun rememberHomeTextFit(): HomeTextFit {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(measurer, density) { HomeTextFit(measurer, density) }
}

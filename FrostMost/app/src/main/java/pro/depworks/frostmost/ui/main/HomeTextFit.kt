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
import androidx.compose.ui.unit.sp

/** The smallest text a label of the home screen is drawn with before it leaves the page. */
private const val SMALLEST_LABEL = 9.5f
private const val LABEL_STEP = 0.5f

/** The measured texts one block remembers. */
private const val MOST_KNOWN = 256

/**
 * Whether a text of the home screen fits whole. A block that has no room drops its least important part or
 * moves it to another line instead of cutting a word. The text itself is measured, because a width that is
 * enough depends on the language, the text size and the names the user gave.
 */
internal class HomeTextFit(private val measurer: TextMeasurer, private val density: Density) {
    private data class Request(val text: String, val style: TextStyle, val maxWidth: Int?, val maxLines: Int)

    private class Measured(val width: Int, val height: Int, val lines: Int)

    // A block asks for the same texts each time it is built, and measuring is the expensive part of that.
    private val known = HashMap<Request, Measured>()

    /** [maxWidth] is null for a text on one line, however wide. */
    private fun measure(text: String, style: TextStyle, maxWidth: Int?, maxLines: Int): Measured {
        // Names and widths change rarely; the limit is for a window that is being resized.
        if (known.size >= MOST_KNOWN) known.clear()
        return known.getOrPut(Request(text, style, maxWidth, maxLines)) {
            val result = if (maxWidth == null) {
                measurer.measure(text, style, softWrap = false, maxLines = maxLines)
            } else {
                measurer.measure(text, style, constraints = Constraints(maxWidth = maxWidth), maxLines = maxLines)
            }
            Measured(result.size.width, result.size.height, result.lineCount)
        }
    }

    /** The width of [text] on one line. */
    fun width(text: String, style: TextStyle): Dp = with(density) {
        // One pixel more: a text given exactly its rounded width can still wrap.
        (measure(text, style, maxWidth = null, maxLines = 1).width + 1).toDp()
    }

    /** The height of [text] in [width], cut at [maxLines] like the text on the page. */
    fun height(text: String, style: TextStyle, width: Dp, maxLines: Int): Dp = with(density) {
        measure(text, style, limit(width), maxLines).height.toDp()
    }

    /** Whether [text] fits [width] in [maxLines] lines without a cut or a break inside a word. */
    fun whole(text: String, style: TextStyle, width: Dp, maxLines: Int): Boolean {
        if (text.split(' ').any { width(it, style) > width }) return false
        return measure(text, style, limit(width), Int.MAX_VALUE).lines <= maxLines
    }

    /**
     * [style], made smaller until each of [texts] fits [width] in [maxLines] lines, or null when even the smallest
     * does not. One style for the whole set: neighbours of different sizes read as different kinds of label.
     */
    fun shrunk(texts: List<String>, style: TextStyle, width: Dp, maxLines: Int = 1): TextStyle? {
        var current = style
        while (texts.any { if (maxLines == 1) width(it, current) > width else !whole(it, current, width, maxLines) }) {
            val next = current.fontSize.value - LABEL_STEP
            if (next < SMALLEST_LABEL) return null
            current = current.copy(fontSize = next.sp)
        }
        return current
    }

    private fun limit(width: Dp): Int = with(density) { width.roundToPx() }.coerceAtLeast(0)
}

@Composable
internal fun rememberHomeTextFit(): HomeTextFit {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(measurer, density) { HomeTextFit(measurer, density) }
}

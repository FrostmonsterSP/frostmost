package pro.depworks.frostmost.ui.compose

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * How much of the large title of a page is folded away. The page listens to the scroll of whatever it holds, so a
 * screen does nothing for it: scrolling down folds the title first, and it comes back at the top of the content.
 */
internal class FrostHead : NestedScrollConnection {
    private var folded by mutableFloatStateOf(0f)

    /** The height of the title in pixels, 0 where the bar shows none. */
    var range by mutableFloatStateOf(0f)

    /** 0 for the whole title, 1 for the bar alone. */
    val share: Float get() = if (range <= 0f) 1f else (folded / range).coerceIn(0f, 1f)

    /** The hidden pixels of the title. The keyboard takes its place too: [imeShare] is how far that one is open. */
    fun hidden(imeShare: Float): Int = (range * maxOf(share, imeShare)).roundToInt()

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f) fold(-available.y) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y > 0f) fold(-available.y) else Offset.Zero

    private fun fold(by: Float): Offset {
        val before = folded.coerceIn(0f, range)
        folded = (before + by).coerceIn(0f, range)
        return Offset(0f, before - folded)
    }
}

/** The head of the current page. Null where a bar stands on its own: it shows the title in one line. */
internal val LocalFrostHead = compositionLocalOf<FrostHead?> { null }

/** The keyboard takes the place of the large title over this height of its own. */
private val IME_FOLDS_OVER = 120.dp

private fun Density.imeShare(ime: WindowInsets): Float = (ime.getBottom(this) / IME_FOLDS_OVER.toPx()).coerceAtMost(1f)

/**
 * The place of the drawing behind the bar and the title. It keeps the height of the whole head and moves up with the
 * fold, so the picture is prepared once and not for every frame.
 */
@Composable
internal fun Modifier.behindHead(head: FrostHead?): Modifier {
    val ime = WindowInsets.ime
    return layout { measurable, constraints ->
        val hidden = head?.hidden(imeShare(ime)) ?: 0
        val whole = measurable.measure(Constraints.fixed(constraints.maxWidth, constraints.maxHeight + hidden))
        layout(constraints.maxWidth, constraints.maxHeight) { whole.place(0, -hidden) }
    }
}

/** Gives the title the height its fold leaves, and moves it up under the bar. */
@Composable
internal fun Modifier.foldedBy(head: FrostHead): Modifier {
    val ime = WindowInsets.ime
    return clipToBounds().layout { measurable, constraints ->
        val title = measurable.measure(constraints)
        head.range = title.height.toFloat()
        val hidden = head.hidden(imeShare(ime))
        layout(title.width, title.height - hidden) {
            title.placeWithLayer(0, -hidden) { alpha = (1f - 1.6f * hidden / title.height.coerceAtLeast(1)).coerceAtLeast(0f) }
        }
    }
}

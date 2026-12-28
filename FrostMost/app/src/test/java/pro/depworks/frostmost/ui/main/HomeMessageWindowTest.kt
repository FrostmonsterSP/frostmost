package pro.depworks.frostmost.ui.main

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R

/**
 * The provider's message is a window over the page. It was once a block of the page and pushed the picture down, so the
 * whole page is compared here, node by node.
 */
class HomeMessageWindowTest : HomeScreenTestCase() {
    @Test
    @Config(qualifiers = "ru-w411dp-h843dp-port-xhdpi")
    fun phoneUpright() = messageLeavesThePageAlone()

    @Test
    @Config(qualifiers = "ru-w800dp-h360dp-land-xhdpi")
    fun phoneOnItsSide() = messageLeavesThePageAlone()

    @Test
    @Config(qualifiers = "ru-w1200dp-h800dp-land-hdpi")
    fun tablet() = messageLeavesThePageAlone()

    private fun messageLeavesThePageAlone() {
        showHome()
        val before = pageBounds()
        val bell = compose.onNodeWithContentDescription(text(R.string.home_announce_title))
        val barBottom = bell.fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("the page is drawn", before.size > 5)

        bell.performClick()
        compose.waitForIdle()
        compose.onAllNodes(isRoot()).assertCountEquals(2)
        compose.onNodeWithText(message).assertExists()
        assertEquals(before, pageBounds())
        val close = compose.onNodeWithContentDescription(text(R.string.action_close))
        assertTrue("under the top bar", close.fetchSemanticsNode().boundsInRoot.top >= barBottom)

        close.performClick()
        compose.waitForIdle()
        compose.onAllNodes(isRoot()).assertCountEquals(1)
        assertEquals(before, pageBounds())
    }

    private fun pageBounds(): Map<Int, Rect> = buildMap {
        fun visit(node: SemanticsNode) {
            put(node.id, node.boundsInRoot)
            node.children.forEach(::visit)
        }
        visit(compose.onAllNodes(isRoot())[0].fetchSemanticsNode())
    }
}

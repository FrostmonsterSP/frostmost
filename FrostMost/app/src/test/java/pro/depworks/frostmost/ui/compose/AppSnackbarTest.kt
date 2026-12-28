package pro.depworks.frostmost.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pro.depworks.frostmost.ui.ComposeTestCase

class AppSnackbarTest : ComposeTestCase() {
    @Test
    fun aMessageLetsTheTouchesThrough() {
        var presses = 0
        val host = SnackbarHostState()
        compose.setContent {
            LaunchedEffect(Unit) { host.showSnackbar("message") }
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().clickable { presses++ })
                AppSnackbarHost(host, atTop = true, modifier = Modifier.fillMaxSize())
            }
        }
        val place = compose.onNodeWithText("message").fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput { click(place) }
        assertEquals(1, presses)
    }

    @Test
    fun besideTheCardAMessageKeepsToTheLeftHalf() {
        val host = SnackbarHostState()
        compose.setContent {
            LaunchedEffect(Unit) { host.showSnackbar("a long message ".repeat(20)) }
            AppSnackbarHost(host, atTop = true, modifier = Modifier.fillMaxSize(), besideCard = true)
        }
        val message = compose.onNodeWithText("a long message", substring = true).fetchSemanticsNode().boundsInRoot
        val middle = compose.onRoot().fetchSemanticsNode().boundsInRoot.center.x
        assertTrue("$message ends before $middle", message.right <= middle)
    }
}

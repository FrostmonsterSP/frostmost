package pro.depworks.frostmost.ui.shortcut

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import pro.depworks.frostmost.ui.main.MainActivity

/** The shortcut leaves the import to the home screen, which does it off the main thread. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [35])
class ScScannerActivityTest {
    @Test
    fun theScannedTextGoesToTheHomeScreen() {
        val intent = ScScannerActivity.importIntent(RuntimeEnvironment.getApplication(), " https://panel.example/sub/a\n")
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals("https://panel.example/sub/a", intent.getStringExtra(MainActivity.EXTRA_IMPORT_LINK))
    }
}

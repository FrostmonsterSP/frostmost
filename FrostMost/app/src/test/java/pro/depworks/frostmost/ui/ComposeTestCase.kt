package pro.depworks.frostmost.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode

/**
 * Real Compose windows on the JVM. It needs JUnit 4, so use `org.junit.Test` here. A window of the app is a window of
 * its own in these tests too, so bounds are those of its own root.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// Conscrypt would become the first security provider of the whole process and break the TLS tests.
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [35])
abstract class ComposeTestCase {
    protected val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        // The empty activity of the rule is not in the manifest of the app.
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            val name = ComponentName(app.packageName, ComponentActivity::class.java.name)
            shadowOf(app.packageManager).addActivityIfNotPresent(name)
            shadowOf(app.packageManager).addIntentFilterForActivity(
                name,
                IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
            )
        }
    }).around(compose)

    protected fun text(id: Int): String = compose.activity.getString(id)
}

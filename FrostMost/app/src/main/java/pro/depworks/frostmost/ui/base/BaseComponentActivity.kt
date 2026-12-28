package pro.depworks.frostmost.ui.base

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import pro.depworks.frostmost.handler.AppLocaleManager
import pro.depworks.frostmost.ui.compose.AppTheme
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.LocalDarkTheme
import pro.depworks.frostmost.ui.compose.frostNeutralWindowColors
import pro.depworks.frostmost.ui.main.SectionPage
import pro.depworks.frostmost.ui.main.brandAccent

abstract class BaseComponentActivity : AppCompatActivity() {

    /**
     * Whether the screen paints to the window's side edges and handles the side insets itself. Every
     * other screen is kept clear of the cutout and of a side navigation bar in landscape, and stops
     * growing at [FrostSpacing.maxContentWidth] on a wide window.
     */
    protected open val drawsToSideEdges: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLocaleManager.onActivityCreated(this)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                if (drawsToSideEdges) {
                    ScreenContent()
                } else {
                    // Opened from outside of the app, where nothing knows about the connection: the page of the theme.
                    val scheme = MaterialTheme.colorScheme
                    val accent = brandAccent()
                    val dark = LocalDarkTheme.current
                    SectionPage(remember(scheme, accent, dark) { frostNeutralWindowColors(scheme, accent, dark) }) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Box(
                                Modifier
                                    .widthIn(max = FrostSpacing.maxContentWidth)
                                    .fillMaxSize(),
                            ) { ScreenContent() }
                        }
                    }
                }
            }
        }
    }

    @Composable
    protected abstract fun ScreenContent()
}

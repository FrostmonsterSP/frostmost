package pro.depworks.frostmost

import android.app.Application
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.work.Configuration
import androidx.work.WorkManager
import pro.depworks.frostmost.AppConfig.ANG_PACKAGE
import pro.depworks.frostmost.handler.AppLocaleManager
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.handler.SubscriptionUpdater
import pro.depworks.frostmost.ui.compose.ThemeManager

class FrostMostApplication : Application() {
    companion object {
        lateinit var application: FrostMostApplication
    }

    /**
     * Attaches the base context to the application.
     * @param base The base context.
     */
    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base?.let(ContextCompat::getContextForLanguage))
        application = this
    }

    private val workManagerConfiguration: Configuration = Configuration.Builder()
        .setDefaultProcessName("${ANG_PACKAGE}:bg")
        .setWorkerFactory(SubscriptionUpdater.WorkerFactory)
        .build()

    /**
     * Initializes the application.
     */
    override fun onCreate() {
        super.onCreate()

        MmkvManager.initialize(this)

        AppLocaleManager.initialize(this)

        // Initialize WorkManager with the custom configuration
        WorkManager.initialize(this, workManagerConfiguration)

        // Ensure critical preference defaults are present in MMKV early
        SettingsManager.initApp(this)

        // Initialize theme state from MMKV
        ThemeManager.refresh()
    }
}

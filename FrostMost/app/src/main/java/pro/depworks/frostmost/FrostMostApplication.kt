package pro.depworks.frostmost

import android.app.Application
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.work.Configuration
import pro.depworks.frostmost.AppConfig.ANG_PACKAGE
import pro.depworks.frostmost.handler.AppLocaleManager
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.handler.SubscriptionUpdater
import pro.depworks.frostmost.ui.compose.ThemeManager

class FrostMostApplication : Application(), Configuration.Provider {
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

    // Keep RemoteWorkManager and AndroidX SystemJobService in the same process so
    // both schedulers share one Processor. Daemon and test processes need no eager setup.
    override val workManagerConfiguration: Configuration by lazy {
        Configuration.Builder()
            .setDefaultProcessName(ANG_PACKAGE)
            .setWorkerFactory(SubscriptionUpdater.WorkerFactory)
            .build()
    }

    /**
     * Initializes the application.
     */
    override fun onCreate() {
        super.onCreate()

        MmkvManager.initialize(this)

        AppLocaleManager.initialize(this)

        // Ensure critical preference defaults are present in MMKV early
        SettingsManager.initApp(this)

        // Initialize theme state from MMKV
        ThemeManager.refresh()
    }
}

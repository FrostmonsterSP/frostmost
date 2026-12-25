package pro.depworks.frostmost.core

import android.content.Context
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.util.AppManagerUtil
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import go.Seq
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import java.util.concurrent.atomic.AtomicBoolean

/**
 * V2Ray Native Library Manager
 *
 * Thread-safe singleton wrapper for Libv2ray native methods.
 * Provides initialization protection and unified API for V2Ray core operations.
 */
object CoreNativeManager {
    private val initialized = AtomicBoolean(false)

    /**
     * Initialize V2Ray core environment.
     * This method is thread-safe and ensures initialization happens only once.
     * Subsequent calls will be ignored silently. A concurrent caller waits for the first one, so
     * the environment is ready whenever this method returns.
     */
    @Synchronized
    fun initCoreEnv(context: Context?) {
        if (initialized.compareAndSet(false, true)) {
            try {
                Seq.setContext(context?.applicationContext)
                val assetPath = Utils.userAssetPath(context)
                val deviceId = Utils.getDeviceIdForXUDPBaseKey()
                Libv2ray.initCoreEnv(assetPath, deviceId)
                LogUtil.i(AppConfig.TAG, "V2Ray core environment initialized successfully")
                rememberLibVersion()
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to initialize V2Ray core environment", e)
                initialized.set(false)
                throw e
            }
        } else {
            LogUtil.d(AppConfig.TAG, "V2Ray core environment already initialized, skipping")
        }
    }

    fun reconcileBrowserDialer(dialerAddr: String) {
        try {
            Libv2ray.reconcileBrowserDialer(dialerAddr)
            LogUtil.i(AppConfig.TAG, "Browser dialer reconciled successfully with address: $dialerAddr")
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to reconcile browser dialer with address: $dialerAddr", e)
        }
    }


    /**
     * Get V2Ray core version.
     *
     * The processes that run the core store it, so the UI process shows it without loading the Go
     * library, which would stay in that process until it dies. The library is asked only when no
     * core has run since this APK was installed.
     *
     * @return Version string of the V2Ray core
     */
    fun getLibVersion(): String {
        val stored = MmkvManager.decodeSettingsString(AppConfig.CACHE_CORE_VERSION)
        return CoreVersionCache.read(stored, installStamp()) ?: rememberLibVersion() ?: "Unknown"
    }

    private fun rememberLibVersion(): String? = try {
        Libv2ray.checkVersionX().also { version ->
            val stamp = installStamp() ?: return@also
            val entry = CoreVersionCache.write(version, stamp)
            if (MmkvManager.decodeSettingsString(AppConfig.CACHE_CORE_VERSION) != entry) {
                MmkvManager.encodeSettings(AppConfig.CACHE_CORE_VERSION, entry)
            }
        }
    } catch (e: Exception) {
        LogUtil.e(AppConfig.TAG, "Failed to check V2Ray version", e)
        null
    }

    /** Changes with every installed APK, and the core library changes only together with the APK. */
    private fun installStamp(): Long? = try {
        AppManagerUtil.getLastUpdateTime(FrostMostApplication.application)
    } catch (e: Exception) {
        LogUtil.e(AppConfig.TAG, "Failed to read the install time for the core version", e)
        null
    }

    /**
     * Measure outbound connection delay.
     *
     * @param config The configuration JSON string
     * @param testUrl The URL to test against
     * @return Delay in milliseconds, or -1 if test failed
     */
    fun measureOutboundDelay(config: String, testUrl: String): Long {
        return try {
            Libv2ray.measureOutboundDelay(config, testUrl)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to measure outbound delay", e)
            -1L
        }
    }

    /**
     * Create a new core controller instance.
     *
     * @param handler The callback handler for core events
     * @return A new CoreController instance
     */
    fun newCoreController(handler: CoreCallbackHandler): CoreController {
        return try {
            Libv2ray.newCoreController(handler)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to create core controller", e)
            throw e
        }
    }
}
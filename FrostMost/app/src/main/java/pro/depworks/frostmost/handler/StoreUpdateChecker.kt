package pro.depworks.frostmost.handler

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.CheckUpdateResult
import pro.depworks.frostmost.util.LogUtil

/** Where an installed copy of the app receives its updates from. */
enum class UpdateSource { GITHUB, GOOGLE_PLAY, FDROID }

/** Maps the package that installed this app to the source that must deliver its updates. */
object InstallSourceResolver {
    private const val GOOGLE_PLAY_INSTALLER = "com.android.vending"

    /** The official F-Droid clients and the common third-party clients of F-Droid repositories. */
    private val FDROID_INSTALLERS = setOf(
        "org.fdroid.fdroid",
        "org.fdroid.basic",
        "com.looker.droidify",
        "com.machiav3lli.fdroid",
    )

    fun resolve(context: Context): UpdateSource = fromInstaller(installerPackage(context))

    internal fun fromInstaller(installer: String?): UpdateSource = when (installer) {
        GOOGLE_PLAY_INSTALLER -> UpdateSource.GOOGLE_PLAY
        in FDROID_INSTALLERS -> UpdateSource.FDROID
        else -> UpdateSource.GITHUB
    }

    private fun installerPackage(context: Context): String? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            legacyInstallerPackage(context)
        }
    } catch (e: PackageManager.NameNotFoundException) {
        LogUtil.w(AppConfig.TAG, "Cannot resolve the installer of ${context.packageName}", e)
        null
    }

    // Android 7–10 have no getInstallSourceInfo (added in API 30). Remove when minSdk reaches 30.
    @Suppress("DEPRECATION")
    private fun legacyInstallerPackage(context: Context): String? =
        context.packageManager.getInstallerPackageName(context.packageName)
}

/**
 * Update path for copies installed by a store. Groundwork: FrostMost is not listed in Google Play
 * or F-Droid yet, so every source reports [Result.NotImplemented] and the caller keeps using
 * GitHub releases.
 *
 * To implement: Google Play through the Play In-App Updates API (needs the
 * `com.google.android.play:app-update` dependency, Play flavor only); F-Droid by opening the app's
 * page in the installing client, since F-Droid offers no in-app update API. A store-signed APK
 * cannot be replaced by a GitHub-signed one, so once a store path exists, it must not fall back to
 * GitHub.
 */
object StoreUpdateChecker {
    sealed interface Result {
        /** The store answered; GitHub must not be consulted. */
        data class Checked(val result: CheckUpdateResult) : Result

        /** No store path for this source yet; fall back to GitHub releases. */
        data object NotImplemented : Result
    }

    @Suppress("UNUSED_PARAMETER") // context is the store clients' entry point once implemented.
    fun check(context: Context, source: UpdateSource): Result = when (source) {
        UpdateSource.GITHUB -> Result.NotImplemented
        UpdateSource.GOOGLE_PLAY, UpdateSource.FDROID -> {
            LogUtil.i(AppConfig.TAG, "Store updates from $source are not implemented; using GitHub releases")
            Result.NotImplemented
        }
    }
}

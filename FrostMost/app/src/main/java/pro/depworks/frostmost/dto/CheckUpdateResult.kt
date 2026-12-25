package pro.depworks.frostmost.dto

data class CheckUpdateResult(
    val hasUpdate: Boolean,
    val latestVersion: String? = null,
    val releaseNotes: String? = null,
    val downloadUrl: String? = null,
    val error: String? = null,
    val isPreRelease: Boolean = false,
    /** ABI suffix of the selected asset (`arm64-v8a`, `universal`, …); the download must match it. */
    val apkAbi: String? = null,
    /** False when this build is signed with another key, so Android would refuse the release APK. */
    val canInstallOver: Boolean = true,
    /** Base version code and commit time of the release, from its [ReleaseManifest]. */
    val versionCode: Int = 0,
    val commitTime: Long = 0,
)
package pro.depworks.frostmost.dto

import com.google.gson.annotations.SerializedName
import pro.depworks.frostmost.util.JsonUtil

/**
 * The `update.json` of a release: which build its APKs carry. `.github/workflows/build.yml` writes it;
 * change both together.
 */
data class ReleaseManifest(
    @SerializedName("versionName")
    val versionName: String,
    /** The base code of `build.gradle.kts`, without the ABI offset of the APK. */
    @SerializedName("versionCode")
    val versionCode: Int,
    /** Commit time of the build, in seconds. */
    @SerializedName("commitTime")
    val commitTime: Long,
) {
    companion object {
        /** The manifest, or null when it cannot be read or lacks a field. */
        fun parse(json: String?): ReleaseManifest? =
            json?.let { JsonUtil.fromJsonSafe(it, ReleaseManifest::class.java) }?.takeIf {
                // Gson leaves an absent field null, whatever its Kotlin type says.
                @Suppress("USELESS_CAST")
                !(it.versionName as String?).isNullOrBlank() && it.versionCode > 0 && it.commitTime > 0
            }
    }
}

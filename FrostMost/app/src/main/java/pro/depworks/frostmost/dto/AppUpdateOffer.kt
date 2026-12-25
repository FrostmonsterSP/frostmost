package pro.depworks.frostmost.dto

import com.google.gson.annotations.SerializedName

/** A newer release found by the daily check, kept until it is installed or replaced by a newer one. */
data class AppUpdateOffer(
    @SerializedName("version")
    val version: String,
    @SerializedName("notes")
    val notes: String? = null,
    @SerializedName("preRelease")
    val isPreRelease: Boolean = false,
    /** From the [ReleaseManifest]. Offers stored by builds up to 1.0.2rc4 have neither and are not shown. */
    @SerializedName("versionCode")
    val versionCode: Int = 0,
    @SerializedName("commitTime")
    val commitTime: Long = 0,
) {
    /** Without the commit after `+`, which means nothing to the user. */
    val displayVersion: String get() = version.substringBefore('+')
}

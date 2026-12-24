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
) {
    /** Without the commit after `+`, which means nothing to the user. */
    val displayVersion: String get() = version.substringBefore('+')
}

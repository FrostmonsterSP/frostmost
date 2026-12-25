package pro.depworks.frostmost.dto

import com.google.gson.annotations.SerializedName

data class GitHubRelease(
    @SerializedName("tag_name")
    val tagName: String,
    @SerializedName("body")
    val body: String,
    @SerializedName("assets")
    val assets: List<Asset>,
    @SerializedName("prerelease")
    val prerelease: Boolean = false,
    @SerializedName("published_at")
    val publishedAt: String = "",
    /** The title: `FrostMost <version> (<channel>)`; the workflow writes the channel there. */
    @SerializedName("name")
    val name: String? = null,
) {
    /**
     * Whether the release is marked [UNSTABLE_LABEL]. Releases up to 1.0.2rc3 have another label there, so
     * their prerelease flag counts too; it also keeps a release with an edited title away from stable users.
     */
    val isUnstable: Boolean
        get() = prerelease || name?.contains(UNSTABLE_LABEL, ignoreCase = true) == true

    data class Asset(
        @SerializedName("name")
        val name: String,
        @SerializedName("browser_download_url")
        val browserDownloadUrl: String
    )

    private companion object {
        /** Written by `.github/workflows/build.yml`; change both together. */
        const val UNSTABLE_LABEL = "(unstable)"
    }
}
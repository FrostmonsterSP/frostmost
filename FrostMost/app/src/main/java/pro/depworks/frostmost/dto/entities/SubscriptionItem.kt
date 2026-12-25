package pro.depworks.frostmost.dto.entities

data class SubscriptionItem(
    var remarks: String = "",
    var url: String = "",
    var enabled: Boolean = true,
    val addedTime: Long = System.currentTimeMillis(),
    var lastUpdated: Long = -1,
    var autoUpdate: Boolean = true,
    var updateInterval: Long = 120, // minutes
    var prevProfile: String? = null,
    var nextProfile: String? = null,
    var filter: String? = null,
    var allowInsecureUrl: Boolean = false,
    var userAgent: String? = null,
    var requestHeaders: String? = null,
    var usageInfo: SubscriptionUsageInfo? = null,
    /** GUID of the server the user picked in this subscription; null until one is chosen. */
    var selectedGuid: String? = null,
    /** Hash of the provider's message the user has opened; another text is unread again. */
    var readAnnounceHash: Int? = null,
)


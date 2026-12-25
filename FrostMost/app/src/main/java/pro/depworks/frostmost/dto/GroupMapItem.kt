package pro.depworks.frostmost.dto

import pro.depworks.frostmost.dto.entities.SubscriptionUsageInfo

data class GroupMapItem(
    var id: String,
    var remarks: String,
    val usageInfo: SubscriptionUsageInfo? = null,
    /** Hash of the provider's message the user has opened, null for none. */
    val readAnnounceHash: Int? = null,
)
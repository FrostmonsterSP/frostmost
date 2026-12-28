package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.extension.isGroupType
import java.net.URI
import java.util.UUID

/**
 * "Manual" is the one group the user edits: whatever they add lives there, and a subscription holds only what its
 * provider sent. [ManualServersMigration.moveUserServersToManual] brings the data of older versions to this rule.
 */
internal fun isManualGroup(subscriptionId: String?): Boolean =
    subscriptionId.isNullOrEmpty() || subscriptionId == DEFAULT_SUBSCRIPTION_ID

/**
 * Whether a server listed in the subscription [group] was put there by the user. A download creates its servers before
 * it notes its time, so a later one was added by hand. Without that time nothing can be told, and the server stays.
 */
internal fun isUserServer(profile: ProfileItem, group: SubscriptionItem): Boolean =
    profile.configType.isGroupType() || (group.lastUpdated > 0 && profile.addedTime > group.lastUpdated)

/** The entry and the exit server a group adds to the route of its servers. */
internal fun SubscriptionItem.chain(): Pair<String, String> = prevProfile.orEmpty() to nextProfile.orEmpty()

internal val NO_CHAIN = "" to ""

/** The id "Manual" gets when it had a link and becomes a subscription: the same one when the move is repeated. */
internal fun adoptedSubscriptionId(url: String): String =
    UUID.nameUUIDFromBytes("manual:$url".toByteArray()).toString().replace("-", "")

/** "Manual" as a subscription needs a name of its own, unless the user gave it one. */
internal fun adoptedSubscriptionName(item: SubscriptionItem): String =
    if (item.remarks != DEFAULT_SUBSCRIPTION_REMARKS) item.remarks
    else runCatching { URI(item.url).host }.getOrNull() ?: item.remarks

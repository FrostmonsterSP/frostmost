package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.AppConfig.TAG
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.util.JsonUtil
import pro.depworks.frostmost.util.LogUtil

/** Writes the data of older versions by the rules of "Manual" (ManualServers.kt). */
object ManualServersMigration {

    private fun storeSubsList(ids: List<String>) =
        MmkvManager.requireStorageWrite(
            MmkvManager.mainStorage.encode(MmkvManager.KEY_SUB_IDS, JsonUtil.toJson(ids)),
            "Failed to save the list of groups",
        )

    private fun storeProfile(guid: String, profile: ProfileItem) =
        MmkvManager.requireStorageWrite(
            MmkvManager.profileFullStorage.encode(guid, JsonUtil.toJson(profile)),
            "Failed to save a server",
        )

    private fun storeServerList(guids: List<String>, id: String) =
        MmkvManager.requireStorageWrite(
            MmkvManager.persistServerList(guids, id),
            "Failed to save the servers of a group",
        )

    /**
     * Moves the servers of the user out of the subscriptions into "Manual" and dissolves the groups without a link.
     *
     * A server is listed in its new group before it leaves the old one, and a group disappears last. So every server
     * stays reachable whenever the work is cut short, and doing it again finishes it.
     *
     * @return False when a write failed; the caller must then repeat it later.
     */
    internal fun moveUserServersToManual(): Boolean = MmkvManager.withProfileIndexLock {
        try {
            adoptManualSubscription()
            val groups = SubscriptionStore.decodeSubscriptions().filter { it.guid != DEFAULT_SUBSCRIPTION_ID }
            val dissolved = groups.filter { it.subscription.url.isBlank() }
            val manual = SubscriptionStore.decodeSubscription(DEFAULT_SUBSCRIPTION_ID)
                ?: SubscriptionItem(remarks = DEFAULT_SUBSCRIPTION_REMARKS)
            val manualServers = MmkvManager.decodeServerList(DEFAULT_SUBSCRIPTION_ID)
            if (dissolved.size == 1 && manualServers.isEmpty() && manual.chain() == NO_CHAIN) {
                manual.prevProfile = dissolved.single().subscription.prevProfile
                manual.nextProfile = dissolved.single().subscription.nextProfile
            }
            manual.enabled = true
            SubscriptionStore.storeSubscriptionItem(DEFAULT_SUBSCRIPTION_ID, manual)

            groups.forEach { (id, item) ->
                val servers = MmkvManager.decodeServerList(id)
                val moving = if (item.url.isBlank()) servers
                else servers.filter { guid -> MmkvManager.decodeServerConfig(guid)?.let { isUserServer(it, item) } == true }
                if (moving.isEmpty()) return@forEach
                // A server must not silently go out through a chain it did not have; one without a group has none.
                val owner = if (manual.chain() == NO_CHAIN || manual.chain() == item.chain()) DEFAULT_SUBSCRIPTION_ID else ""
                moving.forEach { guid ->
                    MmkvManager.decodeServerConfig(guid)?.let { storeProfile(guid, it.copy(subscriptionId = owner)) }
                }
                manualServers.addAll(moving.filter { it !in manualServers })
                storeServerList(manualServers, DEFAULT_SUBSCRIPTION_ID)
                if (item.url.isNotBlank()) storeServerList(servers - moving.toSet(), id)
            }

            val gone = dissolved.map { it.guid }.toSet()
            if (gone.isNotEmpty()) {
                MmkvManager.decodeAllServerList().distinct().forEach { guid ->
                    val profile = MmkvManager.decodeServerConfig(guid) ?: return@forEach
                    if (profile.policyGroupSubscriptionId in gone) {
                        storeProfile(guid, profile.copy(policyGroupSubscriptionId = DEFAULT_SUBSCRIPTION_ID))
                    }
                }
                if (MmkvManager.decodeSettingsString(AppConfig.CACHE_SUBSCRIPTION_ID) in gone) {
                    MmkvManager.encodeSettings(AppConfig.CACHE_SUBSCRIPTION_ID, DEFAULT_SUBSCRIPTION_ID)
                }
            }
            val ids = SubscriptionStore.decodeSubsList()
                .filter { it != DEFAULT_SUBSCRIPTION_ID && it !in gone } + DEFAULT_SUBSCRIPTION_ID
            if (ids != SubscriptionStore.decodeSubsList()) storeSubsList(ids)
            gone.forEach { id ->
                MmkvManager.subStorage.remove(id)
                MmkvManager.mainStorage.remove(MmkvManager.serverListKey(id))
            }
            true
        } catch (e: ProfileStorageException) {
            LogUtil.e(TAG, "Failed to move the servers of the user, the next start repeats it", e)
            false
        }
    }

    /** "Manual" could be given a link once, and then it was a subscription: it becomes one, and an empty "Manual" follows. */
    private fun adoptManualSubscription() {
        val item = SubscriptionStore.decodeSubscription(DEFAULT_SUBSCRIPTION_ID)?.takeIf { it.url.isNotBlank() } ?: return
        val id = adoptedSubscriptionId(item.url)
        val servers = MmkvManager.decodeServerList(DEFAULT_SUBSCRIPTION_ID)
        servers.forEach { guid ->
            MmkvManager.decodeServerConfig(guid)?.let { storeProfile(guid, it.copy(subscriptionId = id)) }
        }
        SubscriptionStore.storeSubscriptionItem(id, item.copy(remarks = adoptedSubscriptionName(item)))
        storeServerList((MmkvManager.decodeServerList(id) + servers).distinct(), id)
        val others = SubscriptionStore.decodeSubsList().filter { it != id && it != DEFAULT_SUBSCRIPTION_ID }
        storeSubsList(others + id + DEFAULT_SUBSCRIPTION_ID)
        storeServerList(emptyList(), DEFAULT_SUBSCRIPTION_ID)
        SubscriptionStore.storeSubscriptionItem(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = DEFAULT_SUBSCRIPTION_REMARKS))
    }
}

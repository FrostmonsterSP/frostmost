package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.util.JsonUtil
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils

/**
 * The records of the subscriptions and their index. The MMKV handles, the cross-process lock and the checked write stay
 * in [MmkvManager]: the servers and the subscriptions share one index file and one lock.
 */
object SubscriptionStore {

    /**
     * Initializes the subscription list.
     */
    private fun initSubsList() {
        val subsList = decodeSubsList()
        if (subsList.isNotEmpty()) {
            return
        }
        MmkvManager.subStorage.allKeys()?.forEach { key ->
            subsList.add(key)
        }
        encodeSubsList(subsList)
    }

    /**
     * Decodes the subscriptions.
     *
     * @return The list of subscriptions.
     */
    fun decodeSubscriptions(): List<SubscriptionCache> {
        initSubsList()

        val subscriptions = mutableListOf<SubscriptionCache>()
        decodeSubsList().forEach { key ->
            val json = MmkvManager.subStorage.decodeString(key)
            if (!json.isNullOrBlank()) {
                val item = JsonUtil.fromJsonSafe(json, SubscriptionItem::class.java) ?: SubscriptionItem()
                subscriptions.add(SubscriptionCache(key, item))
            }
        }
        return subscriptions
    }

    /**
     * Removes the subscription.
     *
     * @param subid The subscription ID.
     */
    fun removeSubscription(subid: String) {
        MmkvManager.withProfileIndexLock {
            MmkvManager.subStorage.remove(subid)
            val subsList = decodeSubsList()
            subsList.remove(subid)
            encodeSubsList(subsList)

            MmkvManager.removeServerViaSubid(subid)
            GroupSettings.remove(subid)
        }
    }

    /**
     * Encodes the subscription.
     *
     * @param guid The subscription GUID.
     * @param subItem The subscription item.
     * @return The key the subscription is stored under (generated when [guid] is blank).
     */
    fun encodeSubscription(guid: String, subItem: SubscriptionItem): String {
        val key = guid.ifBlank { Utils.getUuid() }
        MmkvManager.withProfileIndexLock {
            MmkvManager.subStorage.encode(key, JsonUtil.toJson(subItem))

            val subsList = decodeSubsList()
            if (!subsList.contains(key)) {
                subsList.add(key)
                encodeSubsList(withDefaultSubscriptionLast(subsList, DEFAULT_SUBSCRIPTION_ID))
            }
        }
        return key
    }

    /**
     * Decodes the subscription.
     *
     * @param subscriptionId The subscription ID.
     * @return The subscription item.
     */
    fun decodeSubscription(subscriptionId: String): SubscriptionItem? {
        val json = MmkvManager.subStorage.decodeString(subscriptionId) ?: return null
        return JsonUtil.fromJsonSafe(json, SubscriptionItem::class.java)
    }

    /**
     * Changes a subscription as it is stored now, so that a change made meanwhile is not lost. A deleted one is not
     * created again.
     *
     * @param change Gets the stored item and returns the new one, or null to leave the stored one.
     * @return The item now stored, or null when there is none. A failed write does not throw: it is logged, and the
     * item as it was stored is returned.
     */
    fun updateSubscription(id: String, change: (SubscriptionItem) -> SubscriptionItem?): SubscriptionItem? =
        MmkvManager.withProfileIndexLock {
            val stored = decodeSubscription(id) ?: return@withProfileIndexLock null
            val changed = change(stored) ?: return@withProfileIndexLock stored
            if (!MmkvManager.subStorage.encode(id, JsonUtil.toJson(changed))) {
                LogUtil.e(AppConfig.TAG, "updateSubscription: failed to save the subscription $id")
                return@withProfileIndexLock stored
            }
            changed
        }

    /**
     * Encodes the subscription list.
     *
     * @param subsList The list of subscription IDs.
     */
    fun encodeSubsList(subsList: MutableList<String>) {
        MmkvManager.mainStorage.encode(MmkvManager.KEY_SUB_IDS, JsonUtil.toJson(subsList))
    }

    /**
     * Decodes the subscription list.
     *
     * @return The list of subscription IDs.
     */
    fun decodeSubsList(): MutableList<String> {
        val json = MmkvManager.mainStorage.decodeString(MmkvManager.KEY_SUB_IDS)
        return if (json.isNullOrBlank()) {
            mutableListOf()
        } else {
            // Keep the first occurrence so a damaged index cannot produce duplicate Compose keys.
            JsonUtil.fromJsonSafe(json, Array<String>::class.java)?.distinct()?.toMutableList() ?: mutableListOf()
        }
    }

    internal fun storeSubscriptionItem(id: String, item: SubscriptionItem) =
        MmkvManager.requireStorageWrite(
            MmkvManager.subStorage.encode(id, JsonUtil.toJson(item)),
            "Failed to save a group",
        )
}

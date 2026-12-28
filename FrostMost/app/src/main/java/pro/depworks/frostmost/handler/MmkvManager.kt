package pro.depworks.frostmost.handler

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import com.tencent.mmkv.MMKV
import com.tencent.mmkv.MMKVHandler
import com.tencent.mmkv.MMKVLogLevel
import com.tencent.mmkv.MMKVRecoverStrategic
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.AppConfig.PREF_IS_BOOTED
import pro.depworks.frostmost.AppConfig.PREF_SESSION_ON
import pro.depworks.frostmost.AppConfig.PREF_ROUTING_RULESET
import pro.depworks.frostmost.AppConfig.TAG
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.dto.entities.AssetUrlCache
import pro.depworks.frostmost.dto.entities.AssetUrlItem
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.extension.isGroupType
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.dto.entities.ServerAffiliationInfo
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.dto.entities.WebDavConfig
import pro.depworks.frostmost.util.JsonUtil
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import java.io.File
import java.io.IOException

internal class ProfileStorageException(message: String) : IllegalStateException(message)

object MmkvManager {

    //region private

    internal const val ID_MAIN = "MAIN"
    private const val ID_PROFILE_FULL_CONFIG = "PROFILE_FULL_CONFIG"
    private const val ID_SERVER_RAW = "SERVER_RAW"
    private const val ID_SERVER_AFF = "SERVER_AFF"
    private const val ID_SUB = "SUB"
    private const val ID_ASSET = "ASSET"
    internal const val ID_SETTING = "SETTING"
    private const val KEY_SELECTED_SERVER = "SELECTED_SERVER"
    private const val KEY_ANG_CONFIGS = "ANG_CONFIGS"
    private const val KEY_SUB_SERVER_PREFIX = "SUB_SERVERS_"
    private const val KEY_SUB_IDS = "SUB_IDS"
    private const val KEY_WEBDAV_CONFIG = "WEBDAV_CONFIG"

    private val recoveryHandler = object : MMKVHandler {
        override fun onMMKVCRCCheckFail(mmapID: String) =
            recoverFromStorageError(mmapID, "CRC check")

        override fun onMMKVFileLengthError(mmapID: String) =
            recoverFromStorageError(mmapID, "file length check")

        override fun wantLogRedirecting(): Boolean = false

        override fun mmkvLog(
            level: MMKVLogLevel,
            file: String,
            line: Int,
            function: String,
            message: String
        ) = Unit
    }

    private val mainStorage by lazy { MMKV.mmkvWithID(ID_MAIN, MMKV.MULTI_PROCESS_MODE) }
    private val profileFullStorage by lazy { MMKV.mmkvWithID(ID_PROFILE_FULL_CONFIG, MMKV.MULTI_PROCESS_MODE) }
    private val serverRawStorage by lazy { MMKV.mmkvWithID(ID_SERVER_RAW, MMKV.MULTI_PROCESS_MODE) }
    private val serverAffStorage by lazy { MMKV.mmkvWithID(ID_SERVER_AFF, MMKV.MULTI_PROCESS_MODE) }
    private val subStorage by lazy { MMKV.mmkvWithID(ID_SUB, MMKV.MULTI_PROCESS_MODE) }
    private val assetStorage by lazy { MMKV.mmkvWithID(ID_ASSET, MMKV.MULTI_PROCESS_MODE) }
    private val settingsStorage by lazy { MMKV.mmkvWithID(ID_SETTING, MMKV.MULTI_PROCESS_MODE) }

    private inline fun <T> withProfileIndexLock(block: () -> T): T {
        return synchronized(mainStorage) {
            mainStorage.lock()
            try {
                block()
            } finally {
                mainStorage.unlock()
            }
        }
    }

    private fun removeProfilePayloads(guids: Collection<String>) {
        if (guids.isEmpty()) return
        val keys = guids.toTypedArray()
        profileFullStorage.removeValuesForKeys(keys)
        serverAffStorage.removeValuesForKeys(keys)
        serverRawStorage.removeValuesForKeys(keys)
    }

    private fun requireStorageWrite(success: Boolean, message: String) {
        if (!success) throw ProfileStorageException(message)
    }

    private fun persistServerList(serverList: List<String>, subscriptionId: String): Boolean {
        return mainStorage.encode(serverListKey(subscriptionId), JsonUtil.toJson(serverList))
    }

    private fun serverListKey(subscriptionId: String): String {
        return "$KEY_SUB_SERVER_PREFIX${getSubscriptionId(subscriptionId)}"
    }

    /**
     * Returns every server referenced outside the target group, or null if the raw indexes
     * cannot provide a complete view.
     */
    private fun decodeServersReferencedByOtherGroups(subscriptionId: String): Set<String>? {
        val targetKey = serverListKey(subscriptionId)
        val keys = mainStorage.allKeys() ?: return null
        if (targetKey !in keys) return null

        val referencedServers = mutableSetOf<String>()
        for (key in keys) {
            if (!key.startsWith(KEY_SUB_SERVER_PREFIX) || key == targetKey) continue

            val json = mainStorage.decodeString(key)
            if (json.isNullOrBlank()) return null
            val serverIds = JsonUtil.fromJsonSafe(json, Array<String>::class.java) ?: return null
            referencedServers.addAll(serverIds)
        }
        return referencedServers
    }

    //endregion

    /**
     * Initializes MMKV with best-effort recovery so a damaged store is not silently discarded.
     */
    fun initialize(context: Context) {
        val logLevel = if (BuildConfig.DEBUG) {
            MMKVLogLevel.LevelDebug
        } else {
            MMKVLogLevel.LevelInfo
        }
        MMKV.initialize(
            context,
            context.filesDir.resolve("mmkv").absolutePath,
            null,
            logLevel,
            recoveryHandler
        )
        if (isMainProcess(context)) ConfigurationRestore.of(context.filesDir).recoverInterrupted()
    }

    /** The kernel's name of this process: the public API for it is newer than the lowest supported version. */
    private fun isMainProcess(context: Context): Boolean = try {
        File("/proc/self/cmdline").readText().substringBefore('\u0000').trim() == context.packageName
    } catch (e: IOException) {
        Log.e(TAG, "Failed to read the process name", e)
        false
    }

    private fun recoverFromStorageError(mmapID: String, error: String): MMKVRecoverStrategic {
        Log.e(TAG, "MMKV $error failed for $mmapID; attempting data recovery")
        return MMKVRecoverStrategic.OnErrorRecover
    }

    //region Server

    /**
     * Reads the legacy server list from KEY_ANG_CONFIGS for migration.
     * This method is for migration purposes only.
     *
     * @return The JSON string of legacy server list, or null if not exists.
     */
    fun readLegacyServerList(): String? {
        return mainStorage.decodeString(KEY_ANG_CONFIGS)
    }


    /**
     * Gets the selected server GUID.
     *
     * @return The selected server GUID.
     */
    fun getSelectServer(): String? {
        return mainStorage.decodeString(KEY_SELECTED_SERVER)
    }

    /**
     * Reads the selected GUID and its payload while holding the same MMKV lock used by profile
     * index updates. A null payload means the stored selection could not be loaded.
     */
    internal fun readSelectedProfile(): Pair<String, ProfileItem?>? = withProfileIndexLock {
        val guid = getSelectServer()
        if (guid.isNullOrBlank()) return@withProfileIndexLock null
        guid to decodeServerConfig(guid)
    }

    /**
     * Sets the selected server GUID.
     *
     * @param guid The server GUID.
     */
    fun setSelectServer(guid: String) {
        withProfileIndexLock {
            mainStorage.encode(KEY_SELECTED_SERVER, guid)
        }
    }

    /**
     * Encodes the server list for a given subscription.
     * Saves to the subscription's serverList (including default subscription for ungrouped servers).
     *
     * @param serverList The list of server GUIDs.
     * @param subscriptionId The subscription ID.
     */
    fun encodeServerList(serverList: MutableList<String>, subscriptionId: String) {
        withProfileIndexLock {
            persistServerList(serverList, subscriptionId)
        }
    }


    /**
     * Decodes the server list for a given subscription.
     * If subscriptionId is empty, returns ungrouped servers.
     * Otherwise, returns servers from the specified subscription's serverList.
     *
     * @param subscriptionId The subscription ID.
     * @return The list of server GUIDs.
     */
    fun decodeServerList(subscriptionId: String): MutableList<String> {
        val json = mainStorage.decodeString(serverListKey(subscriptionId))
        return if (json.isNullOrBlank()) {
            mutableListOf()
        } else {
            JsonUtil.fromJsonSafe(json, Array<String>::class.java)?.toMutableList() ?: mutableListOf()
        }
    }

    /**
     * Decodes all server list (merged from all subscriptions including default subscription).
     * Use this when you need the complete server list.
     *
     * @return The list of all server GUIDs.
     */
    fun decodeAllServerList(): MutableList<String> {
        val allServers = mutableListOf<String>()
        val subsList = decodeSubsList()

        // If DEFAULT_SUBSCRIPTION_ID is not in the subscriptions list, add its servers
        if (!subsList.contains(DEFAULT_SUBSCRIPTION_ID)) {
            allServers.addAll(decodeServerList(DEFAULT_SUBSCRIPTION_ID))
        }

        // Add servers from all subscriptions
        subsList.forEach { guid ->
            allServers.addAll(decodeServerList(guid))
        }

        return allServers
    }


    /**
     * Decodes the server configuration.
     *
     * @param guid The server GUID.
     * @return The server configuration.
     */
    fun decodeServerConfig(guid: String): ProfileItem? {
        if (guid.isBlank()) {
            return null
        }
        val json = profileFullStorage.decodeString(guid)
        if (json.isNullOrBlank()) {
            return null
        }
        return JsonUtil.fromJsonSafe(json, ProfileItem::class.java)
    }


    /**
     * Encodes the server configuration.
     *
     * @param guid The server GUID.
     * @param config The server configuration.
     * @return The server GUID.
     */
    fun encodeServerConfig(guid: String, config: ProfileItem): String {
        val key = guid.ifBlank { Utils.getUuid() }
        withProfileIndexLock {
            requireStorageWrite(
                profileFullStorage.encode(key, JsonUtil.toJson(config)),
                "Failed to save profile payload",
            )

            // Use default subscription for servers without subscription
            val subId = getSubscriptionId(config.subscriptionId)
            val serverList = decodeServerList(subId)

            if (!serverList.contains(key)) {
                serverList.add(0, key)
                requireStorageWrite(
                    persistServerList(serverList, subId),
                    "Failed to publish profile index",
                )
                if (getSelectServer().isNullOrBlank()) {
                    requireStorageWrite(
                        mainStorage.encode(KEY_SELECTED_SERVER, key),
                        "Failed to update selected profile",
                    )
                }
            }
        }

        return key
    }

    /**
     * Saves a profile batch before publishing its group index and removing replaced payloads.
     *
     * @param profiles Generated GUIDs and parsed profiles, in insertion order.
     * @param rawConfigs Optional raw configuration payloads keyed by profile GUID.
     * @param subscriptionId The destination subscription ID.
     * @param append Whether to append to the existing group index.
     */
    internal fun saveServerProfiles(
        profiles: Map<String, ProfileItem>,
        rawConfigs: Map<String, String>,
        subscriptionId: String,
        append: Boolean,
    ) {
        if (profiles.isEmpty()) return

        withProfileIndexLock {
            val replacedServers = if (append) {
                emptyList()
            } else {
                decodeServerList(subscriptionId).toList()
            }
            val previousSelection = getSelectServer()
            val selectedProfile = if (!append &&
                previousSelection != null &&
                previousSelection in replacedServers
            ) {
                decodeServerConfig(previousSelection)
            } else {
                null
            }
            profiles.forEach { (guid, profile) ->
                requireStorageWrite(
                    profileFullStorage.encode(guid, JsonUtil.toJson(profile)),
                    "Failed to save profile payload",
                )
                rawConfigs[guid]?.let { raw ->
                    requireStorageWrite(
                        serverRawStorage.encode(guid, raw),
                        "Failed to save raw profile payload",
                    )
                }
            }

            val serverList = if (append) {
                decodeServerList(subscriptionId)
            } else {
                replacedServers.filter { guid ->
                    decodeServerConfig(guid)?.configType?.isGroupType() == true
                }.toMutableList()
            }
            val indexedServers = serverList.toHashSet()
            profiles.keys.forEach { guid ->
                if (indexedServers.add(guid)) {
                    serverList.add(0, guid)
                }
            }
            val replacementSelection = ProfileReplacement.findSelectedReplacement(
                profiles = profiles,
                currentSelection = previousSelection,
                selectedProfile = selectedProfile,
                firstDisplayedGuid = serverList.first(),
            )
            requireStorageWrite(
                persistServerList(serverList, subscriptionId),
                "Failed to publish profile index",
            )
            replacementSelection?.let { guid ->
                requireStorageWrite(
                    mainStorage.encode(KEY_SELECTED_SERVER, guid),
                    "Failed to update selected profile",
                )
            }
            if (replacedServers.isEmpty()) return@withProfileIndexLock

            followRememberedServer(subscriptionId, profiles, replacedServers, serverList)

            val protectedServer = replacementSelection ?: previousSelection
            val referencedByOtherGroups = decodeServersReferencedByOtherGroups(subscriptionId)
            val removablePayloads = ProfileReplacement.findRemovablePayloads(
                replacedServers = replacedServers,
                replacementServers = serverList.toSet(),
                protectedServer = protectedServer,
                serversReferencedByOtherGroups = referencedByOtherGroups,
            )
            removeProfilePayloads(removablePayloads)
        }
    }

    /** Must run before the replaced payloads are removed: the old profile is what the new one is matched to. */
    private fun followRememberedServer(
        subscriptionId: String,
        profiles: Map<String, ProfileItem>,
        replacedServers: List<String>,
        serverList: List<String>,
    ) {
        val item = decodeSubscription(subscriptionId) ?: return
        val remembered = item.selectedGuid ?: return
        if (remembered !in replacedServers || remembered in serverList) return

        val replacement = ProfileReplacement.findSelectedReplacement(
            profiles = profiles,
            currentSelection = remembered,
            selectedProfile = decodeServerConfig(remembered),
            firstDisplayedGuid = serverList.first(),
        ) ?: return
        storeSubscriptionItem(subscriptionId, item.copy(selectedGuid = replacement))
    }

    /**
     * Removes the server configuration.
     *
     * @param guid The server GUID.
     */
    fun removeServer(guid: String) {
        if (guid.isBlank()) {
            return
        }

        withProfileIndexLock {
            // Get config to determine which subscription to update
            val config = decodeServerConfig(guid)
            val subId = getSubscriptionId(config?.subscriptionId)

            // Remove from appropriate server list
            val serverList = decodeServerList(subId)
            serverList.remove(guid)
            encodeServerList(serverList, subId)

            // Clean up storage
            if (getSelectServer() == guid) {
                mainStorage.remove(KEY_SELECTED_SERVER)
            }
            removeProfilePayloads(listOf(guid))
        }
    }

    /**
     * Removes the server configurations via subscription ID.
     *
     * @param subscriptionId The subscription ID.
     */
    fun removeServerViaSubid(subscriptionId: String?) {
        withProfileIndexLock {
            val subId = getSubscriptionId(subscriptionId)
            val serverList = decodeServerList(subId)

            // Remove all servers in the list
            if (getSelectServer() in serverList) {
                mainStorage.remove(KEY_SELECTED_SERVER)
            }
            removeProfilePayloads(serverList)

            serverList.clear()
            encodeServerList(serverList, subId)
        }
    }

    /**
     * Removes multiple server configurations from a subscription.
     *
     * @param guids The list of server GUIDs.
     * @param subscriptionId The subscription ID.
     */
    fun removeServers(guids: List<String>, subscriptionId: String) {
        if (guids.isEmpty()) return
        withProfileIndexLock {
            val subId = getSubscriptionId(subscriptionId)
            val serverList = decodeServerList(subId)
            if (serverList.removeAll(guids)) {
                encodeServerList(serverList, subId)
            }

            val selectedServer = getSelectServer()
            guids.forEach { guid ->
                if (selectedServer == guid) {
                    mainStorage.remove(KEY_SELECTED_SERVER)
                }
                profileFullStorage.remove(guid)
                serverAffStorage.remove(guid)
                serverRawStorage.remove(guid)
            }
        }
    }

    /**
     * Decodes the server affiliation information.
     *
     * @param guid The server GUID.
     * @return The server affiliation information.
     */
    fun decodeServerAffiliationInfo(guid: String): ServerAffiliationInfo? {
        if (guid.isBlank()) {
            return null
        }
        val json = serverAffStorage.decodeString(guid)
        if (json.isNullOrBlank()) {
            return null
        }
        return JsonUtil.fromJsonSafe(json, ServerAffiliationInfo::class.java)
    }

    /**
     * Encodes the server test delay in milliseconds.
     *
     * @param guid The server GUID.
     * @param testResult The test delay in milliseconds.
     */
    fun encodeServerTestDelayMillis(guid: String, testResult: Long) {
        if (guid.isBlank()) {
            return
        }
        val aff = decodeServerAffiliationInfo(guid) ?: ServerAffiliationInfo()
        aff.testDelayMillis = testResult
        serverAffStorage.encode(guid, JsonUtil.toJson(aff))
    }

    /**
     * Clears all test delay results.
     *
     * @param keys The list of server GUIDs.
     */
    fun clearAllTestDelayResults(keys: List<String>?) {
        keys?.forEach { key ->
            decodeServerAffiliationInfo(key)?.let { aff ->
                aff.testDelayMillis = 0
                serverAffStorage.encode(key, JsonUtil.toJson(aff))
            }
        }
    }

    /**
     * Removes the server when its last check failed.
     *
     * @param guid The server GUID.
     * @return The number of server configurations removed.
     */
    fun removeInvalidServer(guid: String): Int {
        if ((decodeServerAffiliationInfo(guid)?.testDelayMillis ?: 0L) >= 0L) return 0
        removeServer(guid)
        return 1
    }

    /**
     * Encodes the raw server configuration.
     *
     * @param guid The server GUID.
     * @param config The raw server configuration.
     */
    fun encodeServerRaw(guid: String, config: String) {
        serverRawStorage.encode(guid, config)
    }

    /**
     * Decodes the raw server configuration.
     *
     * @param guid The server GUID.
     * @return The raw server configuration.
     */
    fun decodeServerRaw(guid: String): String? {
        return serverRawStorage.decodeString(guid)
    }

    /**
     * Removes profile payloads that are provably absent from their raw SUB_SERVERS_* index.
     *
     * SUB_IDS and SUB are intentionally ignored: either store can be missing after MMKV
     * recovery while the group indexes still identify live profiles. If any group index or
     * profile payload needed for a decision is unreadable, that data is preserved.
     *
     * @return The number of profile payloads removed, or null if cleanup could not run safely.
     */
    internal fun removeOrphanedServerProfiles(): Int? = synchronized(mainStorage) {
        mainStorage.lock()
        try {
            val indexedServersBySubscription = mainStorage.allKeys().orEmpty()
                .asSequence()
                .filter { key -> key.startsWith(KEY_SUB_SERVER_PREFIX) }
                .associate { key ->
                    val subscriptionId = key.removePrefix(KEY_SUB_SERVER_PREFIX)
                    val json = mainStorage.decodeString(key)
                    val serverIds = if (json.isNullOrBlank()) {
                        null
                    } else {
                        JsonUtil.fromJsonSafe(json, Array<String>::class.java)?.toSet()
                    }
                    subscriptionId to serverIds
                }

            val profiles = profileFullStorage.allKeys().orEmpty().map { guid ->
                StoredProfileReference(
                    guid = guid,
                    subscriptionId = decodeServerConfig(guid)?.subscriptionId,
                )
            }
            val orphans = OrphanProfileCleaner.findOrphans(
                profiles = profiles,
                indexedServersBySubscription = indexedServersBySubscription,
                selectedServer = getSelectServer(),
            ) ?: return@synchronized null

            removeProfilePayloads(orphans)
            // Older versions left the raw configuration behind when a server was deleted. A raw entry
            // is always written after its profile, so one without a profile belongs to no server.
            // An empty profile store can also mean a damaged one, so then nothing is removed.
            if (profiles.isNotEmpty()) {
                val profileGuids = profiles.mapTo(HashSet()) { it.guid }
                removeProfilePayloads(serverRawStorage.allKeys().orEmpty().filter { it !in profileGuids })
            }
            orphans.size
        } finally {
            mainStorage.unlock()
        }
    }

    //endregion

    //region Subscriptions

    private fun getSubscriptionId(subscriptionId: String?): String {
        return subscriptionId?.ifEmpty { DEFAULT_SUBSCRIPTION_ID } ?: DEFAULT_SUBSCRIPTION_ID
    }

    /**
     * Initializes the subscription list.
     */
    private fun initSubsList() {
        val subsList = decodeSubsList()
        if (subsList.isNotEmpty()) {
            return
        }
        subStorage.allKeys()?.forEach { key ->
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
            val json = subStorage.decodeString(key)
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
        withProfileIndexLock {
            subStorage.remove(subid)
            val subsList = decodeSubsList()
            subsList.remove(subid)
            encodeSubsList(subsList)

            removeServerViaSubid(subid)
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
        withProfileIndexLock {
            subStorage.encode(key, JsonUtil.toJson(subItem))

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
        val json = subStorage.decodeString(subscriptionId) ?: return null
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
        withProfileIndexLock {
            val stored = decodeSubscription(id) ?: return@withProfileIndexLock null
            val changed = change(stored) ?: return@withProfileIndexLock stored
            if (!subStorage.encode(id, JsonUtil.toJson(changed))) {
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
        mainStorage.encode(KEY_SUB_IDS, JsonUtil.toJson(subsList))
    }

    /**
     * Decodes the subscription list.
     *
     * @return The list of subscription IDs.
     */
    fun decodeSubsList(): MutableList<String> {
        val json = mainStorage.decodeString(KEY_SUB_IDS)
        return if (json.isNullOrBlank()) {
            mutableListOf()
        } else {
            // Keep the first occurrence so a damaged index cannot produce duplicate Compose keys.
            JsonUtil.fromJsonSafe(json, Array<String>::class.java)?.distinct()?.toMutableList() ?: mutableListOf()
        }
    }

    private fun storeSubscriptionItem(id: String, item: SubscriptionItem) =
        requireStorageWrite(subStorage.encode(id, JsonUtil.toJson(item)), "Failed to save a group")

    private fun storeSubsList(ids: List<String>) =
        requireStorageWrite(mainStorage.encode(KEY_SUB_IDS, JsonUtil.toJson(ids)), "Failed to save the list of groups")

    private fun storeProfile(guid: String, profile: ProfileItem) =
        requireStorageWrite(profileFullStorage.encode(guid, JsonUtil.toJson(profile)), "Failed to save a server")

    private fun storeServerList(guids: List<String>, id: String) =
        requireStorageWrite(persistServerList(guids, id), "Failed to save the servers of a group")

    /**
     * Moves the servers of the user out of the subscriptions into "Manual" and dissolves the groups without a link.
     *
     * A server is listed in its new group before it leaves the old one, and a group disappears last. So every server
     * stays reachable whenever the work is cut short, and doing it again finishes it.
     *
     * @return False when a write failed; the caller must then repeat it later.
     */
    internal fun moveUserServersToManual(): Boolean = withProfileIndexLock {
        try {
            adoptManualSubscription()
            val groups = decodeSubscriptions().filter { it.guid != DEFAULT_SUBSCRIPTION_ID }
            val dissolved = groups.filter { it.subscription.url.isBlank() }
            val manual = decodeSubscription(DEFAULT_SUBSCRIPTION_ID) ?: SubscriptionItem(remarks = DEFAULT_SUBSCRIPTION_REMARKS)
            val manualServers = decodeServerList(DEFAULT_SUBSCRIPTION_ID)
            if (dissolved.size == 1 && manualServers.isEmpty() && manual.chain() == NO_CHAIN) {
                manual.prevProfile = dissolved.single().subscription.prevProfile
                manual.nextProfile = dissolved.single().subscription.nextProfile
            }
            manual.enabled = true
            storeSubscriptionItem(DEFAULT_SUBSCRIPTION_ID, manual)

            groups.forEach { (id, item) ->
                val servers = decodeServerList(id)
                val moving = if (item.url.isBlank()) servers
                else servers.filter { guid -> decodeServerConfig(guid)?.let { isUserServer(it, item) } == true }
                if (moving.isEmpty()) return@forEach
                // A server must not silently go out through a chain it did not have; one without a group has none.
                val owner = if (manual.chain() == NO_CHAIN || manual.chain() == item.chain()) DEFAULT_SUBSCRIPTION_ID else ""
                moving.forEach { guid ->
                    decodeServerConfig(guid)?.let { storeProfile(guid, it.copy(subscriptionId = owner)) }
                }
                manualServers.addAll(moving.filter { it !in manualServers })
                storeServerList(manualServers, DEFAULT_SUBSCRIPTION_ID)
                if (item.url.isNotBlank()) storeServerList(servers - moving.toSet(), id)
            }

            val gone = dissolved.map { it.guid }.toSet()
            if (gone.isNotEmpty()) {
                decodeAllServerList().distinct().forEach { guid ->
                    val profile = decodeServerConfig(guid) ?: return@forEach
                    if (profile.policyGroupSubscriptionId in gone) {
                        storeProfile(guid, profile.copy(policyGroupSubscriptionId = DEFAULT_SUBSCRIPTION_ID))
                    }
                }
                if (decodeSettingsString(AppConfig.CACHE_SUBSCRIPTION_ID) in gone) {
                    encodeSettings(AppConfig.CACHE_SUBSCRIPTION_ID, DEFAULT_SUBSCRIPTION_ID)
                }
            }
            val ids = decodeSubsList().filter { it != DEFAULT_SUBSCRIPTION_ID && it !in gone } + DEFAULT_SUBSCRIPTION_ID
            if (ids != decodeSubsList()) storeSubsList(ids)
            gone.forEach { id ->
                subStorage.remove(id)
                mainStorage.remove(serverListKey(id))
            }
            true
        } catch (e: ProfileStorageException) {
            LogUtil.e(TAG, "Failed to move the servers of the user, the next start repeats it", e)
            false
        }
    }

    /** "Manual" could be given a link once, and then it was a subscription: it becomes one, and an empty "Manual" follows. */
    private fun adoptManualSubscription() {
        val item = decodeSubscription(DEFAULT_SUBSCRIPTION_ID)?.takeIf { it.url.isNotBlank() } ?: return
        val id = adoptedSubscriptionId(item.url)
        val servers = decodeServerList(DEFAULT_SUBSCRIPTION_ID)
        servers.forEach { guid -> decodeServerConfig(guid)?.let { storeProfile(guid, it.copy(subscriptionId = id)) } }
        storeSubscriptionItem(id, item.copy(remarks = adoptedSubscriptionName(item)))
        storeServerList((decodeServerList(id) + servers).distinct(), id)
        storeSubsList(decodeSubsList().filter { it != id && it != DEFAULT_SUBSCRIPTION_ID } + id + DEFAULT_SUBSCRIPTION_ID)
        storeServerList(emptyList(), DEFAULT_SUBSCRIPTION_ID)
        storeSubscriptionItem(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = DEFAULT_SUBSCRIPTION_REMARKS))
    }

    //endregion

    //region Asset

    /**
     * Decodes the asset URLs.
     *
     * @return The list of asset URLs.
     */
    fun decodeAssetUrls(): List<AssetUrlCache> {
        val assetUrlItems = mutableListOf<AssetUrlCache>()
        assetStorage.allKeys()?.forEach { key ->
            val json = assetStorage.decodeString(key)
            if (!json.isNullOrBlank()) {
                val item = JsonUtil.fromJsonSafe(json, AssetUrlItem::class.java) ?: AssetUrlItem()
                assetUrlItems.add(AssetUrlCache(key, item))
            }
        }
        return assetUrlItems.sortedBy { it.assetUrl.addedTime }
    }

    /**
     * Removes the asset URL.
     *
     * @param assetid The asset ID.
     */
    fun removeAssetUrl(assetid: String) {
        assetStorage.remove(assetid)
    }

    /**
     * Encodes the asset.
     *
     * @param assetid The asset ID.
     * @param assetItem The asset item.
     */
    fun encodeAsset(assetid: String, assetItem: AssetUrlItem) {
        val key = assetid.ifBlank { Utils.getUuid() }
        assetStorage.encode(key, JsonUtil.toJson(assetItem))
    }

    /**
     * Decodes the asset.
     *
     * @param assetid The asset ID.
     * @return The asset item.
     */
    fun decodeAsset(assetid: String): AssetUrlItem? {
        val json = assetStorage.decodeString(assetid) ?: return null
        return JsonUtil.fromJsonSafe(json, AssetUrlItem::class.java)
    }

    //endregion

    //region Routing

    /**
     * Decodes the routing rulesets.
     *
     * @return The list of routing rulesets.
     */
    fun decodeRoutingRulesets(): MutableList<RulesetItem>? {
        val ruleset = settingsStorage.decodeString(PREF_ROUTING_RULESET)
        if (ruleset.isNullOrEmpty()) return null
        return JsonUtil.fromJsonSafe(ruleset, Array<RulesetItem>::class.java)?.toMutableList() ?: mutableListOf()
    }

    /**
     * Encodes the routing rulesets.
     *
     * @param rulesetList The list of routing rulesets.
     */
    fun encodeRoutingRulesets(rulesetList: MutableList<RulesetItem>?) {
        if (rulesetList.isNullOrEmpty())
            encodeSettings(PREF_ROUTING_RULESET, "")
        else
            encodeSettings(PREF_ROUTING_RULESET, JsonUtil.toJson(rulesetList))
    }

    //endregion

    //region settings
    /**
     * Encodes the settings.
     *
     * @param key The settings key.
     * @param value The settings value.
     * @return Whether the encoding was successful.
     */
    fun encodeSettings(key: String, value: String?): Boolean {
        return settingsStorage.encode(key, value)
    }

    /**
     * Encodes the settings.
     *
     * @param key The settings key.
     * @param value The settings value.
     * @return Whether the encoding was successful.
     */
    fun encodeSettings(key: String, value: Int): Boolean {
        return settingsStorage.encode(key, value)
    }

    /**
     * Encodes the settings.
     *
     * @param key The settings key.
     * @param value The settings value.
     * @return Whether the encoding was successful.
     */
    fun encodeSettings(key: String, value: Long): Boolean {
        return settingsStorage.encode(key, value)
    }

    /**
     * Encodes the settings.
     *
     * @param key The settings key.
     * @param value The settings value.
     * @return Whether the encoding was successful.
     */
    fun encodeSettings(key: String, value: Float): Boolean {
        return settingsStorage.encode(key, value)
    }

    /**
     * Encodes the settings.
     *
     * @param key The settings key.
     * @param value The settings value.
     * @return Whether the encoding was successful.
     */
    fun encodeSettings(key: String, value: Boolean): Boolean {
        return settingsStorage.encode(key, value)
    }

    /**
     * Encodes the settings.
     *
     * @param key The settings key.
     * @param value The settings value.
     * @return Whether the encoding was successful.
     */
    fun encodeSettings(key: String, value: MutableSet<String>): Boolean {
        return settingsStorage.encode(key, value)
    }

    /**
     * Changes one setting as it is now, so that a change made meanwhile, here or in another process, is not lost.
     *
     * @param change Gets the stored value and returns the new one, or null to leave the stored one.
     * @return Whether a new value was stored.
     */
    fun updateSettings(key: String, change: (String?) -> String?): Boolean {
        synchronized(settingsStorage) {
            settingsStorage.lock()
            try {
                return settingsStorage.encode(key, change(settingsStorage.decodeString(key)) ?: return false)
            } finally {
                settingsStorage.unlock()
            }
        }
    }

    /** Stores the login and the password of the local proxy together, restoring the former ones on failure. */
    fun encodeProxyCredentials(credentials: ProxyCredentials): Boolean {
        val pair = mapOf(
            AppConfig.PREF_SOCKS_USERNAME to credentials.username,
            AppConfig.PREF_SOCKS_PASSWORD to credentials.password,
        )
        synchronized(settingsStorage) {
            settingsStorage.lock()
            try {
                val previous = pair.mapValues { settingsStorage.decodeString(it.key) }
                if (pair.all { settingsStorage.encode(it.key, it.value) }) return true
                previous.forEach { (key, value) ->
                    if (value == null) settingsStorage.remove(key) else settingsStorage.encode(key, value)
                }
                LogUtil.e(AppConfig.TAG, "Failed to save the login and password of the local proxy")
                return false
            } finally {
                settingsStorage.unlock()
            }
        }
    }

    /**
     * Decodes the settings string.
     *
     * @param key The settings key.
     * @return The settings value.
     */
    fun decodeSettingsString(key: String): String? {
        return settingsStorage.decodeString(key)
    }

    /**
     * Decodes the settings string.
     *
     * @param key The settings key.
     * @param defaultValue The default value.
     * @return The settings value.
     */
    fun decodeSettingsString(key: String, defaultValue: String?): String? {
        return settingsStorage.decodeString(key, defaultValue)
    }

    /** Removes [keys] in one operation, so their readers fall back to the defaults. */
    fun removeSettings(keys: Array<String>) = settingsStorage.removeValuesForKeys(keys)

    /**
     * Decodes the settings integer.
     *
     * @param key The settings key.
     * @param defaultValue The default value.
     * @return The settings value.
     */
    fun decodeSettingsInt(key: String, defaultValue: Int): Int {
        return settingsStorage.decodeInt(key, defaultValue)
    }

    /**
     * Decodes the settings long.
     *
     * @param key The settings key.
     * @param defaultValue The default value.
     * @return The settings value.
     */
    fun decodeSettingsLong(key: String, defaultValue: Long): Long {
        return settingsStorage.decodeLong(key, defaultValue)
    }

    /**
     * Decodes the settings float.
     *
     * @param key The settings key.
     * @param defaultValue The default value.
     * @return The settings value.
     */
    fun decodeSettingsFloat(key: String, defaultValue: Float): Float {
        return settingsStorage.decodeFloat(key, defaultValue)
    }

    /**
     * Decodes the settings boolean.
     *
     * @param key The settings key.
     * @return The settings value.
     */
    fun decodeSettingsBool(key: String): Boolean {
        return settingsStorage.decodeBool(key, false)
    }

    /**
     * Decodes the settings boolean.
     *
     * @param key The settings key.
     * @param defaultValue The default value.
     * @return The settings value.
     */
    fun decodeSettingsBool(key: String, defaultValue: Boolean): Boolean {
        return settingsStorage.decodeBool(key, defaultValue)
    }

    /**
     * Decodes the settings string set.
     *
     * @param key The settings key.
     * @return The settings value.
     */
    fun decodeSettingsStringSet(key: String): MutableSet<String>? {
        return settingsStorage.decodeStringSet(key)
    }


    /**
     * Encodes the start on boot setting.
     *
     * @param startOnBoot Whether to start on boot.
     */
    fun encodeStartOnBoot(startOnBoot: Boolean) {
        encodeSettings(PREF_IS_BOOTED, startOnBoot)
    }

    /**
     * Whether a connection that was on comes back after a reboot or an update of the app.
     * On unless the user turned it off.
     */
    fun decodeStartOnBoot(): Boolean {
        return decodeSettingsBool(PREF_IS_BOOTED, true)
    }

    /** True only when the user turned the setting on; its default does not count. */
    fun hasChosenStartOnBoot(): Boolean {
        return decodeSettingsBool(PREF_IS_BOOTED, false)
    }

    /**
     * Records whether the connection is on, in any run mode. The service writes true once the core runs; false
     * follows a stop by the user and a loss that was reported to them. A service killed by the system changes
     * nothing, because the user did not turn it off.
     *
     * @param on The state, or null to forget it.
     */
    fun encodeSessionOn(on: Boolean?) {
        if (on == null) removeSettings(arrayOf(PREF_SESSION_ON)) else encodeSettings(PREF_SESSION_ON, on.toString())
    }

    /** @return The recorded state, null when nothing was recorded on this device yet. */
    fun decodeSessionOn(): Boolean? = decodeSettingsString(PREF_SESSION_ON)?.toBooleanStrictOrNull()

    //endregion

    //region WebDAV

    /**
     * Encodes the WebDAV config as JSON into storage.
     */
    fun encodeWebDavConfig(config: WebDavConfig): Boolean {
        return mainStorage.encode(KEY_WEBDAV_CONFIG, JsonUtil.toJson(config))
    }

    /**
     * Decodes the WebDAV config from storage.
     */
    fun decodeWebDavConfig(): WebDavConfig? {
        val json = mainStorage.decodeString(KEY_WEBDAV_CONFIG) ?: return null
        return JsonUtil.fromJsonSafe(json, WebDavConfig::class.java)
    }

    //endregion

    //region Compose helpers for Settings

    /**
     * MMKV-backed String state, auto-persists and notifies on change.
     */
    @Composable
    fun rememberMmkvString(
        key: String,
        default: String = ""
    ): MutableState<String> {
        val state = remember(key) {
            mutableStateOf(decodeSettingsString(key, default) ?: default)
        }

        LaunchedEffect(key) {
            snapshotFlow { state.value }
                .drop(1)
                .distinctUntilChanged()
                .collectLatest { value ->
                    encodeSettings(key, value)
                    SettingsChangeManager.notifySettingChanged(key)
                }
        }
        return state
    }

    /**
     * MMKV-backed Boolean state, auto-persists and notifies on change.
     */
    @Composable
    fun rememberMmkvBool(
        key: String,
        default: Boolean = false
    ): MutableState<Boolean> {
        val state = remember(key) {
            mutableStateOf(decodeSettingsBool(key, default))
        }

        LaunchedEffect(key) {
            snapshotFlow { state.value }
                .drop(1)
                .distinctUntilChanged()
                .collectLatest { value ->
                    encodeSettings(key, value)
                    SettingsChangeManager.notifySettingChanged(key)
                }
        }
        return state
    }

    //endregion
}

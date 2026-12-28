package pro.depworks.frostmost.handler

import android.content.Context
import android.content.res.AssetManager
import android.os.Build
import android.text.TextUtils
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.AppConfig.ANG_PACKAGE
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.AppConfig.GEOIP_PRIVATE
import pro.depworks.frostmost.AppConfig.GEOSITE_PRIVATE
import pro.depworks.frostmost.AppConfig.TAG_DIRECT
import pro.depworks.frostmost.AppConfig.VPN
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.dto.V2rayConfig
import pro.depworks.frostmost.dto.entities.GroupApps
import pro.depworks.frostmost.dto.entities.GroupRules
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.enums.RoutingType
import pro.depworks.frostmost.enums.VpnInterfaceAddressConfig
import pro.depworks.frostmost.handler.MmkvManager.decodeAllServerList
import pro.depworks.frostmost.handler.MmkvManager.decodeServerConfig
import pro.depworks.frostmost.handler.SubscriptionStore.decodeSubsList
import pro.depworks.frostmost.handler.SubscriptionStore.decodeSubscription
import pro.depworks.frostmost.handler.SubscriptionStore.encodeSubscription
import pro.depworks.frostmost.handler.SubscriptionStore.removeSubscription
import pro.depworks.frostmost.util.JsonUtil
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.io.FileOutputStream
import java.util.UUID
import pro.depworks.frostmost.extension.moveItem
import kotlin.random.Random

object SettingsManager {

    @Volatile
    private var systemHttpPort: Int? = null

    /** Brings the stored data to the form of this version: at every start and after a backup has replaced it. */
    fun initApp(context: Context) {
        ensureDefaultSettings()
        initRoutingRulesets(context)
        migrateServerListToSubscriptions()
        migrateUserServers()
        giveGroupsTheirSettings(context)
        migrateHysteria2PinSHA256()
        migrateHevTunnelTimeout()
    }

    /**
     * Initialize routing rulesets.
     * @param context The application context.
     */
    @Synchronized
    private fun initRoutingRulesets(context: Context) {
        val exist = MmkvManager.decodeRoutingRulesets()
        if (exist.isNullOrEmpty()) {
            val rulesetList = getPresetRoutingRulesets(context) ?: return
            fillRoutingIds(rulesetList)
            MmkvManager.encodeRoutingRulesets(rulesetList)
        }
    }

    /**
     * Up to 1.1.1 all groups had common rules and one list of apps: each of them starts with a copy. What the user made
     * by hand is protected, so an address the provider sends later does not replace it. A repeated call changes nothing.
     */
    private fun giveGroupsTheirSettings(context: Context) {
        val groups = decodeSubsList().filterNot(GroupSettings::isInitialized)
        if (groups.isEmpty()) return
        val preset = getPresetRoutingRulesets(context) ?: return
        groups.forEach { id ->
            val rules = GroupSettings.rules(id)
            val isPreset = RoutingPresetMatcher.match(rules.rules, mapOf(RoutingType.WHITE_RUSSIA to preset)) != null
            GroupSettings.initialize(id, rules.copy(isProtected = !isPreset), GroupSettings.apps(id))
        }
    }

    /**
     * Stores a new subscription. It starts with the default rules and with the VPN for all apps, whatever the others have.
     * @return The id of the subscription.
     */
    fun createSubscription(item: SubscriptionItem, context: Context = FrostMostApplication.application): String {
        val id = Utils.getUuid()
        val rules = getPresetRoutingRulesets(context)?.also(::fillRoutingIds)?.let { GroupRules(rules = it) }
        GroupSettings.initialize(id, rules, GroupApps())
        return encodeSubscription(id, item)
    }

    /**
     * Get preset routing rulesets.
     * @param context The application context.
     * @param type The routing preset type.
     * @return A mutable list of RulesetItem.
     */
    private fun getPresetRoutingRulesets(context: Context, type: RoutingType = RoutingType.WHITE_RUSSIA): MutableList<RulesetItem>? {
        val assets = Utils.readTextFromAssets(context, type.fileName)
        if (TextUtils.isEmpty(assets)) {
            return null
        }

        return JsonUtil.fromJsonSafe(assets, Array<RulesetItem>::class.java)?.toMutableList()
    }

    /**
     * Detect which routing preset the current unlocked rules of a group equal.
     * @param context The application context.
     * @param groupId The subscription or "Manual".
     * @return The matching preset, or null for custom rules.
     */
    fun currentRoutingPreset(context: Context, groupId: String): RoutingType? {
        val presets = RoutingType.entries.mapNotNull { type ->
            getPresetRoutingRulesets(context, type)?.let { type to it }
        }.toMap()
        return RoutingPresetMatcher.match(GroupSettings.rules(groupId).rules, presets)
    }

    /**
     * Replaces the unlocked rules of a group with a preset.
     * @param context The application context.
     * @param groupId The subscription or "Manual".
     * @param type The routing preset type.
     */
    fun resetRoutingRulesetsFromPresets(context: Context, groupId: String, type: RoutingType) {
        val preset = getPresetRoutingRulesets(context, type) ?: return
        editRules(groupId) { replaceUnlockedRules(it, preset) }
    }

    /**
     * Replaces the unlocked rules of a group.
     * @param groupId The subscription or "Manual".
     * @param content The content of the rulesets.
     * @return True if successful, false otherwise.
     */
    fun resetRoutingRulesets(groupId: String, content: String?): Boolean {
        val incoming = parseRoutingRulesets(content) ?: return false
        return editRules(groupId) { replaceUnlockedRules(it, incoming) }
    }

    /**
     * Adds routing rulesets from an http(s)-downloaded file alongside the stored ones, without
     * replacing any unlocked set (unlike [resetRoutingRulesets]). The JSON is parsed and validated
     * before storage is touched, so a malformed payload leaves the rules unchanged.
     *
     * @param groupId The subscription or "Manual".
     * @param content The content of the rulesets, a JSON array of rulesets.
     * @return True when at least one incoming set was appended, false when the content held none.
     */
    fun addRoutingRulesets(groupId: String, content: String?): Boolean {
        val incoming = parseRoutingRulesets(content) ?: return false
        return editRules(groupId) { RoutingRulesetAdd.merge(it, incoming).also(::fillRoutingIds) }
    }

    /** The rules in [content], null when it holds none or is not a list of rules. */
    internal fun parseRoutingRulesets(content: String?): List<RulesetItem>? {
        if (content.isNullOrBlank()) return null
        // Gson keeps a null inside the list, whatever the type says.
        return JsonUtil.fromJsonSafe(content, Array<RulesetItem?>::class.java)?.filterNotNull()?.takeIf { it.isNotEmpty() }
    }

    /** The locked rules of [current] stay in front, everything else gives way to [incoming]. */
    internal fun replaceUnlockedRules(current: List<RulesetItem>, incoming: List<RulesetItem>): List<RulesetItem> =
        (current.filter { it.locked == true } + incoming).also(::fillRoutingIds)

    /** A change by the user: it also protects the rules, or the next update would undo it. Null changes nothing. */
    private fun editRules(groupId: String, change: (List<RulesetItem>) -> List<RulesetItem>?): Boolean =
        GroupSettings.updateRules(groupId) { stored ->
            fillRoutingIds(stored.rules)
            change(stored.rules)?.let { stored.copy(rules = it, isProtected = true) }
        }

    // A reimport can contain a retained locked rule. Keep the first ID and disambiguate copies.
    private fun fillRoutingIds(items: List<RulesetItem>): Boolean {
        val seen = mutableSetOf<String>()
        var changed = false
        for (item in items) {
            if (item.id.isNullOrBlank() || !seen.add(item.id)) {
                item.id = UUID.randomUUID().toString()
                seen.add(item.id)
                changed = true
            }
        }
        return changed
    }

    /** The rules of a group. Older ones had no id, and it is stored at once: the screens tell the rules apart by it. */
    fun getRoutingRulesets(groupId: String): List<RulesetItem> {
        val rules = GroupSettings.rules(groupId).rules
        if (!fillRoutingIds(rules)) return rules
        GroupSettings.updateRules(groupId) { stored -> if (fillRoutingIds(stored.rules)) stored else null }
        return GroupSettings.rules(groupId).rules
    }

    fun getRoutingRuleset(groupId: String, id: String): RulesetItem? = getRoutingRulesets(groupId).find { it.id == id }

    fun saveRoutingRuleset(groupId: String, id: String?, item: RulesetItem): Boolean = editRules(groupId) { rules ->
        when {
            id == null -> listOf(item.copy(id = UUID.randomUUID().toString())) + rules
            rules.none { it.id == id } -> null
            else -> rules.map { if (it.id == id) item.copy(id = id) else it }
        }
    }

    fun removeRoutingRuleset(groupId: String, id: String): Boolean = editRules(groupId) { rules ->
        rules.filter { it.id != id }.takeIf { it.size < rules.size }
    }

    fun setRoutingRuleEnabled(groupId: String, id: String, enabled: Boolean) {
        editRules(groupId) { rules ->
            if (rules.none { it.id == id }) null else rules.map { if (it.id == id) it.copy(enabled = enabled) else it }
        }
    }

    fun moveRoutingRule(groupId: String, fromId: String, toId: String) {
        editRules(groupId) { stored ->
            val rules = stored.toMutableList()
            val from = rules.indexOfFirst { it.id == fromId }
            val to = rules.indexOfFirst { it.id == toId }
            rules.takeIf { it.moveItem(from, to) }
        }
    }

    /**
     * Check if routing rulesets bypass LAN.
     * @return True if bypassing LAN, false otherwise.
     */
    fun routingRulesetsBypassLan(): Boolean {
        val vpnBypassLan = MmkvManager.decodeSettingsString(AppConfig.PREF_VPN_BYPASS_LAN, AppConfig.DEFAULT_VPN_BYPASS_LAN)
        if (vpnBypassLan == "1") {
            return true
        } else if (vpnBypassLan == "2") {
            return false
        }

        val guid = MmkvManager.getSelectServer() ?: return false
        val config = decodeServerConfig(guid) ?: return false
        if (config.configType == EConfigType.CUSTOM) {
            val raw = MmkvManager.decodeServerRaw(guid) ?: return false
            val v2rayConfig = JsonUtil.fromJsonSafe(raw, V2rayConfig::class.java)
            val exist = v2rayConfig?.routing?.rules?.filter { it.outboundTag == TAG_DIRECT }?.any {
                it.domain?.contains(GEOSITE_PRIVATE) == true || it.ip?.contains(GEOIP_PRIVATE) == true
            }
            return exist == true
        }

        return GroupSettings.rules(config.subscriptionId).rules.filter { it.enabled && it.outboundTag == TAG_DIRECT }.any {
            it.domain?.contains(GEOSITE_PRIVATE) == true || it.ip?.contains(GEOIP_PRIVATE) == true
        }
    }

    /**
     * Get server via remarks.
     * @param remarks The remarks of the server.
     * @return The ProfileItem.
     */
    fun getServerViaRemarks(remarks: String?): ProfileItem? {
        if (remarks.isNullOrEmpty()) {
            return null
        }
        val serverList = decodeAllServerList()
        return serverList
            .asSequence()
            .mapNotNull { guid -> decodeServerConfig(guid) }
            .firstOrNull { it.remarks == remarks }
    }

    /**
     * Collects non-empty profile remarks while excluding specific config types.
     */
    fun getProfileRemarks(excludeConfigTypes: Set<EConfigType> = setOf(EConfigType.CUSTOM)): List<String> {
        return decodeAllServerList()
            .asSequence()
            .mapNotNull { guid -> decodeServerConfig(guid) }
            .filter { profile -> profile.configType !in excludeConfigTypes }
            .map { it.remarks.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()
    }

    /** Removes a subscription with its servers. "Manual" is not one and always stays. */
    fun removeSubscriptionWithDefault(subid: String) {
        if (isManualGroup(subid)) return
        SubscriptionUpdater.cancelOne(subId = subid)
        removeSubscription(subid)
        ensureDefaultSubscription()
    }

    /**
     * Get the SOCKS port.
     * @return The SOCKS port.
     */
    fun getSocksPort(): Int {
        val port =
            if (IsDynamicSocksPort()) {
                MmkvManager.decodeSettingsString(AppConfig.PREF_RUNTIME_SOCKS_PORT)?.toIntOrNull()
                    ?: refreshRuntimeSocksPort()
            } else {
                Utils.parseInt(MmkvManager.decodeSettingsString(AppConfig.PREF_SOCKS_PORT), AppConfig.PORT_SOCKS.toInt())
            }
        return port ?: AppConfig.PORT_SOCKS.toInt()
    }

    /**
     * Chooses the dynamic port, if it is on. Only the process that starts the core may call this for a start:
     * changing the port under a running core would send every other process to a closed one.
     */
    @Synchronized
    fun refreshRuntimeSocksPort(): Int? {
        if (!IsDynamicSocksPort()) return null
        val port = generateRandomSocksPort()
        MmkvManager.encodeSettings(AppConfig.PREF_RUNTIME_SOCKS_PORT, port.toString())
        return port
    }

    fun getSocksUsername(): String? {
        return MmkvManager.decodeSettingsString(AppConfig.PREF_SOCKS_USERNAME)?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun getSocksPassword(): String? {
        return MmkvManager.decodeSettingsString(AppConfig.PREF_SOCKS_PASSWORD)?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** The login and the password of the local proxy, null unless both are set: one alone protects nothing. */
    fun getProxyCredentials(): ProxyCredentials? {
        return ProxyCredentials(getSocksUsername() ?: return null, getSocksPassword() ?: return null)
    }

    /** Keeps what is set and generates what is missing. Null when the pair could not be saved. */
    fun ensureProxyCredentials(): ProxyCredentials? =
        getProxyCredentials() ?: saveProxyCredentials(getSocksUsername(), getSocksPassword())

    /** Replaces both the login and the password. Null when they could not be saved; the former ones then stay. */
    fun renewProxyCredentials(): ProxyCredentials? = saveProxyCredentials(username = null, password = null)

    private fun saveProxyCredentials(username: String?, password: String?): ProxyCredentials? {
        val random = SecureRandom()
        fun generate(alphabet: String, length: Int) =
            String(CharArray(length) { alphabet[random.nextInt(alphabet.length)] })
        return ProxyCredentials(
            username = username ?: generate(PROXY_LOGIN_ALPHABET, length = 8),
            password = password ?: generate(PROXY_PASSWORD_ALPHABET, length = 16),
        ).takeIf(MmkvManager::encodeProxyCredentials)
    }

    /**
     * Chooses the port Android is told about when a VPN interface is established, null when there is no system proxy.
     *
     * ProxyInfo cannot carry a login, so with one set the system proxy gets an HTTP entrance of its own, without a
     * password and on the loopback only. The port lives as long as the interface: a reloaded core must listen on it again.
     */
    fun prepareSystemHttpProxy(enabled: Boolean): Int? {
        systemHttpPort = null
        if (!enabled) return null
        if (getProxyCredentials() == null) return getHttpPort()
        return try {
            var port = Utils.findRandomFreePort()
            while (port == getSocksPort()) port = Utils.findRandomFreePort()
            systemHttpPort = port
            port
        } catch (e: IOException) {
            LogUtil.e(AppConfig.TAG, "No free port for the system HTTP proxy, the VPN works without it", e)
            null
        }
    }

    /** The port of the separate entrance for the system proxy, null when there is none. */
    fun getSystemHttpPort(): Int? = systemHttpPort

    /**
     * Get the HTTP port.
     * @return The HTTP port.
     */
    fun getHttpPort(): Int {
        return getSocksPort() + if (Utils.isXray()) 0 else 1
    }

    private fun IsDynamicSocksPort(): Boolean {
        return MmkvManager.decodeSettingsBool(AppConfig.PREF_DYNAMIC_SOCKS_PORT, false)
    }

    private fun generateRandomSocksPort(): Int {
        return Random.nextInt(10000, 65535)
    }

    /**
     * Initialize assets.
     * @param context The application context.
     * @param assets The AssetManager.
     */
    fun initAssets(context: Context, assets: AssetManager) {
        val extFolder = Utils.userAssetPath(context)

        try {
            val geo = arrayOf(AppConfig.GEOSITE_DAT, AppConfig.GEOIP_DAT, AppConfig.GEOIP_ONLY_CN_PRIVATE_DAT)
            assets.list("")
                ?.filter { geo.contains(it) }
                ?.filter { !File(extFolder, it).exists() }
                ?.forEach {
                    val target = File(extFolder, it)
                    // Copy under a temp name: a file with the final name is always whole.
                    val targetTemp = File(extFolder, it + "_temp")
                    try {
                        assets.open(it).use { input ->
                            FileOutputStream(targetTemp).use { output ->
                                input.copyTo(output)
                            }
                        }
                        if (targetTemp.renameTo(target)) {
                            LogUtil.i(AppConfig.TAG, "Copied from apk assets folder to ${target.absolutePath}")
                        } else {
                            LogUtil.e(ANG_PACKAGE, "Failed to rename ${targetTemp.absolutePath} to ${target.absolutePath}")
                            targetTemp.delete()
                        }
                    } catch (e: Exception) {
                        targetTemp.delete()
                        LogUtil.e(ANG_PACKAGE, "asset copy failed", e)
                    }
                }
        } catch (e: Exception) {
            LogUtil.e(ANG_PACKAGE, "asset copy failed", e)
        }
    }

    /**
     * Get domestic DNS servers from preference.
     * @return A list of domestic DNS servers.
     */
    fun getDomesticDnsServers(): List<String> {
        val domesticDns =
            MmkvManager.decodeSettingsString(AppConfig.PREF_DOMESTIC_DNS) ?: AppConfig.DNS_DIRECT
        val ret = domesticDns.split(",").filter { Utils.isPureIpAddress(it) || Utils.isCoreDNSAddress(it) }
        if (ret.isEmpty()) {
            return listOf(AppConfig.DNS_DIRECT)
        }
        return ret
    }

    /**
     * Get remote DNS servers from preference.
     * @return A list of remote DNS servers.
     */
    fun getRemoteDnsServers(): List<String> {
        val remoteDns =
            MmkvManager.decodeSettingsString(AppConfig.PREF_REMOTE_DNS) ?: AppConfig.DNS_PROXY
        val ret = remoteDns.split(",").filter { Utils.isPureIpAddress(it) || Utils.isCoreDNSAddress(it) }
        if (ret.isEmpty()) {
            return listOf(AppConfig.DNS_PROXY)
        }
        return ret
    }

    /**
     * Get VPN DNS servers from preference.
     * @return A list of VPN DNS servers.
     */
    fun getVpnDnsServers(): List<String> {
        val vpnDns = MmkvManager.decodeSettingsString(AppConfig.PREF_VPN_DNS) ?: AppConfig.DNS_VPN
        return vpnDns.split(",").filter { Utils.isPureIpAddress(it) }
    }

    /**
     * Get delay test URL.
     * @param second Whether to use the second URL.
     * @return The delay test URL.
     */
    fun getDelayTestUrl(second: Boolean = false): String {
        return if (second) {
            AppConfig.DELAY_TEST_URL2
        } else {
            MmkvManager.decodeSettingsString(AppConfig.PREF_DELAY_TEST_URL)
                ?: AppConfig.DELAY_TEST_URL
        }
    }

    /**
     * Retrieves the currently selected VPN interface address configuration.
     * This method reads the user's preference for VPN interface addressing and returns
     * the corresponding configuration containing IPv4 and IPv6 addresses.
     *
     * @return The selected VpnInterfaceAddressConfig instance, or the default configuration
     *         if no valid selection is found or if the stored index is invalid.
     */
    fun getCurrentVpnInterfaceAddressConfig(): VpnInterfaceAddressConfig {
        val selectedIndex = MmkvManager.decodeSettingsString(AppConfig.PREF_VPN_INTERFACE_ADDRESS_CONFIG_INDEX, "0")?.toInt()
        return VpnInterfaceAddressConfig.getConfigByIndex(selectedIndex ?: 0)
    }

    /**
     * Reads the usage alerts already shown for one subscription.
     *
     * A missing or unreadable record reads as "no alert shown yet", which is what makes the first
     * check of a subscription notify. The record never affects the subscription itself, so an
     * invalid value is not an error: it only means the next check may notify once more.
     *
     * @param subId The subscription GUID.
     * @return The flags stored by the previous check, all false when there is no usable record.
     */
    fun readSubscriptionUsageAlertState(subId: String): SubscriptionUsageAlertState {
        if (subId.isEmpty()) {
            return SubscriptionUsageAlertState()
        }
        val raw = MmkvManager.decodeSettingsString(AppConfig.PREF_SUBSCRIPTION_USAGE_ALERT_PREFIX + subId)
            ?: return SubscriptionUsageAlertState()
        val parts = raw.split(ALERT_STATE_SEPARATOR)
        if (parts.size != ALERT_STATE_FLAG_COUNT) {
            return SubscriptionUsageAlertState()
        }
        return SubscriptionUsageAlertState(
            trafficAlert = parts[0] == ALERT_STATE_FLAG_SET,
            trafficDepleted = parts[1] == ALERT_STATE_FLAG_SET,
            expiryAlert = parts[2] == ALERT_STATE_FLAG_SET,
        )
    }

    /**
     * Stores the usage alerts shown for one subscription.
     *
     * @param subId The subscription GUID.
     * @param state The flags that are up after the current check.
     */
    fun writeSubscriptionUsageAlertState(subId: String, state: SubscriptionUsageAlertState) {
        if (subId.isEmpty()) {
            return
        }
        val raw = listOf(
            state.trafficAlert,
            state.trafficDepleted,
            state.expiryAlert,
        ).joinToString(ALERT_STATE_SEPARATOR) { if (it) ALERT_STATE_FLAG_SET else ALERT_STATE_FLAG_UNSET }
        MmkvManager.encodeSettings(AppConfig.PREF_SUBSCRIPTION_USAGE_ALERT_PREFIX + subId, raw)
    }

    /**
     * Get the VPN MTU from settings, defaulting to AppConfig.VPN_MTU.
     */
    fun getVpnMtu(): Int {
        return Utils.parseInt(MmkvManager.decodeSettingsString(AppConfig.PREF_VPN_MTU), AppConfig.VPN_MTU)
    }

    /** How long HEV TUN keeps a silent TCP connection and a UDP session, in seconds. */
    fun getHevTunnelTimeouts(): Pair<Int, Int> {
        fun parse(value: String) = value.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { it.toIntOrNull() }
        val stored = parse(MmkvManager.decodeSettingsString(AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT).orEmpty())
        val (tcp, udp) = parse(AppConfig.HEVTUN_RW_TIMEOUT).filterNotNull()
        return (stored.getOrNull(0) ?: tcp) to (stored.getOrNull(1) ?: udp)
    }

    /**
     * Versions up to 1.0.2rc4 stored their default of 300 seconds, which cut the silent connections push messages
     * arrive on. The stored text does not tell a default from a choice, so it is replaced once and never again.
     */
    internal fun migrateHevTunnelTimeout() {
        val migrationKey = "hev_tunnel_rw_timeout_migrated"
        if (MmkvManager.decodeSettingsBool(migrationKey, false)) return
        if (MmkvManager.decodeSettingsString(AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT) == "300,60") {
            MmkvManager.encodeSettings(AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT, AppConfig.HEVTUN_RW_TIMEOUT)
        }
        MmkvManager.encodeSettings(migrationKey, true)
    }

    /**
     * Whether the core answers DNS itself. On by default behind the VPN interface: otherwise every lookup of every app
     * opens its own connection to the server. The other modes stay as they were unless the user turned it on.
     */
    fun isLocalDnsEnabled(): Boolean =
        MmkvManager.decodeSettingsBool(AppConfig.PREF_LOCAL_DNS_ENABLED, isVpnMode() && localDnsDefault())

    /** With the core answering, the VPN DNS setting has no effect, so a resolver the user chose there keeps it off. */
    fun localDnsDefault(): Boolean =
        MmkvManager.decodeSettingsString(AppConfig.PREF_VPN_DNS).let { it.isNullOrBlank() || it == AppConfig.DNS_VPN }

    /**
     * Check if HEV TUN is being used.
     * @return True if HEV TUN is used, false otherwise.
     */
    fun isUsingHevTun(): Boolean {
        return MmkvManager.decodeSettingsBool(AppConfig.PREF_USE_HEV_TUNNEL, true)
    }

    /**
     * Check if VPN mode is enabled.
     * @return True if VPN mode is enabled, false otherwise.
     */
    fun isVpnMode(): Boolean {
        val mode = MmkvManager.decodeSettingsString(AppConfig.PREF_MODE)
        return mode == null || mode == VPN
    }

    /**
     * Check if a root (system-wide) run mode is selected.
     */
    fun isRootMode(): Boolean {
        return MmkvManager.decodeSettingsBool(AppConfig.PREF_ROOT_MODE_ENABLE, false)
    }

    /**
     *  Check if process routing can be used.
     */
    fun canUseProcessRouting(): Boolean {
        // Android 10+
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return false
        }

        // Must xray tun
        if (isUsingHevTun()) {
            return false
        }

        // Must have route only enabled
        if (MmkvManager.decodeSettingsBool(AppConfig.PREF_ROUTE_ONLY_ENABLED, false) == false) {
            return false
        }

        return true
    }

    /**
     * Whether deleting a server or a subscription asks first. On unless the user turned it off:
     * a deletion cannot be undone.
     */
    fun confirmsRemoval(): Boolean =
        MmkvManager.decodeSettingsBool(AppConfig.PREF_CONFIRM_REMOVE, true)

    // Without the characters that are easily confused when typed on another device.
    private const val PROXY_LOGIN_ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789"
    private const val PROXY_PASSWORD_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ$PROXY_LOGIN_ALPHABET"

    /** Everything the settings screen changes, and nothing else. */
    private val RESETTABLE_KEYS = arrayOf(
        AppConfig.PREF_SNIFFING_ENABLED, AppConfig.PREF_ROUTE_ONLY_ENABLED,
        AppConfig.PREF_LOCAL_DNS_ENABLED, AppConfig.PREF_FAKE_DNS_ENABLED, AppConfig.PREF_APPEND_HTTP_PROXY,
        AppConfig.PREF_VPN_DNS, AppConfig.PREF_VPN_BYPASS_LAN, AppConfig.PREF_VPN_INTERFACE_ADDRESS_CONFIG_INDEX,
        AppConfig.PREF_VPN_MTU, AppConfig.PREF_MUX_ENABLED, AppConfig.PREF_MUX_CONCURRENCY,
        AppConfig.PREF_MUX_XUDP_CONCURRENCY, AppConfig.PREF_MUX_XUDP_QUIC, AppConfig.PREF_FRAGMENT_ENABLED,
        AppConfig.PREF_FRAGMENT_PACKETS, AppConfig.PREF_FRAGMENT_LENGTH, AppConfig.PREF_FRAGMENT_INTERVAL,
        AppConfig.PREF_FRAGMENT_MAXSPLIT, AppConfig.PREF_OBSERVATORY_LEAST_PING_INTERVAL,
        AppConfig.PREF_OBSERVATORY_LEAST_LOAD_INTERVAL, AppConfig.PREF_OBSERVATORY_LEAST_LOAD_METHOD,
        AppConfig.PREF_OBSERVATORY_LEAST_LOAD_SAMPLING, AppConfig.PREF_OBSERVATORY_LEAST_LOAD_TIMEOUT,
        AppConfig.PREF_MODE, AppConfig.PREF_ROOT_MODE_ENABLE, AppConfig.PREF_ROOT_LAN_SHARING,
        AppConfig.PREF_HEV_TUNNEL_LOGLEVEL, AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT, AppConfig.PREF_USE_HEV_TUNNEL,
        AppConfig.PREF_ENABLE_LOCAL_PROXY, AppConfig.PREF_SOCKS_PORT, AppConfig.PREF_DYNAMIC_SOCKS_PORT,
        AppConfig.PREF_SOCKS_USERNAME, AppConfig.PREF_SOCKS_PASSWORD, AppConfig.PREF_SOCKS_ENABLE_UDP,
        AppConfig.PREF_PROXY_SHARING, AppConfig.PREF_SPEED_ENABLED, AppConfig.PREF_CONFIRM_REMOVE,
        AppConfig.PREF_UI_MODE_NIGHT, AppConfig.PREF_DYNAMIC_COLOR, AppConfig.PREF_HOME_SCENE,
        AppConfig.PREF_IPV6_ENABLED, AppConfig.PREF_PREFER_IPV6, AppConfig.PREF_REMOTE_DNS,
        AppConfig.PREF_DOMESTIC_DNS, AppConfig.PREF_DNS_HOSTS, AppConfig.PREF_LOGLEVEL,
        AppConfig.PREF_OUTBOUND_DOMAIN_RESOLVE_METHOD, AppConfig.PREF_IS_BOOTED, AppConfig.PREF_DELAY_TEST_URL,
        AppConfig.PREF_SUBSCRIPTION_TRAFFIC_NOTIFICATION, AppConfig.PREF_SUBSCRIPTION_EXPIRY_NOTIFICATION,
    )

    /**
     * Returns the settings screen to the values of a new installation. The language is not stored here alone, so
     * its owner, [AppLocaleManager], resets it. Subscriptions, servers, rules and chosen apps are not touched.
     */
    fun resetSettings() {
        MmkvManager.removeSettings(RESETTABLE_KEYS)
        ensureDefaultSettings()
    }

    /**
     * Ensure default settings are present in MMKV.
     */
    internal fun ensureDefaultSettings() {
        // The mode is written by the first start of every version, so its absence means a new installation.
        // An existing one keeps its silence about traffic and expiry until the user asks for it, and its local proxy
        // stays as it was: a password would cut off the apps that already use it.
        if (MmkvManager.decodeSettingsString(AppConfig.PREF_MODE).isNullOrEmpty()) {
            MmkvManager.encodeSettings(AppConfig.PREF_SUBSCRIPTION_TRAFFIC_NOTIFICATION, true)
            MmkvManager.encodeSettings(AppConfig.PREF_SUBSCRIPTION_EXPIRY_NOTIFICATION, true)
            ensureProxyCredentials()
        }
        // Write defaults in the exact order requested by the user
        ensureDefaultValue(AppConfig.PREF_MODE, VPN)
        ensureDefaultValue(AppConfig.PREF_VPN_DNS, AppConfig.DNS_VPN)
        ensureDefaultValue(AppConfig.PREF_VPN_MTU, AppConfig.VPN_MTU.toString())
        ensureDefaultValue(AppConfig.PREF_SOCKS_PORT, AppConfig.PORT_SOCKS)
        ensureDefaultValue(AppConfig.PREF_REMOTE_DNS, AppConfig.DNS_PROXY)
        ensureDefaultValue(AppConfig.PREF_DOMESTIC_DNS, AppConfig.DNS_DIRECT)
        ensureDefaultValue(AppConfig.PREF_DELAY_TEST_URL, AppConfig.DELAY_TEST_URL)
        ensureDefaultValue(AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT, AppConfig.HEVTUN_RW_TIMEOUT)
        ensureDefaultValue(AppConfig.PREF_MUX_CONCURRENCY, "8")
        ensureDefaultValue(AppConfig.PREF_MUX_XUDP_CONCURRENCY, AppConfig.DEFAULT_MUX_XUDP_CONCURRENCY)
        ensureDefaultValue(AppConfig.PREF_FRAGMENT_LENGTH, "50-100")
        ensureDefaultValue(AppConfig.PREF_FRAGMENT_INTERVAL, "10-20")
        ensureDefaultValue(AppConfig.PREF_FRAGMENT_MAXSPLIT, "10")
        ensureDefaultValue(AppConfig.PREF_OBSERVATORY_LEAST_PING_INTERVAL, AppConfig.OBSERVATORY_LEAST_PING_INTERVAL)
        ensureDefaultValue(AppConfig.PREF_OBSERVATORY_LEAST_LOAD_INTERVAL, AppConfig.OBSERVATORY_LEAST_LOAD_INTERVAL)
        ensureDefaultValue(AppConfig.PREF_OBSERVATORY_LEAST_LOAD_METHOD, AppConfig.OBSERVATORY_LEAST_LOAD_METHOD)
        ensureDefaultValue(AppConfig.PREF_OBSERVATORY_LEAST_LOAD_SAMPLING, AppConfig.OBSERVATORY_LEAST_LOAD_SAMPLING)
        ensureDefaultValue(AppConfig.PREF_OBSERVATORY_LEAST_LOAD_TIMEOUT, AppConfig.OBSERVATORY_LEAST_LOAD_TIMEOUT)
    }

    private fun ensureDefaultValue(key: String, default: String) {
        if (MmkvManager.decodeSettingsString(key).isNullOrEmpty()) {
            MmkvManager.encodeSettings(key, default)
        }
    }

    private fun migrateHysteria2PinSHA256() {
        // Check if migration has already been done
        val migrationKey = "hysteria2_pin_sha256_migrated"
        if (MmkvManager.decodeSettingsBool(migrationKey, false)) {
            return
        }

        val serverList = decodeAllServerList()

        for (guid in serverList) {
            val profile = decodeServerConfig(guid) ?: continue
            if (profile.configType != EConfigType.HYSTERIA2) {
                continue
            }
            if (profile.pinSHA256.isNullOrEmpty() || !profile.pinnedCA256.isNullOrEmpty()) {
                continue
            }
            profile.pinnedCA256 = profile.pinSHA256
            profile.pinSHA256 = null
            MmkvManager.encodeServerConfig(guid, profile)
        }

        MmkvManager.encodeSettings(migrationKey, true)
    }

    /**
     * Migrates server list from legacy KEY_ANG_CONFIGS to subscription-based storage.
     * This method should be called once during app initialization after the storage structure change.
     * Servers are grouped by their subscriptionId into respective subscription's serverList.
     * Servers without subscription are moved to the default subscription.
     * After migration, KEY_ANG_CONFIGS is removed.
     */
    private fun migrateServerListToSubscriptions() {
        // Check if migration has already been done
        val migrationKey = "server_list_to_subscriptions_migrated"
        if (MmkvManager.decodeSettingsBool(migrationKey, false)) {
            return
        }

        // Ensure default subscription exists before migration
        ensureDefaultSubscription()

        // Read existing server list from legacy KEY_ANG_CONFIGS
        val oldJson = MmkvManager.readLegacyServerList()
        if (oldJson.isNullOrBlank()) {
            // No data to migrate, mark as done
            MmkvManager.encodeSettings(migrationKey, true)
            return
        }

        val guids = JsonUtil.fromJsonSafe(oldJson, Array<String>::class.java) ?: run {
            MmkvManager.encodeSettings(migrationKey, true)
            return
        }

        val subscriptionServerMap = mutableMapOf<String, MutableList<String>>()

        // Group servers by subscription (use default subscription for empty subscriptionId)
        guids.forEach { guid ->
            val config = decodeServerConfig(guid) ?: return@forEach
            val subId = config.subscriptionId.ifEmpty { DEFAULT_SUBSCRIPTION_ID }

            subscriptionServerMap.getOrPut(subId) { mutableListOf() }.add(guid)
        }

        // Update each subscription's serverList (including default subscription)
        subscriptionServerMap.forEach { (subId, serverGuids) ->
            MmkvManager.encodeServerList(serverGuids, subId)
        }


        // Mark migration as complete
        MmkvManager.encodeSettings(migrationKey, true)
    }

    private fun migrateUserServers() {
        val migrationKey = "user_servers_moved_to_manual"
        if (MmkvManager.decodeSettingsBool(migrationKey, false)) return
        if (ManualServersMigration.moveUserServersToManual()) MmkvManager.encodeSettings(migrationKey, true)
    }

    /**
     * Ensures the default subscription exists for ungrouped servers.
     * This subscription is used internally to store servers without a subscription.
     */
    private fun ensureDefaultSubscription() {
        if (decodeSubscription(DEFAULT_SUBSCRIPTION_ID) == null) {
            val defaultSub = SubscriptionItem(
                remarks = DEFAULT_SUBSCRIPTION_REMARKS,
            )
            encodeSubscription(DEFAULT_SUBSCRIPTION_ID, defaultSub)
            moveDefaultSubscriptionToEnd()
        }
    }

    /** Serialized form of [SubscriptionUsageAlertState]: three flags, comma separated. */
    private const val ALERT_STATE_SEPARATOR = ","
    private const val ALERT_STATE_FLAG_SET = "1"
    private const val ALERT_STATE_FLAG_UNSET = "0"
    private const val ALERT_STATE_FLAG_COUNT = 3
}

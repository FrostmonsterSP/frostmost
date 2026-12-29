package pro.depworks.frostmost.handler

import android.content.Context
import android.graphics.Bitmap
import android.text.TextUtils
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.core.CoreConfigManager
import pro.depworks.frostmost.dto.SubscriptionFailure
import pro.depworks.frostmost.dto.SubscriptionImportResult
import pro.depworks.frostmost.dto.SubscriptionUpdateResult
import pro.depworks.frostmost.dto.UrlContentRequest
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.dto.entities.SubscriptionUsageInfo
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.extension.isNotNullEmpty
import pro.depworks.frostmost.fmt.CustomFmt
import pro.depworks.frostmost.fmt.Hysteria2Fmt
import pro.depworks.frostmost.fmt.ShadowsocksFmt
import pro.depworks.frostmost.fmt.SocksFmt
import pro.depworks.frostmost.fmt.TrojanFmt
import pro.depworks.frostmost.fmt.V2rayNFmt
import pro.depworks.frostmost.fmt.VlessFmt
import pro.depworks.frostmost.fmt.VmessFmt
import pro.depworks.frostmost.fmt.WireguardFmt
import pro.depworks.frostmost.util.HttpUtil
import pro.depworks.frostmost.util.JsonUtil
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.QRCodeDecoder
import pro.depworks.frostmost.util.Utils
import okhttp3.Headers
import java.net.URI

object ProfileConfigManager {

    private data class ParsedProfile(
        val profile: ProfileItem,
        val rawConfig: String? = null,
    )

    // Parser mapping for different config types (lazy initialized)
    private val configFmtParsers: Map<String, (String) -> ProfileItem?> by lazy {
        mapOf(
            EConfigType.VMESS.protocolScheme to VmessFmt::parse,
            EConfigType.SHADOWSOCKS.protocolScheme to ShadowsocksFmt::parse,
            EConfigType.SOCKS.protocolScheme to SocksFmt::parse,
            AppConfig.SOCKS4 to SocksFmt::parse,
            AppConfig.SOCKS5 to SocksFmt::parse,
            EConfigType.TROJAN.protocolScheme to TrojanFmt::parse,
            EConfigType.VLESS.protocolScheme to VlessFmt::parse,
            EConfigType.WIREGUARD.protocolScheme to WireguardFmt::parse,
            EConfigType.HYSTERIA2.protocolScheme to Hysteria2Fmt::parse,
            AppConfig.HY2 to Hysteria2Fmt::parse,
        )
    }

    /**
     * Shares the configuration to the clipboard.
     *
     * @param context The context.
     * @param guid The GUID of the configuration.
     * @return The result code.
     */
    fun share2Clipboard(context: Context, guid: String): Int {
        try {
            val conf = shareConfig(guid)
            if (TextUtils.isEmpty(conf)) {
                return -1
            }

            Utils.setClipboard(context, conf)

        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to share config to clipboard", e)
            return -1
        }
        return 0
    }

    /**
     * Shares non-custom configurations to the clipboard.
     *
     * @param context The context.
     * @param serverList The list of server GUIDs.
     * @return The number of configurations shared.
     */
    fun shareNonCustomConfigsToClipboard(context: Context, serverList: List<String>): Int {
        try {
            val sb = StringBuilder()
            for (guid in serverList) {
                val url = shareConfig(guid)
                if (TextUtils.isEmpty(url)) {
                    continue
                }
                sb.append(url)
                sb.appendLine()
            }
            if (sb.count() > 0) {
                Utils.setClipboard(context, sb.toString())
            }
            return sb.lines().count() - 1
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to share non-custom configs to clipboard", e)
            return -1
        }
    }

    /**
     * Shares the configuration as a QR code.
     *
     * @param guid The GUID of the configuration.
     * @return The QR code bitmap.
     */
    fun share2QRCode(guid: String): Bitmap? {
        try {
            val conf = shareConfig(guid)
            if (TextUtils.isEmpty(conf)) {
                return null
            }
            return QRCodeDecoder.createQRCode(conf)

        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to share config as QR code", e)
            return null
        }
    }

    /**
     * Shares the full content of the configuration to the clipboard.
     *
     * @param context The context.
     * @param guid The GUID of the configuration.
     * @return The result code.
     */
    fun shareFullContent2Clipboard(context: Context, guid: String?): Int {
        try {
            if (guid == null) return -1
            val result = CoreConfigManager.getShareableConfig(context, guid)
            if (result.status) {
                Utils.setClipboard(context, result.content)
            } else {
                return -1
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to share full content to clipboard", e)
            return -1
        }
        return 0
    }

    /**
     * Shares the configuration.
     *
     * @param guid The GUID of the configuration.
     * @return The configuration string.
     */
    private fun shareConfig(guid: String): String {
        try {
            val config = MmkvManager.decodeServerConfig(guid) ?: return ""

            return config.configType.protocolScheme + when (config.configType) {
                EConfigType.VMESS -> VmessFmt.toUri(config)
                EConfigType.SHADOWSOCKS -> ShadowsocksFmt.toUri(config)
                EConfigType.SOCKS -> SocksFmt.toUri(config)
                EConfigType.VLESS -> VlessFmt.toUri(config)
                EConfigType.TROJAN -> TrojanFmt.toUri(config)
                EConfigType.WIREGUARD -> WireguardFmt.toUri(config)
                EConfigType.HYSTERIA2 -> Hysteria2Fmt.toUri(config)
                else -> {}
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to share config for GUID: $guid", e)
            return ""
        }
    }

    /**
     * Imports a batch of configurations.
     *
     * @param server The server string.
     * @param subid The subscription ID.
     * @param append Whether to append the configurations.
     * @return A pair containing the number of configurations and subscriptions imported.
     */
    fun importBatchConfig(server: String?, subid: String, append: Boolean): Pair<Int, Int> {
        return try {
            var count = parseBatchConfig(Utils.decode(server), subid, append)
            if (count <= 0) {
                count = parseBatchConfig(server, subid, append)
            }
            if (count <= 0) {
                count = parseCustomConfigServer(server, subid, append)
            }

            var countSub = parseBatchSubscription(server)
            if (countSub <= 0) {
                countSub = parseBatchSubscription(Utils.decode(server))
            }
            if (countSub > 0) {
                updateConfigViaSubAll()
            }

            count to countSub
        } catch (e: ProfileStorageException) {
            LogUtil.e(AppConfig.TAG, "Failed to store imported profiles", e)
            0 to 0
        }
    }

    /**
     * Parses a batch of subscriptions.
     *
     * @param servers The servers string.
     * @return The number of subscriptions parsed.
     */
    private fun parseBatchSubscription(servers: String?): Int {
        try {
            if (servers == null) {
                return 0
            }

            var count = 0
            servers.lines()
                .distinct()
                .forEach { str ->
                    if (Utils.isValidSubUrl(str)) {
                        count += importUrlAsSubscription(str)
                    }
                }
            return count
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to parse batch subscription", e)
        }
        return 0
    }

    /**
     * Parses a batch of configurations.
     *
     * @param servers The servers string.
     * @param subid The subscription ID.
     * @param append Whether to append the configurations.
     * @return The number of configurations parsed.
     */
    private fun parseBatchConfig(servers: String?, subid: String, append: Boolean): Int {
        try {
            if (servers == null) {
                return 0
            }
            val subItem = SubscriptionStore.decodeSubscription(subid)

            // Parse all configs first (no I/O during parsing)
            val configs = mutableListOf<ProfileItem>()
            val v2raynLines = mutableListOf<String>()

            servers.lines()
                .distinct()
                .reversed()
                .forEach {
                    if (it.startsWith(AppConfig.V2RAYNFMTS, ignoreCase = true)) {
                        v2raynLines.add(it)
                    } else {
                        val config = parseConfig(it, subid, subItem)
                        if (config != null) {
                            configs.add(config)
                        }
                    }
                }

            val v2raynConfigs = V2rayNFmt.parse(v2raynLines, subid)
            val allConfigs = v2raynConfigs + configs

            if (allConfigs.isNotEmpty()) {
                commitProfiles(
                    configs = allConfigs.map(::ParsedProfile),
                    subid = subid,
                    append = append,
                )
            }

            return allConfigs.size
        } catch (e: ProfileStorageException) {
            throw e
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to parse batch config", e)
        }
        return 0
    }

    /**
     * Commits parsed profiles before removing the profiles they replace.
     *
     * @param configs The parsed profiles to save.
     * @param subid The subscription ID.
     * @param append Whether to append to the existing server list.
     */
    private fun commitProfiles(
        configs: List<ParsedProfile>,
        subid: String,
        append: Boolean,
    ) {
        val keyToProfile = linkedMapOf<String, ProfileItem>()
        val rawConfigs = mutableMapOf<String, String>()

        configs.forEach { parsed ->
            val key = Utils.getUuid()
            keyToProfile[key] = parsed.profile
            parsed.rawConfig?.let { raw -> rawConfigs[key] = raw }
        }

        MmkvManager.saveServerProfiles(
            profiles = keyToProfile,
            rawConfigs = rawConfigs,
            subscriptionId = subid,
            append = append,
        )
    }

    /**
     * Parses a custom configuration server.
     *
     * @param server The server string.
     * @param subid The subscription ID.
     * @param append Whether to append the configurations.
     * @return The number of configurations parsed.
     */
    private fun parseCustomConfigServer(server: String?, subid: String, append: Boolean): Int {
        if (server == null) {
            return 0
        }
        if (server.contains("inbounds")
            && server.contains("outbounds")
            && server.contains("routing")
        ) {
            try {
                val serverList: Array<Any> =
                    JsonUtil.fromJson(server, Array<Any>::class.java) ?: arrayOf()

                if (serverList.isNotEmpty()) {
                    val configs = serverList.reversed().map { srv ->
                        val config = CustomFmt.parse(JsonUtil.toJson(srv))
                        config.subscriptionId = subid
                        config.description = generateDescription(config)
                        ParsedProfile(
                            profile = config,
                            rawConfig = JsonUtil.toJsonPretty(srv) ?: "",
                        )
                    }
                    commitProfiles(configs, subid, append)
                    return configs.size
                }
            } catch (e: ProfileStorageException) {
                throw e
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to parse custom config server JSON array", e)
            }

            try {
                // For compatibility
                val config = CustomFmt.parse(server)
                config.subscriptionId = subid
                config.description = generateDescription(config)
                commitProfiles(
                    configs = listOf(ParsedProfile(config, server)),
                    subid = subid,
                    append = append,
                )
                return 1
            } catch (e: ProfileStorageException) {
                throw e
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to parse custom config server as single config", e)
            }
            return 0
        } else if (WireguardFmt.isConfFile(server)) {
            try {
                val config = WireguardFmt.parseWireguardConfFile(server)
                config.subscriptionId = subid
                config.description = generateDescription(config)
                commitProfiles(
                    configs = listOf(ParsedProfile(config, server)),
                    subid = subid,
                    append = append,
                )
                return 1
            } catch (e: ProfileStorageException) {
                throw e
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to parse WireGuard config file", e)
            }
            return 0
        } else {
            return 0
        }
    }

    /**
     * Parses the configuration from a QR code or string.
     * Only parses and returns ProfileItem, does not save.
     *
     * @param str The configuration string.
     * @param subid The subscription ID.
     * @param subItem The subscription item.
     * @return The parsed ProfileItem or null if parsing fails or filtered out.
     */
    private fun parseConfig(
        str: String?,
        subid: String,
        subItem: SubscriptionItem?
    ): ProfileItem? {
        try {
            if (str == null || TextUtils.isEmpty(str)) {
                return null
            }

            val config = configFmtParsers.firstNotNullOfOrNull { (scheme, parser) ->
                if (str.startsWith(scheme)) parser(str) else null
            }

            if (config == null) {
                return null
            }

            // Apply filter
            if (subItem?.filter.isNotNullEmpty() && config.remarks.isNotNullEmpty()) {
                val matched = Regex(pattern = subItem?.filter.orEmpty())
                    .containsMatchIn(input = config.remarks)
                if (!matched) return null
            }

            config.subscriptionId = subid
            config.description = generateDescription(config)

            return config
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to parse config", e)
            return null
        }
    }

    /**
     * Updates the configuration via all subscriptions.
     *
     * @return Detailed result of the subscription update operation.
     */
    fun updateConfigViaSubAll(): SubscriptionUpdateResult {
        return try {
            val subscriptions = SubscriptionStore.decodeSubscriptions()
            subscriptions.fold(SubscriptionUpdateResult()) { acc, subscription ->
                acc + updateConfigViaSub(subscription)
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to update config via all subscriptions", e)
            SubscriptionUpdateResult()
        }
    }

    /**
     * Updates the configuration via a subscription.
     *
     * @param it The subscription item.
     * @return Subscription update result.
     */
    fun updateConfigViaSub(it: SubscriptionCache): SubscriptionUpdateResult {
        try {
            // Check if disabled
            if (!it.subscription.enabled) {
                return SubscriptionUpdateResult(skipCount = 1)
            }

            // Validate subscription info
            if (TextUtils.isEmpty(it.guid)
                || TextUtils.isEmpty(it.subscription.remarks)
                || TextUtils.isEmpty(it.subscription.url)
            ) {
                return SubscriptionUpdateResult(skipCount = 1)
            }

            val url = HttpUtil.toIdnUrl(it.subscription.url)
            if (!Utils.isValidUrl(url)) {
                return SubscriptionUpdateResult(failureCount = 1)
            }
            if (!it.subscription.allowInsecureUrl) {
                if (!Utils.isValidSubUrl(url)) {
                    return SubscriptionUpdateResult(failureCount = 1)
                }
            }
            val userAgent = it.subscription.userAgent
            val requestHeaders = it.subscription.requestHeaders

            val fetched = fetchSubscription(url, userAgent, requestHeaders)
            val configText = fetched.text
            val usageInfo = fetched.usageInfo
            // Deleted by the user during the download: nothing of it may be stored again.
            if (SubscriptionStore.decodeSubscription(it.guid) == null) {
                return SubscriptionUpdateResult(skipCount = 1)
            }
            if (configText.isEmpty()) {
                return SubscriptionUpdateResult(failureCount = 1, failure = SubscriptionFailure.DOWNLOAD)
            }

            val count = parseConfigViaSub(configText, it.guid, false)
            if (count > 0) {
                // Only what an update owns is changed: the user may have edited the rest during the download.
                var stored: SubscriptionItem? = null
                val updated = SubscriptionStore.updateSubscription(it.guid) { item ->
                    stored = item
                    // Decided before lastUpdated changes: only the first update may rename by the link.
                    val automaticName = hasAutomaticName(item)
                    item.copy(
                        lastUpdated = System.currentTimeMillis(),
                        // Replaced on every successful update so the box disappears if the panel stops sending the headers.
                        usageInfo = usageInfo,
                        remarks = if (automaticName) resolveImportedRemarks(item.remarks, usageInfo?.title) else item.remarks,
                    )
                }
                if (updated == null) {
                    // Deleted after the check above: the servers just stored have no owner.
                    MmkvManager.removeServerViaSubid(it.guid)
                    return SubscriptionUpdateResult(skipCount = 1)
                }
                SubscriptionUsageAlerts.report(
                    context = FrostMostApplication.application,
                    subId = it.guid,
                    subRemarks = updated.remarks,
                    info = usageInfo,
                    nowMillis = System.currentTimeMillis(),
                )
                ProviderMessageNotice.report(
                    context = FrostMostApplication.application,
                    subId = it.guid,
                    subRemarks = updated.remarks,
                    stored = stored,
                    fetched = usageInfo?.announce,
                )
                GroupLists.offer(it.guid, fetched.routingUrl, fetched.appsUrl)
                GroupLists.refresh(it.guid)
                LogUtil.i(AppConfig.TAG, "Subscription updated: ${updated.remarks}, $count configs")
                return SubscriptionUpdateResult(
                    configCount = count,
                    successCount = 1
                )
            } else {
                // Got response but no valid configs parsed
                return SubscriptionUpdateResult(failureCount = 1, failure = SubscriptionFailure.NO_SERVERS)
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to update config via subscription", e)
            return SubscriptionUpdateResult(failureCount = 1)
        }
    }

    /** The body of a subscription, empty on failure, and what the provider sent in the headers. */
    private class FetchedSubscription(
        val text: String,
        val usageInfo: SubscriptionUsageInfo?,
        val routingUrl: String?,
        val appsUrl: String?,
    )

    /** Downloads a subscription: first through the local proxy, then directly. */
    private fun fetchSubscription(
        url: String,
        userAgent: String?,
        requestHeaders: String?,
    ): FetchedSubscription {
        // Account info (traffic, expiry, support link) the panel sends in the response headers.
        var usageInfo: SubscriptionUsageInfo? = null
        var routingUrl: String? = null
        var appsUrl: String? = null
        val captureHeaders: (Headers) -> Unit = { headers ->
            routingUrl = headers[GroupLists.ROUTING_HEADER]
            appsUrl = headers[GroupLists.APPS_HEADER]
            usageInfo = SubscriptionInfoParser.parse(
                userInfo = headers["Subscription-Userinfo"],
                profileTitle = headers["Profile-Title"],
                supportUrl = headers["Support-Url"],
                webPageUrl = headers["Profile-Web-Page-Url"],
                // The header name is an assumption (not a standard); verify against real panels.
                announce = headers["Announce"],
            )
        }

        var configText = try {
            HttpUtil.getUrlContentWithUserAgent(
                UrlContentRequest(
                    url = url,
                    userAgent = userAgent,
                    requestHeaders = requestHeaders,
                    timeout = 15000,
                    httpPort = SettingsManager.getHttpPort(),
                    proxyUsername = SettingsManager.getSocksUsername(),
                    proxyPassword = SettingsManager.getSocksPassword()
                ),
                captureHeaders
            )
        } catch (e: Exception) {
            LogUtil.e(AppConfig.ANG_PACKAGE, "Update subscription: proxy not ready or other error", e)
            ""
        }
        if (configText.isEmpty()) {
            configText = try {
                HttpUtil.getUrlContentWithUserAgent(
                    UrlContentRequest(
                        url = url,
                        userAgent = userAgent,
                        requestHeaders = requestHeaders
                    ),
                    captureHeaders
                )
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Update subscription: Failed to get URL content with user agent", e)
                ""
            }
        }
        return FetchedSubscription(configText, usageInfo, routingUrl, appsUrl)
    }

    /**
     * Reads the provider's title (`Profile-Title`) with one GET, without saving anything.
     *
     * @return The title, or null when the download failed or the panel sent none.
     */
    fun previewSubscriptionTitle(url: String): String? {
        return try {
            val target = HttpUtil.toIdnUrl(url)
            if (!Utils.isValidUrl(target) || !Utils.isValidSubUrl(target)) return null
            fetchSubscription(target, null, null).usageInfo?.title
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to preview subscription title", e)
            null
        }
    }

    /**
     * Imports one subscription URL: an existing subscription is returned as-is; otherwise a record
     * is created, only it is updated, and it is removed again when nothing could be loaded.
     */
    fun importSubscriptionUrl(url: String): SubscriptionImportResult {
        val existing = SubscriptionStore.decodeSubscriptions().firstOrNull { it.subscription.url == url }
        if (existing != null) return decideImport(existing.guid, null)

        val subItem = SubscriptionItem()
        subItem.remarks = subscriptionLinkName(url) ?: IMPORTED_SUB_REMARKS
        subItem.url = url
        val guid = SettingsManager.createSubscription(subItem)
        var result: SubscriptionImportResult = SubscriptionImportResult.DownloadFailed
        try {
            val update = updateConfigViaSub(SubscriptionCache(guid, subItem))
            result = decideImport(null, update, guid)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to import subscription $guid", e)
        } finally {
            if (result !is SubscriptionImportResult.Added) {
                SubscriptionStore.removeSubscription(guid)
            }
        }
        return result
    }

    /**
     * Sorts servers by test results. Only "Manual" is sorted: the order of a subscription is its provider's.
     *
     * @param subId The subscription ID.
     */
    fun sortByTestResultsForSub(subId: String) {
        if (!isManualGroup(subId)) return
        val serverList = MmkvManager.decodeServerList(subId)
        if (serverList.isEmpty()) return

        val sorted = serverList
            .map { guid ->
                val delay =
                    MmkvManager.decodeServerAffiliationInfo(guid)?.testDelayMillis ?: 0L
                guid to if (delay <= 0L) Long.MAX_VALUE else delay
            }
            .sortedBy { it.second }
            .map { it.first }
            .toMutableList()
        MmkvManager.encodeServerList(sorted, subId)
    }

    /**
     * Parses the configuration via a subscription.
     *
     * @param server The server string.
     * @param subid The subscription ID.
     * @param append Whether to append the configurations.
     * @return The number of configurations parsed.
     */
    private fun parseConfigViaSub(server: String?, subid: String, append: Boolean): Int {
        var count = parseBatchConfig(Utils.decode(server), subid, append)
        if (count <= 0) {
            count = parseBatchConfig(server, subid, append)
        }
        if (count <= 0) {
            count = parseCustomConfigServer(server, subid, append)
        }
        return count
    }

    /**
     * Imports a URL as a subscription.
     *
     * @param url The URL.
     * @return The number of subscriptions imported.
     */
    private fun importUrlAsSubscription(url: String): Int {
        val subscriptions = SubscriptionStore.decodeSubscriptions()
        subscriptions.forEach {
            if (it.subscription.url == url) {
                return 0
            }
        }
        val subItem = SubscriptionItem()
        subItem.remarks = subscriptionLinkName(url) ?: IMPORTED_SUB_REMARKS
        subItem.url = url
        SettingsManager.createSubscription(subItem)
        return 1
    }

    /** Generates a description for the profile.
     *
     * @param profile The profile item.
     * @return The generated description.
     */
    fun generateDescription(profile: ProfileItem): String {
        // Hide xxx:xxx:***/xxx.xxx.xxx.***
        val server = profile.server
        val port = profile.serverPort
        if (server.isNullOrBlank() && port.isNullOrBlank()) return ""

        val addrPart = server?.let {
            if (it.contains(":"))
                it.split(":").take(2).joinToString(":", postfix = ":***")
            else
                it.split('.').dropLast(1).joinToString(".", postfix = ".***")
        } ?: ""

        return "$addrPart : ${port ?: ""}"
    }
}

/** Automatic name of an imported subscription; replaced by the provider's title when it sends one. */
private const val IMPORTED_SUB_REMARKS = "import sub"

/** The `#name` of a subscription link, or null when it has none. */
private fun subscriptionLinkName(url: String): String? =
    runCatching { URI(Utils.fixIllegalUrl(url)).fragment }.getOrNull()?.trim()?.ifEmpty { null }

/**
 * Whether the name was given by the import, not by the user: the placeholder, or the `#name` of the
 * link while the subscription has never been updated.
 */
internal fun hasAutomaticName(item: SubscriptionItem): Boolean =
    item.remarks == IMPORTED_SUB_REMARKS ||
        (item.lastUpdated < 0 && item.remarks == subscriptionLinkName(item.url))

/** The provider's [title] for a subscription with an automatic name; [current] when it sent none. */
internal fun resolveImportedRemarks(current: String, title: String?): String =
    title?.trim()?.ifEmpty { null } ?: current

/** Maps the existing record and the update outcome to an import result. */
internal fun decideImport(
    existingGuid: String?,
    update: SubscriptionUpdateResult?,
    createdGuid: String? = null,
): SubscriptionImportResult {
    if (existingGuid != null) return SubscriptionImportResult.AlreadyExists(existingGuid)
    if (update != null && update.successCount > 0 && createdGuid != null) {
        return SubscriptionImportResult.Added(createdGuid)
    }
    return if (update?.failure == SubscriptionFailure.NO_SERVERS) {
        SubscriptionImportResult.NoServers
    } else {
        SubscriptionImportResult.DownloadFailed
    }
}

package pro.depworks.frostmost.handler

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.core.LauncherManager
import pro.depworks.frostmost.dto.UrlContentRequest
import pro.depworks.frostmost.dto.entities.GroupApps
import pro.depworks.frostmost.dto.entities.GroupRules
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.util.HttpUtil
import pro.depworks.frostmost.util.LogUtil

/** What an update of one list ended with. Only [APPLIED] changes the stored list. */
enum class ListUpdate {
    APPLIED,
    /** The same list, one protected from this update, or no address to load it from. */
    UNCHANGED,
    /** No answer: worth another try. */
    UNAVAILABLE,
    /** The answer is not a list: another try would bring the same. */
    REJECTED,
}

/**
 * The rules and the list of apps a group gets from an address: HTTPS only, from the provider's headers or typed by the
 * user. The host of a list gets neither the headers nor the user agent the user set for the subscription.
 */
object GroupLists {
    const val ROUTING_HEADER = "FrostMost-Routing-URL"
    const val APPS_HEADER = "FrostMost-Split-Apps-URL"

    /** The address a list may be loaded from, null for any other text. */
    fun listUrl(text: String?): String? =
        text?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) && it.toHttpUrlOrNull() != null }

    /** Takes over the addresses the provider sent, or their absence. One the user typed stays. */
    fun offer(groupId: String, routingUrl: String?, appsUrl: String?) {
        val routing = listUrl(routingUrl).orEmpty()
        val apps = listUrl(appsUrl).orEmpty()
        GroupSettings.updateRules(groupId) { if (it.urlByUser || it.url == routing) null else it.copy(url = routing) }
        GroupSettings.updateApps(groupId) { if (it.urlByUser || it.url == apps) null else it.copy(url = apps) }
    }

    /** Stores the address the user typed; false when it is not one. An empty one leaves the choice to the provider again. */
    fun setRulesUrl(groupId: String, text: String): Boolean {
        val url = typedUrl(text) ?: return false
        GroupSettings.updateRules(groupId) { if (it.url == url) null else it.copy(url = url, urlByUser = url.isNotEmpty()) }
        return true
    }

    /** The same as [setRulesUrl] for the list of apps. */
    fun setAppsUrl(groupId: String, text: String): Boolean {
        val url = typedUrl(text) ?: return false
        GroupSettings.updateApps(groupId) { if (it.url == url) null else it.copy(url = url, urlByUser = url.isNotEmpty()) }
        return true
    }

    private fun typedUrl(text: String): String? = if (text.isBlank()) "" else listUrl(text)

    /**
     * Blocking: loads the rules of a group. The protection is only from automatic updates, so one the user asked for
     * ([byUser]) goes past it and leaves it as it is. A change made during the download, which takes seconds, wins.
     */
    fun refreshRules(groupId: String, byUser: Boolean = false, fetch: (String) -> String? = ::download): ListUpdate {
        val before = GroupSettings.rules(groupId)
        if ((before.isProtected && !byUser) || before.url.isEmpty()) return ListUpdate.UNCHANGED
        val content = fetch(before.url) ?: return ListUpdate.UNAVAILABLE
        val incoming = readRules(content) ?: return ListUpdate.REJECTED.also { logRejected("rules", groupId) }
        return updated(
            GroupSettings.updateRules(groupId) { stored ->
                val rules = SettingsManager.replaceUnlockedRules(stored.rules, incoming)
                if (stored.isStale(before, byUser) || withoutIds(rules) == withoutIds(stored.rules)) null else stored.copy(rules = rules)
            },
        )
    }

    /** Blocking: loads the list of apps of a group, which then go around the VPN. [byUser] is as in [refreshRules]. */
    fun refreshApps(groupId: String, byUser: Boolean = false, fetch: (String) -> String? = ::download): ListUpdate {
        val before = GroupSettings.apps(groupId)
        if ((before.isProtected && !byUser) || before.url.isEmpty()) return ListUpdate.UNCHANGED
        val content = fetch(before.url) ?: return ListUpdate.UNAVAILABLE
        val packages = SplitAppList.parse(content) ?: return ListUpdate.REJECTED.also { logRejected("apps", groupId) }
        return updated(
            GroupSettings.updateApps(groupId) { stored ->
                val apps = stored.copy(enabled = true, bypass = true, packages = packages)
                if (stored.isStale(before, byUser) || apps == stored) null else apps
            },
        )
    }

    /**
     * Blocking: loads both lists of a group in the background and restarts a running service when they changed for the
     * connected server. A failure keeps the former list and never throws: the servers of the subscription are fine.
     */
    fun refresh(
        groupId: String,
        fetch: (String) -> String? = ::download,
        restart: () -> Unit = { LauncherManager.restartService(FrostMostApplication.application) },
    ): List<ListUpdate> = try {
        listOf(refreshRules(groupId, fetch = fetch), refreshApps(groupId, fetch = fetch)).also {
            if (ListUpdate.APPLIED in it && groupId == GroupSettings.activeGroupId()) restart()
        }
    } catch (e: Exception) {
        LogUtil.e(AppConfig.TAG, "Failed to update the lists of group $groupId", e)
        listOf(ListUpdate.UNAVAILABLE)
    }

    /** Whether a group without a subscription has a list to load; the others are loaded with their subscription. */
    internal fun hasListsToRefresh(groupId: String): Boolean {
        val rules = GroupSettings.rules(groupId)
        val apps = GroupSettings.apps(groupId)
        return (!rules.isProtected && listUrl(rules.url) != null) || (!apps.isProtected && listUrl(apps.url) != null)
    }

    /** A rule without a target would stop the core, so one such rule rejects the whole answer. */
    private fun readRules(content: String): List<RulesetItem>? {
        val rules = SettingsManager.parseRoutingRulesets(content) ?: return null
        if (rules.any { rule -> (rule.outboundTag as String?).isNullOrBlank() }) return null
        // A locked rule survives an update, so a list that sends some would grow with each one.
        return rules.map { it.copy(locked = false) }
    }

    private fun withoutIds(rules: List<RulesetItem>) = rules.map { it.copy(id = "") }

    private fun GroupRules.isStale(before: GroupRules, byUser: Boolean) =
        (isProtected && !byUser) || url != before.url || withoutIds(rules) != withoutIds(before.rules)

    private fun GroupApps.isStale(before: GroupApps, byUser: Boolean) =
        (isProtected && !byUser) || copy(isProtected = before.isProtected, urlByUser = before.urlByUser) != before

    private fun updated(changed: Boolean) = if (changed) ListUpdate.APPLIED else ListUpdate.UNCHANGED

    private fun logRejected(list: String, groupId: String) =
        LogUtil.w(AppConfig.TAG, "The answer is not a list of $list, group $groupId keeps the former one")

    /** Through the local proxy first: the app is not in its own VPN, and the host may be closed without it. */
    private fun download(url: String): String? {
        val request = UrlContentRequest(url = HttpUtil.toIdnUrl(url), timeout = DOWNLOAD_TIMEOUT_MS)
        val viaProxy = request.copy(
            httpPort = SettingsManager.getHttpPort(),
            proxyUsername = SettingsManager.getSocksUsername(),
            proxyPassword = SettingsManager.getSocksPassword(),
        )
        return HttpUtil.getUrlContent(viaProxy, httpsOnly = true) ?: HttpUtil.getUrlContent(request, httpsOnly = true)
    }

    private const val DOWNLOAD_TIMEOUT_MS = 15000
}

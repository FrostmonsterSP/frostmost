package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.entities.GroupApps
import pro.depworks.frostmost.dto.entities.GroupRules
import pro.depworks.frostmost.util.JsonUtil

/**
 * The rules and the apps of every group. Each is one record, so a reader in another process never sees half of a change.
 *
 * They are not a part of the subscription: an update holds that one during the download and writes it back whole, which
 * would undo what the user changed in those seconds. A group without a record reads the settings that were common to all
 * groups up to 1.1.1; those are never written again, and a return to 1.1.1 finds them as they were.
 */
object GroupSettings {

    fun rules(groupId: String): GroupRules = parseRules(MmkvManager.decodeSettingsString(rulesKey(groupId)))

    fun apps(groupId: String): GroupApps = parseApps(MmkvManager.decodeSettingsString(appsKey(groupId)))

    /** Changes the stored rules as they are now, whatever the caller read before. A [change] to null leaves them. */
    fun updateRules(groupId: String, change: (GroupRules) -> GroupRules?): Boolean =
        MmkvManager.updateSettings(rulesKey(groupId)) { stored -> change(parseRules(stored))?.let(JsonUtil::toJson) }

    /** Changes the stored apps as they are now, whatever the caller read before. A [change] to null leaves them. */
    fun updateApps(groupId: String, change: (GroupApps) -> GroupApps?): Boolean =
        MmkvManager.updateSettings(appsKey(groupId)) { stored -> change(parseApps(stored))?.let(JsonUtil::toJson) }

    /** Gives a group its first records and never replaces one it has. */
    internal fun initialize(groupId: String, rules: GroupRules?, apps: GroupApps) {
        if (rules != null) MmkvManager.updateSettings(rulesKey(groupId)) { if (it == null) JsonUtil.toJson(rules) else null }
        MmkvManager.updateSettings(appsKey(groupId)) { if (it == null) JsonUtil.toJson(apps) else null }
    }

    internal fun isInitialized(groupId: String): Boolean =
        listOf(rulesKey(groupId), appsKey(groupId)).all { MmkvManager.decodeSettingsString(it) != null }

    internal fun remove(groupId: String) = MmkvManager.removeSettings(arrayOf(rulesKey(groupId), appsKey(groupId)))

    /** The group whose rules and apps are in force: the one of the selected server. */
    fun activeGroupId(): String =
        groupIdOf(MmkvManager.getSelectServer()?.let(MmkvManager::decodeServerConfig)?.subscriptionId)

    /** The running service takes over a change of the group it works for when the user returns to the home screen. */
    internal fun restartIfActive(groupId: String) {
        if (groupIdOf(groupId) == activeGroupId()) SettingsChangeManager.makeRestartService()
    }

    /** A server without a subscription belongs to "Manual". */
    internal fun groupIdOf(subscriptionId: String?): String =
        if (isManualGroup(subscriptionId)) AppConfig.DEFAULT_SUBSCRIPTION_ID else subscriptionId.orEmpty()

    private fun rulesKey(groupId: String) = AppConfig.PREF_GROUP_RULES_PREFIX + groupIdOf(groupId)

    private fun appsKey(groupId: String) = AppConfig.PREF_GROUP_APPS_PREFIX + groupIdOf(groupId)

    private fun parseRules(stored: String?): GroupRules =
        stored?.let { JsonUtil.fromJsonSafe(it, GroupRules::class.java) } ?: commonRules()

    private fun parseApps(stored: String?): GroupApps =
        stored?.let { JsonUtil.fromJsonSafe(it, GroupApps::class.java) } ?: commonApps()

    private fun commonRules() = GroupRules(rules = MmkvManager.decodeRoutingRulesets().orEmpty())

    private fun commonApps(): GroupApps {
        val url = MmkvManager.decodeSettingsString(AppConfig.PREF_SPLIT_APP_LIST_URL).orEmpty()
        val packages = MmkvManager.decodeSettingsStringSet(AppConfig.PREF_PER_APP_PROXY_SET)?.toSet().orEmpty()
        return GroupApps(
            enabled = MmkvManager.decodeSettingsBool(AppConfig.PREF_PER_APP_PROXY),
            bypass = MmkvManager.decodeSettingsBool(AppConfig.PREF_BYPASS_APPS),
            packages = packages,
            url = url,
            urlByUser = url.isNotEmpty(),
            // Chosen by hand, and no address the list could come from again.
            isProtected = url.isEmpty() && packages.isNotEmpty(),
        )
    }
}

package pro.depworks.frostmost.ui.main

import pro.depworks.frostmost.core.StartFailure
import pro.depworks.frostmost.dto.AppUpdateOffer
import pro.depworks.frostmost.dto.SubscriptionImportResult
import pro.depworks.frostmost.dto.SubscriptionUpdateResult
import pro.depworks.frostmost.handler.AppUpdateCheck
import pro.depworks.frostmost.dto.TestServiceMessage
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.ServerAffiliationInfo
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.enums.RoutingType
import kotlinx.coroutines.flow.Flow
import java.io.Closeable

interface MainDataSource : Closeable {
    val mainServiceEvent: Flow<MainServiceEvent>

    fun getSelectedSubscriptionId(): String
    fun setSelectedSubscriptionId(id: String)

    fun getSelectServer(): String?
    /** Stores [guid] as the server the user picked in subscription [groupId]. */
    fun rememberServer(groupId: String, guid: String)
    fun setSelectServer(guid: String)

    fun getConfirmRemove(): Boolean

    fun getString(resId: Int): String
    fun getString(resId: Int, vararg formatArgs: Any): String

    fun getSubscriptions(): List<SubscriptionCache>
    fun getSubscriptionItem(id: String): SubscriptionItem?
    /** Stores the hash of the provider's message the user has opened. */
    fun rememberReadAnnounce(groupId: String, hash: Int)

    fun getServerGuidList(groupId: String): List<String>
    fun decodeServerConfig(guid: String): ProfileItem?
    fun decodeAffiliationInfo(guid: String): ServerAffiliationInfo?

    fun encodeServerList(guids: List<String>, groupId: String)

    fun removeServer(guid: String)
    fun removeInvalidServerByGuid(guid: String): Int

    fun clearAllTestDelayResults(guids: List<String>)
    fun sortByTestResultsForSub(subId: String)

    suspend fun importBatchConfig(
        server: String?,
        subscriptionId: String,
        updateUI: Boolean
    ): Pair<Int, Int>

    /** Blocking: downloads the subscription. Call off the main thread. */
    fun importSubscriptionUrl(url: String): SubscriptionImportResult
    fun isValidSubUrl(url: String): Boolean
    /** Blocking: downloads the subscription headers. Call off the main thread; null when there is no title. */
    fun previewSubscriptionTitle(url: String): String?

    /** The rules and the apps of a group as the home screen shows them. Reads assets: call off the main thread. */
    fun groupSettings(groupId: String): HomeGroupSettings
    /** Whether the settings of [groupId] are in force: it holds the selected server. */
    fun isActiveGroup(groupId: String): Boolean

    /** Replaces the rules of a group (locked ones stay) with preset [type]. Reads assets: call off the main thread. */
    fun applyRoutingPreset(groupId: String, type: RoutingType): Boolean
    /** Replaces the rules of a group (locked ones stay) with exported rules [json]; false when it holds no rules. */
    fun resetRoutingRulesets(groupId: String, json: String): Boolean
    /** Appends the downloaded rules [json] to the rules of a group (keeping them all), enabling the new ones. */
    fun addRoutingRulesets(groupId: String, json: String): Boolean
    /** Changes the mode; the chosen apps and, for [HomeAppsMode.ALL], the direction stay for the next change. */
    fun applyAppsMode(groupId: String, mode: HomeAppsMode)
    /** Lets [packages] go around the VPN; false when that was not stored. */
    fun applyBypassApps(groupId: String, packages: Set<String>): Boolean
    /** Stores the address of a list, an empty one to erase it. It neither loads the list nor minds its protection. */
    fun saveListAddress(groupId: String, list: HomeList, url: String): HomeListResult
    /** Loads a list from its stored address, a protected one too. Blocking: call off the main thread. */
    fun updateList(groupId: String, list: HomeList): HomeListResult
    /** Protects a list from automatic updates or lets them in again. */
    fun protectList(groupId: String, list: HomeList, isProtected: Boolean)
    /** Downloads [url] and returns its content when it parses as a non-empty ruleset array; null otherwise. */
    fun downloadRoutingRuleset(url: String): String?

    /** Downloads [url] and returns its raw text content; null on failure. Call off the main thread. */
    fun downloadTextContent(url: String): String?

    fun updateConfigViaSub(subscriptionCache: SubscriptionCache): SubscriptionUpdateResult

    fun shareNonCustomConfigsToClipboard(guids: List<String>): Int
    fun share2QRCode(guid: String): android.graphics.Bitmap?
    fun share2Clipboard(guid: String): Boolean

    /**
     * Sends the restart command (same in VPN, proxy-only and root mode). [onResult] gets false when no
     * daemon received it, so a flag raised for the restart can be dropped.
     */
    fun restartService(onResult: (handled: Boolean) -> Unit)
    /** Requests a start in the current run mode; the reason when it could not even be requested, else null. */
    fun startService(attemptId: String): StartFailure?
    fun stopService()
    /** How long a change of subscription can be undone: longer when an accessibility service asks for it. */
    fun switchUndoMillis(): Long
    fun sendMsg2Service(msgId: Int, content: String)
    fun sendMsg2TestService(msg: TestServiceMessage, requestId: String? = null)
    fun cancelAllPing()
    fun testCurrentServerRealPing(requestId: String)

    fun syncSubscriptions()

    /** Removes backups and logs left in the cache after sending. */
    fun removeOldCopies()

    /** Schedules the daily check for a new release of the app. */
    fun scheduleAppUpdateCheck()
    /** Whether the user sees the app: a release found meanwhile is offered in a window and not in a notification. */
    fun setVisible(visible: Boolean)

    /**
     * Looks for a new release because the user asked for an update, unless the automatic check is off. [pendingAppUpdate]
     * has the release that was found, a refused one too.
     */
    suspend fun checkAppUpdate(): AppUpdateCheck
    /** The release to offer on the home screen, or null when there is none or the user refused it. */
    fun pendingAppUpdate(): AppUpdateOffer?
    fun dismissAppUpdate(version: String)
    fun initAssets()
}

package pro.depworks.frostmost.ui.perappproxy

import android.app.Application
import android.content.Context
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.AppInfo
import pro.depworks.frostmost.dto.entities.GroupApps
import pro.depworks.frostmost.handler.GroupSettings
import pro.depworks.frostmost.handler.SplitAppList
import pro.depworks.frostmost.ui.AppSelection
import pro.depworks.frostmost.ui.base.BaseViewModel
import pro.depworks.frostmost.util.AppManagerUtil
import pro.depworks.frostmost.util.LogUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.text.Collator

/**
 * ViewModel for PerAppProxy screen.
 * Holds all UI state and business logic.
 */
class PerAppProxyViewModel(application: Application) : BaseViewModel(application) {

    private var groupId: String? = null

    // Blacklist (apps to be proxied or bypassed)
    private val _blacklist = MutableStateFlow<Set<String>>(emptySet())
    val blacklist: StateFlow<Set<String>> = _blacklist.asStateFlow()

    // UI states
    private val _displayedApps = MutableStateFlow<List<AppInfo>>(emptyList())
    val displayedApps: StateFlow<List<AppInfo>> = _displayedApps.asStateFlow()

    private val _perAppProxyEnabled = MutableStateFlow(false)
    val perAppProxyEnabled: StateFlow<Boolean> = _perAppProxyEnabled.asStateFlow()

    private val _bypassApps = MutableStateFlow(false)
    val bypassApps: StateFlow<Boolean> = _bypassApps.asStateFlow()

    /** Package names read from the clipboard that wait for "add" or "replace"; null when none. */
    private val _pendingImport = MutableStateFlow<Set<String>?>(null)
    val pendingImport: StateFlow<Set<String>?> = _pendingImport.asStateFlow()

    // Cached full list for filtering
    private var appsAll: List<AppInfo>? = null
    private var currentQuery = ""
    private var isAppListLoading = false

    /** Shows the choice of [groupId]; called before anything else, a repeated call after a rotation changes nothing. */
    fun open(groupId: String) {
        if (this.groupId != null) return
        this.groupId = groupId
        val apps = GroupSettings.apps(groupId)
        _blacklist.value = apps.packages
        _perAppProxyEnabled.value = apps.enabled
        _bypassApps.value = apps.bypass
    }

    /** Stores a change by the user: it protects the list, or the next update would undo it. */
    private fun edit(change: (GroupApps) -> GroupApps) {
        val id = groupId ?: return
        GroupSettings.updateApps(id) { change(it).copy(isProtected = true) }
        GroupSettings.restartIfActive(id)
    }

    // Blacklist operations
    fun toggle(packageName: String) {
        val currentSelection = _blacklist.value
        val newSelection = if (packageName in currentSelection) {
            currentSelection - packageName
        } else {
            currentSelection + packageName
        }
        replaceBlacklist(newSelection)
    }

    private fun replaceBlacklist(newBlacklist: Set<String>) {
        if (newBlacklist == _blacklist.value) return

        _blacklist.value = newBlacklist
        edit { it.copy(packages = newBlacklist) }
    }

    // Per‑app proxy switch
    fun setPerAppProxyEnabled(enabled: Boolean) {
        if (_perAppProxyEnabled.value != enabled) {
            _perAppProxyEnabled.value = enabled
            edit { it.copy(enabled = enabled) }
        }
    }

    fun setBypassAppsEnabled(enabled: Boolean) {
        if (_bypassApps.value != enabled) {
            _bypassApps.value = enabled
            edit { it.copy(bypass = enabled) }
        }
    }

    // Load and filter apps
    fun loadApps(context: Context) {
        if (appsAll != null || isAppListLoading) return

        val applicationContext = context.applicationContext
        isAppListLoading = true
        launchLoading {
            try {
                val apps = withContext(Dispatchers.IO) {
                    val list = AppManagerUtil.loadNetworkAppList(applicationContext)
                    sortApps(list)
                }
                appsAll = apps
                _displayedApps.value = applyFilter(currentQuery)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LogUtil.e(AppConfig.ANG_PACKAGE, "Error loading apps", e)
            } finally {
                isAppListLoading = false
            }
        }
    }

    fun filterApps(query: String) {
        currentQuery = query
        _displayedApps.value = applyFilter(query)
    }

    private fun applyFilter(query: String): List<AppInfo> {
        val apps = appsAll ?: return emptyList()
        if (query.isEmpty()) return apps

        return apps.filter {
            it.appName.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
        }
    }

    private fun sortApps(apps: List<AppInfo>): List<AppInfo> {
        val collator = Collator.getInstance()
        val selectedPackages = _blacklist.value
        return apps.sortedWith { p1, p2 ->
            val s1 = p1.packageName in selectedPackages
            val s2 = p2.packageName in selectedPackages
            when {
                s1 && !s2 -> -1
                !s1 && s2 -> 1
                p1.isSystemApp && !p2.isSystemApp -> 1
                !p1.isSystemApp && p2.isSystemApp -> -1
                else -> collator.compare(p1.appName, p2.appName)
            }
        }
    }

    // Bulk actions
    fun selectAll() {
        val displayedApps = _displayedApps.value
        val currentSelection = _blacklist.value
        val allSelected = displayedApps.all { it.packageName in currentSelection }
        val newSelection = currentSelection.toMutableSet().apply {
            displayedApps.forEach { app ->
                if (allSelected) remove(app.packageName) else add(app.packageName)
            }
        }
        replaceBlacklist(newSelection)
        setPerAppProxyEnabled(true)
    }

    fun invertSelection() {
        val packageNames = _displayedApps.value.map { it.packageName }
        replaceBlacklist(AppSelection.invert(_blacklist.value, packageNames))
        setPerAppProxyEnabled(true)
    }

    /**
     * Reads a pasted list and offers it through [pendingImport]. The selection changes only after the
     * user chooses to add to it or to replace it; text without a package name changes nothing.
     */
    fun importSelection(content: String) {
        launchLoading {
            val packages = withContext(Dispatchers.Default) {
                SplitAppList.readClipboard(content)?.entries?.toSet()
            }
            if (packages == null) toastError(R.string.per_app_import_failed)
            _pendingImport.value = packages
        }
    }

    fun applyImport(packages: Set<String>, replace: Boolean) {
        _pendingImport.value = null
        replaceBlacklist(if (replace) packages else _blacklist.value + packages)
        setPerAppProxyEnabled(true)
    }

    fun dismissImport() {
        _pendingImport.value = null
    }

    fun exportSelection(): String = SplitAppList.write(_blacklist.value)
}

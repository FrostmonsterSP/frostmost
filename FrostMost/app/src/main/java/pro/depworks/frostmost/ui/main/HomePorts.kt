package pro.depworks.frostmost.ui.main

import kotlinx.coroutines.Job

/** What the home models ask of the ViewModel about groups and the connection. */
internal interface HomePorts {
    fun setupGroupTab(forceRefresh: Boolean = false): Job
    fun subscriptionIdChanged(id: String)
    fun refreshSelectedGuid()
    fun refreshGroupSettings(): Job

    /** Restarts a VPN connected to [groupId]. */
    suspend fun restartIfConnected(groupId: String)
}

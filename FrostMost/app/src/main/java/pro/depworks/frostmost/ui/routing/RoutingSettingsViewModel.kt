package pro.depworks.frostmost.ui.routing

import android.app.Application
import androidx.lifecycle.viewModelScope
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.handler.GroupSettings
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.ui.base.BaseViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class RoutingSettingsViewModel(application: Application) : BaseViewModel(application) {
    private val operations = Mutex()
    private var groupId = AppConfig.DEFAULT_SUBSCRIPTION_ID
    private val _rulesetsFlow = MutableStateFlow<List<RulesetItem>>(emptyList())
    val rulesetsFlow: StateFlow<List<RulesetItem>> = _rulesetsFlow.asStateFlow()

    /** Shows the rules of [groupId]; called before anything else. */
    fun open(groupId: String) {
        this.groupId = groupId
    }

    fun reload() = refresh {}

    fun update(id: String, enabled: Boolean) = refresh {
        SettingsManager.setRoutingRuleEnabled(groupId, id, enabled)
        GroupSettings.restartIfActive(groupId)
    }

    fun move(fromId: String, toId: String) = refresh {
        SettingsManager.moveRoutingRule(groupId, fromId, toId)
        GroupSettings.restartIfActive(groupId)
    }

    // Serialize drag events and reloads in the order the UI submitted them.
    private fun refresh(change: () -> Unit) {
        viewModelScope.launch {
            operations.withLock {
                _rulesetsFlow.value = withContext(Dispatchers.IO) {
                    change()
                    SettingsManager.getRoutingRulesets(groupId)
                }
            }
        }
    }
}

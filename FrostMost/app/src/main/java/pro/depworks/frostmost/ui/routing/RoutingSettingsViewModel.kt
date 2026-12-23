package pro.depworks.frostmost.ui.routing

import android.app.Application
import androidx.lifecycle.viewModelScope
import pro.depworks.frostmost.dto.entities.RulesetItem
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
    private val _rulesetsFlow = MutableStateFlow<List<RulesetItem>>(emptyList())
    val rulesetsFlow: StateFlow<List<RulesetItem>> = _rulesetsFlow.asStateFlow()

    fun reload() = refresh {}

    fun update(id: String, enabled: Boolean) = refresh {
        SettingsManager.setRoutingRuleEnabled(id, enabled)
    }

    fun move(fromId: String, toId: String) = refresh {
        SettingsManager.moveRoutingRule(fromId, toId)
    }

    // Serialize drag events and reloads in the order the UI submitted them.
    private fun refresh(change: () -> Unit) {
        viewModelScope.launch {
            operations.withLock {
                _rulesetsFlow.value = withContext(Dispatchers.IO) {
                    change()
                    SettingsManager.getRoutingRulesets()
                }
            }
        }
    }
}

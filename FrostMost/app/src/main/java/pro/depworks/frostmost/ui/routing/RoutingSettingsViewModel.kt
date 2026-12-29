package pro.depworks.frostmost.ui.routing

import android.app.Application
import androidx.lifecycle.viewModelScope
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.enums.RoutingType
import pro.depworks.frostmost.handler.AppSettings
import pro.depworks.frostmost.handler.GroupSettings
import pro.depworks.frostmost.handler.SettingsChangeManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.ui.base.BaseViewModel
import pro.depworks.frostmost.util.LogUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class RoutingSettingsViewModel(application: Application) : BaseViewModel(application) {
    private val operations = Mutex()
    private var groupId = AppConfig.DEFAULT_SUBSCRIPTION_ID
    private val _rulesetsFlow = MutableStateFlow<List<RulesetItem>>(emptyList())
    val rulesetsFlow: StateFlow<List<RulesetItem>> = _rulesetsFlow.asStateFlow()

    private val _domainStrategy = MutableStateFlow(AppSettings.routingDomainStrategy.default())
    val domainStrategy: StateFlow<String> = _domainStrategy.asStateFlow()

    private val _imported = Channel<Boolean>(Channel.BUFFERED)

    /** The result of each import: whether the rules of the group were replaced. */
    val imported = _imported.receiveAsFlow()

    /** Shows the rules of [groupId]; called before anything else. */
    fun open(groupId: String) {
        this.groupId = groupId
        _domainStrategy.value = AppSettings.routingDomainStrategy.read()
    }

    fun selectDomainStrategy(value: String) {
        if (value == _domainStrategy.value) return
        val setting = AppSettings.routingDomainStrategy
        setting.write(value)
        SettingsChangeManager.notifySettingChanged(setting.key)
        _domainStrategy.value = value
    }

    fun importRules(content: String?) = replaceRules { SettingsManager.resetRoutingRulesets(groupId, content) }

    fun importPreset(type: RoutingType) =
        replaceRules { SettingsManager.resetRoutingRulesetsFromPresets(getApplication(), groupId, type) }

    private fun replaceRules(replace: () -> Boolean) {
        viewModelScope.launch {
            operations.withLock {
                val replaced = withContext(Dispatchers.IO) {
                    try {
                        replace().also { if (it) GroupSettings.restartIfActive(groupId) }
                    } catch (e: Exception) {
                        LogUtil.e(AppConfig.TAG, "Failed to import the rules of group $groupId", e)
                        false
                    }
                }
                if (replaced) _rulesetsFlow.value = withContext(Dispatchers.IO) { SettingsManager.getRoutingRulesets(groupId) }
                _imported.send(replaced)
            }
        }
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

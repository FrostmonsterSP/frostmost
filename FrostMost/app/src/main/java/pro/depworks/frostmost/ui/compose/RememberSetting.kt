package pro.depworks.frostmost.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import pro.depworks.frostmost.handler.AppSetting
import pro.depworks.frostmost.handler.SettingsChangeManager

/** The value of [setting] as a state of the screen: a change is stored and reported. */
@Composable
fun <T : Any> rememberSetting(setting: AppSetting<T>): MutableState<T> {
    val state = remember(setting.key) { mutableStateOf(setting.read()) }

    LaunchedEffect(setting.key) {
        snapshotFlow { state.value }
            .drop(1)
            .distinctUntilChanged()
            .collectLatest { value ->
                setting.write(value)
                SettingsChangeManager.notifySettingChanged(setting.key)
            }
    }
    return state
}

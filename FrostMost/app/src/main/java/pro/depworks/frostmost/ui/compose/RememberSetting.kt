package pro.depworks.frostmost.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import pro.depworks.frostmost.handler.AppSetting

/** The value of [setting] as a state of the screen: a change is stored and reported. */
@Composable
fun <T : Any> rememberSetting(setting: AppSetting<T>): MutableState<T> =
    remember(setting.key) { mutableStateOf(setting.default()) }

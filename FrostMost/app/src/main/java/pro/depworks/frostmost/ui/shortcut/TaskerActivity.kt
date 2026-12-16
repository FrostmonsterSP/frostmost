package pro.depworks.frostmost.ui.shortcut

import android.content.Intent
import android.os.Bundle
import android.text.TextUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.ui.base.BaseComponentActivity
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FrostCardGroup
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.SettingsSwitchItem
import pro.depworks.frostmost.ui.compose.frostListBottomPadding
import pro.depworks.frostmost.ui.compose.verticalScrollbar
import pro.depworks.frostmost.util.LogUtil

data class TaskerItem(
    val label: String,
    val guid: String,
)

class TaskerActivity : BaseComponentActivity() {

    private val items = mutableListOf<TaskerItem>()

    private val switchState = mutableStateOf(false)
    private val selectedPosition = mutableStateOf(-1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        items.add(TaskerItem(label = getString(R.string.tasker_current_server), guid = AppConfig.TASKER_DEFAULT_GUID))

        MmkvManager.decodeAllServerList().forEach { key ->
            MmkvManager.decodeServerConfig(key)?.let { config ->
                items.add(TaskerItem(label = config.remarks, guid = key))
            }
        }

        init()
    }

    @Composable
    override fun ScreenContent() {
        TaskerScreen(
            items = items,
            switchState = switchState,
            selectedPosition = selectedPosition,
            onBackClick = { finish() },
            onSave = { confirmFinish() }
        )
    }

    private fun init() {
        try {
            val bundle = intent?.getBundleExtra(AppConfig.TASKER_EXTRA_BUNDLE)
            val switch = bundle?.getBoolean(AppConfig.TASKER_EXTRA_BUNDLE_SWITCH, false)
            val guid = bundle?.getString(AppConfig.TASKER_EXTRA_BUNDLE_GUID, "")

            if (switch == null || TextUtils.isEmpty(guid)) {
                return
            } else {
                switchState.value = switch
                selectedPosition.value = items.indexOfFirst { it.guid == guid.toString() }
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to initialize Tasker settings", e)
        }
    }

    private fun confirmFinish() {
        val position = selectedPosition.value
        if (position < 0) {
            return
        }

        val extraBundle = Bundle()
        extraBundle.putBoolean(AppConfig.TASKER_EXTRA_BUNDLE_SWITCH, switchState.value)
        extraBundle.putString(AppConfig.TASKER_EXTRA_BUNDLE_GUID, items[position].guid)
        val intent = Intent()

        val blurb = getString(
            if (switchState.value) R.string.tasker_blurb_start else R.string.tasker_blurb_stop,
            items[position].label
        )

        intent.putExtra(AppConfig.TASKER_EXTRA_BUNDLE, extraBundle)
        intent.putExtra(AppConfig.TASKER_EXTRA_STRING_BLURB, blurb)
        setResult(RESULT_OK, intent)
        finish()
    }
}

@Composable
fun TaskerScreen(
    items: List<TaskerItem>,
    switchState: MutableState<Boolean>,
    selectedPosition: MutableState<Int>,
    onBackClick: () -> Unit,
    onSave: () -> Unit
) {
    val listState = rememberLazyListState()
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.tasker_title),
                onBackClick = onBackClick,
                actions = {
                    IconButton(onClick = onSave) {
                        Icon(painterResource(R.drawable.ic_fab_check), contentDescription = stringResource(R.string.acc_save))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            FrostCardGroup(Modifier.padding(horizontal = FrostSpacing.screenH, vertical = FrostSpacing.l)) {
                SettingsSwitchItem(
                    title = stringResource(R.string.tasker_start_service),
                    checked = switchState.value,
                    onCheckedChange = { switchState.value = it }
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScrollbar(listState),
                contentPadding = PaddingValues(
                    start = FrostSpacing.screenH,
                    end = FrostSpacing.screenH,
                    bottom = frostListBottomPadding(),
                )
            ) {
                itemsIndexed(items, key = { _, item -> item.guid }) { index, item ->
                    val selected = selectedPosition.value == index
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(FrostRadius.tile)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { selectedPosition.value = index },
                            )
                            .heightIn(min = FrostSpacing.touchTarget)
                            .padding(horizontal = FrostSpacing.l, vertical = FrostSpacing.m),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
                    ) {
                        // Drawn only: the row is the one target and carries the selected state.
                        RadioButton(selected = selected, onClick = null)
                        Text(text = item.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

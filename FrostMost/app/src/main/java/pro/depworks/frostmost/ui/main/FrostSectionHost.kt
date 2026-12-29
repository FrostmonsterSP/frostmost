package pro.depworks.frostmost.ui.main

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import pro.depworks.frostmost.ui.*
import pro.depworks.frostmost.ui.apppicker.*
import pro.depworks.frostmost.ui.backup.*
import pro.depworks.frostmost.ui.base.*
import pro.depworks.frostmost.ui.checkupdate.*
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostWindowColors
import pro.depworks.frostmost.ui.logcat.*
import pro.depworks.frostmost.ui.perappproxy.*
import pro.depworks.frostmost.ui.routing.*
import pro.depworks.frostmost.ui.server.*
import pro.depworks.frostmost.ui.settings.*
import pro.depworks.frostmost.ui.subscription.*
import pro.depworks.frostmost.ui.userasset.*
import java.util.UUID

// Reuse the explicit intent contracts of external entries, including their domain IDs.
private fun sectionFactory(intent: Intent): SectionFactory? = when (intent.component?.className) {
    AboutActivity::class.java.name -> ::AboutSection
    TranslatorsActivity::class.java.name -> ::TranslatorsSection
    AppPickerActivity::class.java.name -> ::AppPickerSection
    BackupActivity::class.java.name -> ::BackupSection
    CheckUpdateActivity::class.java.name -> ::CheckUpdateSection
    LogcatActivity::class.java.name -> ::LogcatSection
    PerAppProxyActivity::class.java.name -> ::PerAppProxySection
    RoutingEditActivity::class.java.name -> ::RoutingEditSection
    RoutingSettingActivity::class.java.name -> ::RoutingSettingSection
    ServerCustomConfigActivity::class.java.name -> ::ServerCustomConfigSection
    ServerGroupActivity::class.java.name -> ::ServerGroupSection
    ServerHttpActivity::class.java.name -> ::ServerHttpSection
    ServerHysteria2Activity::class.java.name -> ::ServerHysteria2Section
    ServerProxyChainActivity::class.java.name -> ::ServerProxyChainSection
    ServerShadowsocksActivity::class.java.name -> ::ServerShadowsocksSection
    ServerSocksActivity::class.java.name -> ::ServerSocksSection
    ServerTrojanActivity::class.java.name -> ::ServerTrojanSection
    ServerVlessActivity::class.java.name -> ::ServerVlessSection
    ServerVmessActivity::class.java.name -> ::ServerVmessSection
    ServerWireguardActivity::class.java.name -> ::ServerWireguardSection
    SettingsActivity::class.java.name -> ::SettingsSection
    SubEditActivity::class.java.name -> ::SubEditSection
    SubSettingActivity::class.java.name -> ::SubSettingSection
    UserAssetActivity::class.java.name -> ::UserAssetSection
    UserAssetUrlActivity::class.java.name -> ::UserAssetUrlSection
    else -> null
}

internal class SectionStores : ViewModel() {
    private val entries = mutableMapOf<String, ViewModelStoreOwner>()

    fun owner(key: String) = entries.getOrPut(key) {
        object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() }
    }

    fun release(key: String) { entries.remove(key)?.viewModelStore?.clear() }

    override fun onCleared() {
        entries.values.forEach { it.viewModelStore.clear() }
    }
}

private const val ENTRY = "frost.entry"
private const val SECTION = "frost.section"
private val Intent.entryKey get() = requireNotNull(getStringExtra(ENTRY))

internal class FrostNavigator(
    private val activity: MainActivity,
    private val stores: SectionStores,
    private val state: MutableState<List<Intent>>,
    private val saved: androidx.compose.runtime.saveable.SaveableStateHolder,
    private val onReturn: (Intent?) -> Unit,
) {
    private val stack get() = state.value
    private val current get() = stack.lastOrNull()
    val selected get() = stack.firstOrNull()?.getStringExtra(SECTION)?.let { name -> MainDestination.entries.find { it.name == name } }
    val isHome get() = stack.isEmpty()
    val isCheckingUpdate get() = current?.component?.className == CheckUpdateActivity::class.java.name

    /** The group the open screens are about, null for a screen of the whole app and for a new subscription. */
    val group: String?
        get() = stack.asReversed().firstNotNullOfOrNull { entry ->
            (entry.getStringExtra(EXTRA_GROUP_ID) ?: entry.getStringExtra(EXTRA_SUBSCRIPTION_ID))?.takeIf { it.isNotEmpty() }
        }
    var pickerResult by mutableStateOf<Intent?>(null)

    fun open(intent: Intent, section: MainDestination? = null) {
        if (sectionFactory(intent) == null) {
            activity.startActivity(intent)
            return
        }
        if (section != null) home()
        intent.putExtra(ENTRY, UUID.randomUUID().toString())
        intent.putExtra(SECTION, section?.name)
        state.value = ArrayList(stack + intent)
    }

    fun home() {
        if (stack.isEmpty()) return
        stack.forEach(::release)
        state.value = arrayListOf()
        pickerResult = null
        onReturn(null)
    }

    private fun release(entry: Intent) {
        saved.removeState(entry.entryKey)
        stores.release(entry.entryKey)
    }

    @Composable
    fun Content(runningGuid: String?, colors: FrostWindowColors, modifier: Modifier, home: @Composable () -> Unit) {
        val entry = current
        saved.SaveableStateProvider(entry?.entryKey ?: "home") {
            if (entry == null) {
                home()
            } else {
                val activeServer = rememberUpdatedState(runningGuid)
                val environment = remember(entry) {
                    SectionEnvironment(activity, entry, stores.owner(entry.entryKey), { open(it) }, activeServer) { _, result ->
                        if (current === entry) {
                            release(entry)
                            state.value = ArrayList(stack.dropLast(1))
                            if (stack.isEmpty()) onReturn(result)
                            else if (entry.component?.className == AppPickerActivity::class.java.name) pickerResult = result
                        }
                    }
                }
                val limit = if (selected == MainDestination.Settings) Modifier
                    else Modifier.widthIn(max = FrostSpacing.maxContentWidth)
                // The page reaches the edges of the window, beside the cutout too; its content does not.
                SectionPage(colors) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                        Box(limit.fillMaxSize().then(modifier)) {
                            CompositionLocalProvider(LocalNavigator provides this@FrostNavigator) {
                                SectionContent(environment, requireNotNull(sectionFactory(entry)))
                            }
                        }
                    }
                }
            }
        }
    }
}

internal val LocalNavigator = staticCompositionLocalOf<FrostNavigator?> { null }

@Composable
internal fun MainActivity.rememberNavigator(stores: SectionStores, onReturn: (Intent?) -> Unit): FrostNavigator {
    val stack = rememberSaveable { mutableStateOf<List<Intent>>(emptyList()) }
    val saved = rememberSaveableStateHolder()
    return remember { FrostNavigator(this, stores, stack, saved, onReturn) }
}

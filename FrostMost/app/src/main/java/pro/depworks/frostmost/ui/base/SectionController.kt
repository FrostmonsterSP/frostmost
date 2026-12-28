package pro.depworks.frostmost.ui.base

import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner

/** External intents use the same content and result contract as the in-window navigator. */
abstract class SectionActivity : HelperBaseComponentActivity() {
    @Composable
    internal fun StandaloneSection(create: SectionFactory) {
        SectionContent(remember {
            SectionEnvironment(this, intent, this, ::startActivity) { code, data ->
                setResult(code, data)
                finish()
            }
        }, create)
    }
}

/** The subscription or "Manual" a screen of rules or apps works with. */
internal const val EXTRA_GROUP_ID = "groupId"

/** The subscription an editor was opened for, empty for a new one. */
internal const val EXTRA_SUBSCRIPTION_ID = "subId"

internal typealias SectionFactory = (SectionEnvironment) -> SectionController

internal class SectionEnvironment(
    val activity: HelperBaseComponentActivity,
    val intent: Intent,
    val owner: ViewModelStoreOwner,
    val open: (Intent) -> Unit,
    val activeServer: State<String?>? = null,
    val close: (Int, Intent?) -> Unit,
)

/** A controller owns callbacks only while its entry is visible. Its ViewModels live until pop. */
internal abstract class SectionController(
    private val environment: SectionEnvironment,
) : ContextWrapper(environment.activity), LifecycleOwner {
    override val lifecycle = LifecycleRegistry(this)
    protected val intent get() = environment.intent
    private var resultCode = android.app.Activity.RESULT_CANCELED
    private var result: Intent? = null

    /** The group the screen was opened for; without one, the group whose settings are in force. */
    protected val groupId: String
        get() = intent.getStringExtra(EXTRA_GROUP_ID) ?: pro.depworks.frostmost.handler.GroupSettings.activeGroupId()

    protected inline fun <reified T : ViewModel> sectionViewModel() = lazy {
        ViewModelProvider(environment.owner.viewModelStore, environment.activity.defaultViewModelProviderFactory,
            environment.activity.defaultViewModelCreationExtras)[T::class.java]
    }

    protected fun runningProfile(guid: String): Boolean {
        if (guid.isEmpty()) return false
        environment.activeServer?.let { return it.value == guid }
        return intent.getBooleanExtra("isRunning", false) &&
            guid == pro.depworks.frostmost.handler.MmkvManager.getSelectServer()
    }

    open fun loadEditor() {}
    open fun initialize() {}
    open fun onResume() {}
    @Composable abstract fun ScreenContent()

    override fun startActivity(intent: Intent) = environment.open(intent)

    fun setResult(code: Int, data: Intent) {
        resultCode = code
        result = data
    }

    open fun finish() = environment.close(resultCode, result)

    protected fun launchFileChooser(callback: (Uri?) -> Unit) =
        environment.activity.launchFileChooser { if (active) callback(it) }

    protected fun launchCreateDocument(name: String, callback: (Uri?) -> Unit) =
        environment.activity.launchCreateDocument(name) { if (active) callback(it) }

    protected fun launchQRCodeScanner(callback: (String?) -> Unit) =
        environment.activity.launchQRCodeScanner { if (active) callback(it) }

    private val active get() = lifecycle.currentState != Lifecycle.State.DESTROYED

    protected fun registerInstallerSettings(callback: () -> Unit) =
        environment.activity.activityResultRegistry.register(
            "frost.installSource", this, ActivityResultContracts.StartActivityForResult()
        ) { callback() }
}

@Composable
internal fun SectionContent(environment: SectionEnvironment, create: SectionFactory) {
    val controller = remember(environment) { create(environment) }
    var ready by remember(controller) { mutableStateOf(false) }
    DisposableEffect(controller) {
        controller.initialize()
        val parent = environment.activity.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            controller.lifecycle.handleLifecycleEvent(event)
            if (event == Lifecycle.Event.ON_RESUME) controller.onResume()
        }
        parent.addObserver(observer)
        onDispose {
            parent.removeObserver(observer)
            controller.lifecycle.currentState = Lifecycle.State.DESTROYED
        }
    }
    LaunchedEffect(controller) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { controller.loadEditor() }
        ready = true
    }
    BackHandler { controller.finish() }
    CompositionLocalProvider(
        LocalLifecycleOwner provides controller,
    ) {
        if (ready) controller.ScreenContent()
    }
}

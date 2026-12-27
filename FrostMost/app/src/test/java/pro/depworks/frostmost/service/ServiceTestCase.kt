package pro.depworks.frostmost.service

import android.app.Application
import android.app.Service
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.VpnService
import android.os.Looper
import android.os.ParcelFileDescriptor
import com.tencent.mmkv.MMKV
import libv2ray.CoreController
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.mockito.MockMakers
import org.mockito.Mockito
import org.mockito.Mockito.mockStatic
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowVpnService
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.core.CoreServiceManager
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.handler.MmkvManager
import java.io.File
import java.time.Duration
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Android's side of a VPN interface: every one that was opened is remembered, to see whether it was closed. */
@Implements(VpnService.Builder::class)
class ShadowVpnBuilder {
    companion object {
        val opened: MutableList<ParcelFileDescriptor> = Collections.synchronizedList(mutableListOf())

        @Volatile
        var gate = CountDownLatch(0)

        @Volatile
        var refuses = false

        @Volatile
        var requests = 0

        fun allClosed() = opened.toList().all { !it.fileDescriptor.valid() }

        fun reset() {
            opened.clear()
            gate = CountDownLatch(0)
            refuses = false
            requests = 0
        }
    }

    @Implementation
    fun establish(): ParcelFileDescriptor? {
        requests++
        gate.await(30, TimeUnit.SECONDS)
        if (refuses) return null
        return ParcelFileDescriptor.open(File("/dev/null"), ParcelFileDescriptor.MODE_READ_ONLY).also { opened += it }
    }

    // These parse addresses and look packages up with calls the JVM does not have.
    @Implementation
    fun addAddress(address: String, prefixLength: Int): VpnService.Builder? = null

    @Implementation
    fun addRoute(address: String, prefixLength: Int): VpnService.Builder? = null

    @Implementation
    fun addDnsServer(address: String): VpnService.Builder? = null

    @Implementation
    fun addDisallowedApplication(packageName: String): VpnService.Builder? = null
}

/**
 * Runs the real services and the real CoreServiceManager against a stand-in for the core, for `su` and for the storage.
 * The threads are real as well, so a race between a start and a stop is one here too.
 */
@Config(application = Application::class, sdk = [35], shadows = [ShadowVpnBuilder::class])
// Robolectric would make Conscrypt the first security provider of the whole process, and the TLS tests that share it fail.
@ConscryptMode(ConscryptMode.Mode.OFF)
abstract class ServiceTestCase {
    protected val app: Application get() = RuntimeEnvironment.getApplication()
    protected val rootDir: File get() = File(app.filesDir, AppConfig.ROOT_RUNTIME_DIR)
    private var service: ServiceController<out Service>? = null

    @Before
    fun prepare() {
        stores.values.forEach { it.clear() }
        mockStatic(MMKV::class.java).use { mmkv ->
            mmkv.`when`<MMKV> { MMKV.mmkvWithID(Mockito.anyString(), Mockito.anyInt()) }.thenAnswer { store(it.getArgument(0)) }
            // Every handle is resolved here: the services read them on threads this replacement does not reach.
            MmkvManager::class.java.declaredFields.filter { it.name.endsWith("\$delegate") }.forEach {
                it.isAccessible = true
                (it.get(MmkvManager) as Lazy<*>).value
            }
        }
        FrostMostApplication.application = Mockito.mock(FrostMostApplication::class.java) { it.method.invoke(app, *it.arguments) }

        CoreController.reset()
        ShadowVpnBuilder.reset()
        ShadowVpnService.setPrepareResult(null)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(5))
        rootDir.mkdirs()
        app.applicationInfo.nativeLibraryDir = app.filesDir.path
        File(app.filesDir, AppConfig.ROOT_TUN2SOCKS_BIN).writeText("")

        // The JNI library of HEV has no build for the JVM.
        MmkvManager.encodeSettings(AppConfig.PREF_USE_HEV_TUNNEL, false)
        val profile = ProfileItem.create(EConfigType.SOCKS).apply {
            remarks = "Test"
            server = "10.0.0.1"
            serverPort = "1080"
        }
        MmkvManager.setSelectServer(MmkvManager.encodeServerConfig("", profile))
    }

    @After
    fun nothingStaysBehind() {
        CoreController.gate.countDown()
        ShadowVpnBuilder.gate.countDown()
        destroy()
        awaitUntil("the core is still running") { !CoreController.isUp() && !CoreServiceManager.isTurnedOn() }
        awaitUntil("a VPN interface is still open") { ShadowVpnBuilder.allClosed() }
        assertFalse("two cores at once: ${CoreController.events}", "overlap" in CoreController.events)
        assertFalse("the core held the main thread", CoreController.blockedMain)
    }

    // ---------- The service, as Android drives it ----------

    protected fun create(type: Class<out Service>): Service {
        // Never the real `su`, and there is no shell for the stand-in on Windows.
        if (type == CoreRootService::class.java) assumeTrue("`su` is not the stand-in", suIsStandIn)
        val created = Robolectric.buildService(type, Intent(app, type)).create()
        service = created
        return created.get()
    }

    protected fun Service.command(startId: Int = 1, intent: Intent? = Intent(app, javaClass)): Int = onStartCommand(intent, 0, startId)

    protected fun destroy() {
        val destroyed = service ?: return
        service = null
        destroyed.destroy()
    }

    protected fun Service.isStopped() = shadowOf(this).isStoppedBySelf

    /** The user's stop, and Android's answer to stopSelf(). */
    protected fun Service.stopByUser() {
        send(AppConfig.MSG_STATE_STOP)
        assertTrue("the stop was not heard", isStopped())
        destroy()
    }

    protected fun send(message: Int) {
        app.sendBroadcast(
            Intent(AppConfig.BROADCAST_ACTION_SERVICE).setPackage(AppConfig.ANG_PACKAGE).putExtra("key", message)
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** The command the service sent itself after its start, null while there is none. */
    protected fun confirmation(): Intent? =
        generateSequence { shadowOf(app).nextStartedService }.firstOrNull { it.action?.endsWith("CONFIRM_START") == true }

    // ---------- What the screen hears ----------

    // A copy: Robolectric gives its live list, and the threads of the service add to it meanwhile.
    private fun toUi() = shadowOf(app).broadcastIntents.toList().filter { it.action == AppConfig.BROADCAST_ACTION_ACTIVITY }

    protected fun messages(): List<Int> = toUi().map { it.getIntExtra("key", 0) }

    protected fun message(what: Int): Intent = toUi().first { it.getIntExtra("key", 0) == what }

    protected fun failures(): List<String?> =
        toUi().filter { it.getIntExtra("key", 0) == AppConfig.MSG_STATE_START_FAILURE }.map { it.getStringExtra("content") }

    protected fun forgetMessages() = shadowOf(app).clearBroadcastIntents()

    // ---------- Time and network ----------

    protected fun awaitUntil(otherwise: String, seconds: Int = 10, condition: () -> Boolean) {
        val end = System.nanoTime() + seconds * 1_000_000_000L
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            if (System.nanoTime() > end) throw AssertionError("$otherwise; core=${CoreController.events}, messages=${messages()}")
            Thread.sleep(5)
        }
    }

    protected fun awaitMessage(what: Int) = awaitUntil("no message $what") { what in messages() }

    protected fun starts() = CoreController.events.toList().count { it == "start" }

    protected fun network(id: Int): Network = ShadowNetwork.newInstance(id)

    /** Tells the monitor of the running session what Android would. */
    protected fun connectivity(event: ConnectivityManager.NetworkCallback.() -> Unit) {
        val manager = shadowOf(app.getSystemService(ConnectivityManager::class.java))
        // The session registers its monitor right after it has announced itself.
        awaitUntil("nobody watches the network") { manager.networkCallbacks.isNotEmpty() }
        manager.networkCallbacks.toList().forEach(event)
    }

    private companion object {
        val suIsStandIn = File.separatorChar == '/' &&
            System.getenv("PATH").orEmpty().split(File.pathSeparator).firstOrNull { File(it, "su").canExecute() }
                ?.endsWith("src/test/bin") == true

        val stores = ConcurrentHashMap<String, ConcurrentHashMap<String, Any>>()

        fun store(id: String): MMKV {
            val values = stores.getOrPut(id) { ConcurrentHashMap() }
            val settings = Mockito.withSettings().mockMaker(MockMakers.SUBCLASS).stubOnly().defaultAnswer { call ->
                val key = call.arguments.getOrNull(0)
                val name = call.method.name
                when {
                    name == "encode" -> true.also {
                        val value = call.arguments[1]
                        if (value == null) values.remove(key as String) else values[key as String] = value
                    }

                    name.startsWith("decode") -> values[key] ?: call.arguments.getOrNull(1) ?: empty(call.method.returnType)
                    name == "containsKey" -> values.containsKey(key)
                    name == "allKeys" -> values.keys.toTypedArray()
                    name == "removeValueForKey" -> null.also { values.remove(key) }
                    name == "removeValuesForKeys" -> null.also { (key as Array<*>).forEach { values.remove(it) } }
                    name == "remove" -> call.mock.also { values.remove(key) }
                    else -> empty(call.method.returnType)
                }
            }
            return Mockito.mock(MMKV::class.java, settings)
        }

        private fun empty(type: Class<*>): Any? = when (type) {
            Boolean::class.java -> false
            Int::class.java -> 0
            Long::class.java -> 0L
            else -> null
        }
    }
}

package pro.depworks.frostmost.service

import android.content.Intent
import libv2ray.CoreController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowVpnService
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.core.StartFailure
import pro.depworks.frostmost.handler.GroupSettings
import pro.depworks.frostmost.handler.MmkvManager
import java.io.File
import java.util.concurrent.CountDownLatch

/** What only the VPN or only the root service does. */
@RunWith(RobolectricTestRunner::class)
class ServiceModeTest : ServiceTestCase() {
    private fun failureOf(prepare: () -> Unit): List<String?> {
        prepare()
        forgetMessages()
        val service = create(CoreVpnService::class.java)
        service.command()
        awaitUntil("the service goes on") { service.isStopped() }
        destroy()
        awaitMessage(AppConfig.MSG_STATE_STOP_SUCCESS)
        return failures()
    }

    @Test
    fun aVpnThatCannotBeSetUpSaysWhyAndNeverStartsTheCore() {
        assertEquals(listOf(StartFailure.VPN_INTERFACE.name), failureOf { ShadowVpnBuilder.refuses = true })
        ShadowVpnBuilder.refuses = false
        assertEquals(listOf(StartFailure.PERMISSION.name), failureOf { ShadowVpnService.setPrepareResult(Intent("consent")) })
        ShadowVpnService.setPrepareResult(null)
        // The interface is open by then; the library of HEV is missing on the JVM.
        assertEquals(
            listOf(StartFailure.CORE_FAILED.name),
            failureOf { MmkvManager.encodeSettings(AppConfig.PREF_USE_HEV_TUNNEL, true) },
        )
        assertEquals(1, ShadowVpnBuilder.opened.size)
        assertEquals(0, starts())
    }

    @Test
    fun theAppsOfTheConnectedGroupAreInForce() {
        val group = GroupSettings.activeGroupId()
        GroupSettings.updateApps(group) { it.copy(enabled = true, bypass = true, packages = setOf("org.example.bank")) }
        GroupSettings.updateApps("another") { it.copy(enabled = true, bypass = false, packages = setOf("org.example.other")) }

        create(CoreVpnService::class.java).command()
        awaitMessage(AppConfig.MSG_STATE_START_SUCCESS)

        assertEquals(setOf("org.example.bank", BuildConfig.APPLICATION_ID), ShadowVpnBuilder.disallowed.toSet())
        assertTrue(ShadowVpnBuilder.allowed.isEmpty())
    }

    @Test
    fun anInterfaceThatOpensAfterTheStopIsClosed() {
        ShadowVpnBuilder.gate = CountDownLatch(1)
        val service = create(CoreVpnService::class.java)
        service.command()
        awaitUntil("no interface was asked for") { ShadowVpnBuilder.requests == 1 }
        service.stopByUser()
        awaitMessage(AppConfig.MSG_STATE_STOP_SUCCESS)

        ShadowVpnBuilder.gate.countDown()
        awaitUntil("the interface stays open") { ShadowVpnBuilder.opened.size == 1 && ShadowVpnBuilder.allClosed() }
        assertEquals(0, starts())
    }

    @Test
    fun aRevokedPermissionIsAFailedStartOrALostVpn() {
        CoreController.gate = CountDownLatch(1)
        val starting = create(CoreVpnService::class.java) as CoreVpnService
        starting.command()
        awaitUntil("the core was not started") { starts() == 1 }
        starting.onRevoke()
        assertEquals(listOf(StartFailure.PERMISSION.name), failures())
        assertFalse(AppConfig.MSG_STATE_LOST in messages())
        CoreController.gate.countDown()
        destroy()
        awaitMessage(AppConfig.MSG_STATE_STOP_SUCCESS)

        forgetMessages()
        val running = create(CoreVpnService::class.java) as CoreVpnService
        running.command()
        awaitMessage(AppConfig.MSG_STATE_START_SUCCESS)
        running.onRevoke()
        assertTrue(AppConfig.MSG_STATE_LOST in messages())
        assertEquals(false, MmkvManager.decodeSessionOn())
    }

    @Test
    fun rootIsConnectedOnlyWithItsRules() {
        File(rootDir, "setup.delay").writeText("1")
        val service = create(CoreRootService::class.java)
        service.command()
        awaitUntil("the core is not up") { CoreController.isUp() }
        send(AppConfig.MSG_REGISTER_CLIENT)
        assertEquals(emptyList<Int>(), messages())
        awaitMessage(AppConfig.MSG_STATE_START_SUCCESS)
        assertEquals(listOf("setup_rules", "setup_rules done"), suLog().takeLast(2))
    }

    @Test
    fun rootWithoutItsRulesSaysWhyAndIsNotConnected() {
        File(rootDir, "setup.fail").writeText("")
        val service = create(CoreRootService::class.java)
        service.command()
        awaitUntil("the service goes on") { service.isStopped() }
        assertEquals(listOf(StartFailure.TUNNEL_FAILED.name), failures())
        assertFalse(AppConfig.MSG_STATE_START_SUCCESS in messages())
        assertNull(confirmation())
        assertNull(MmkvManager.decodeSessionOn())
        destroy()
        awaitMessage(AppConfig.MSG_STATE_STOP_SUCCESS)
    }

    @Test
    fun aStopWhileTheRulesAreInstalledRemovesThemBeforeTheCore() {
        File(rootDir, "setup.delay").writeText("1")
        val service = create(CoreRootService::class.java)
        service.command()
        awaitUntil("the rules were not asked for") { "setup_rules" in suLog() }
        // onDestroy() returns only when the rules are gone: Android may kill the process right after it.
        service.stopByUser()
        assertEquals(
            listOf("setup_rules", "setup_rules done", "teardown_rules", "teardown_rules done"),
            suLog().takeLast(4),
        )
        awaitMessage(AppConfig.MSG_STATE_STOP_SUCCESS)
        assertFalse(AppConfig.MSG_STATE_START_SUCCESS in messages())
    }

    private fun suLog(): List<String> = File(rootDir, "su.log").takeIf { it.exists() }?.readLines().orEmpty()
}

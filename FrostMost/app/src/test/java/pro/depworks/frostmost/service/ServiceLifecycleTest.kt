package pro.depworks.frostmost.service

import android.app.Service
import android.content.Intent
import libv2ray.CoreController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.shadows.ShadowSystemClock
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.core.CoreServiceManager
import pro.depworks.frostmost.core.StartFailure
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.helper.MessageHelper
import pro.depworks.frostmost.receiver.WidgetProvider
import java.time.Duration
import java.util.concurrent.CountDownLatch

/** What the three run modes have in common. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class ServiceLifecycleTest(private val mode: Class<out Service>) : ServiceTestCase() {
    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun modes(): List<Class<out Service>> =
            listOf(CoreVpnService::class.java, CoreProxyOnlyService::class.java, CoreRootService::class.java)
    }

    private fun running(): Service = create(mode).also {
        it.command()
        awaitMessage(AppConfig.MSG_STATE_START_SUCCESS)
    }

    private fun insideTheNativeStart(): Service {
        CoreController.gate = CountDownLatch(1)
        return create(mode).also {
            it.command()
            awaitUntil("the core was not started") { starts() == 1 }
        }
    }

    @Test
    fun aSecondCommandChangesNothingAndOnlyARunningSessionIsSticky() {
        val service = create(mode)
        assertEquals(Service.START_NOT_STICKY, service.command(1))
        awaitMessage(AppConfig.MSG_STATE_START_SUCCESS)
        assertEquals(true, MmkvManager.decodeSessionOn())

        var confirmation: Intent? = null
        awaitUntil("the start was not confirmed") { confirmation = confirmation ?: confirmation(); confirmation != null }
        assertEquals(Service.START_STICKY, service.command(2, confirmation))
        assertEquals(Service.START_STICKY, service.command(3))
        assertEquals(Service.START_STICKY, service.command(4, null))
        assertEquals(1, starts())
        assertEquals(1, messages().count { it == AppConfig.MSG_STATE_START_SUCCESS })

        service.stopByUser()
        awaitMessage(AppConfig.MSG_STATE_STOP_SUCCESS)
        assertEquals(false, MmkvManager.decodeSessionOn())
        assertEquals(listOf("start", "up", "stop"), CoreController.events.toList())
    }

    @Test
    fun whileTheCoreStartsTheNewestCommandGetsTheResult() {
        val service = insideTheNativeStart()
        assertFalse(CoreServiceManager.isRunning())
        assertTrue(CoreServiceManager.isStarting)
        val newer = Intent(app, mode).putExtra(MessageHelper.EXTRA_REQUEST_ID, "newer")
        assertEquals(Service.START_NOT_STICKY, service.command(2, newer))
        send(AppConfig.MSG_REGISTER_CLIENT)
        assertEquals(emptyList<Int>(), messages())

        CoreController.gate.countDown()
        awaitMessage(AppConfig.MSG_STATE_START_SUCCESS)
        assertEquals("newer", message(AppConfig.MSG_STATE_START_SUCCESS).getStringExtra(MessageHelper.EXTRA_REQUEST_ID))
        assertEquals(1, starts())
    }

    @Test
    fun aStopDuringTheNativeStartWinsAndTheNextStartWaitsForIt() {
        insideTheNativeStart().stopByUser()
        assertFalse(CoreServiceManager.isStarting)

        val next = create(mode)
        next.command()
        Thread.sleep(200)
        assertEquals(1, starts())

        CoreController.gate.countDown()
        awaitMessage(AppConfig.MSG_STATE_START_SUCCESS)
        assertEquals(listOf("start", "up", "stop", "start", "up"), CoreController.events.toList())
        assertEquals(emptyList<String>(), failures())
        assertEquals(true, MmkvManager.decodeSessionOn())
        assertFalse(next.isStopped())
    }

    @Test
    fun aStopIsReportedEvenWhileTheCoreStillHangs() {
        assumeFalse("The removal of the rules has ten seconds there", mode == CoreRootService::class.java)
        insideTheNativeStart().stopByUser()
        awaitMessage(AppConfig.MSG_STATE_STOP_SUCCESS)
        assertEquals(listOf("start"), CoreController.events.toList())
        assertEquals(false, MmkvManager.decodeSessionOn())

        CoreController.gate.countDown()
        awaitUntil("the late core was not stopped") { "stop" in CoreController.events }
        assertFalse(AppConfig.MSG_STATE_START_SUCCESS in messages())
    }

    @Test
    fun aRejectedConfigurationEndsTheServiceAndTheNextStartWorks() {
        CoreController.rejects = true
        val service = create(mode)
        service.command()
        awaitUntil("the service goes on") { service.isStopped() }
        assertEquals(listOf(StartFailure.CORE_FAILED.name), failures())
        destroy()
        awaitMessage(AppConfig.MSG_STATE_STOP_SUCCESS)
        assertTrue(ShadowVpnBuilder.allClosed())

        CoreController.rejects = false
        running()
    }

    @Test
    fun aConfirmationThatComesAfterTheStopStartsNothing() {
        val service = running()
        var confirmation: Intent? = null
        awaitUntil("the start was not confirmed") { confirmation = confirmation ?: confirmation(); confirmation != null }
        service.stopByUser()
        awaitUntil("the core is still up") { !CoreController.isUp() }

        val fresh = create(mode)
        assertEquals(Service.START_NOT_STICKY, fresh.command(1, confirmation))
        assertTrue(fresh.isStopped())
        assertEquals(1, starts())
    }

    @Test
    fun aNewNetworkRestartsTheCoreAndAStopDuringThatWins() {
        val service = running()
        connectivity { onAvailable(network(1)) }
        connectivity { onAvailable(network(2)) }
        awaitMessage(AppConfig.MSG_STATE_RELOADED)
        assertEquals(listOf("start", "up", "stop", "start", "up"), CoreController.events.toList())

        CoreController.gate = CountDownLatch(1)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(5))
        connectivity { onAvailable(network(3)) }
        awaitUntil("the core was not restarted") { starts() == 3 }
        service.stopByUser()
        CoreController.gate.countDown()
        awaitMessage(AppConfig.MSG_STATE_STOP_SUCCESS)
        awaitUntil("the core is still up") { !CoreController.isUp() }
    }

    @Test
    fun theWidgetTurnsOffASessionThatWaitsForANetwork() {
        val service = running()
        connectivity { onAvailable(network(1)) }
        CoreController.rejects = true
        connectivity { onAvailable(network(2)) }
        awaitUntil("the core was not restarted") { starts() == 2 }
        connectivity { onLost(network(2)) }
        connectivity { onLost(network(1)) }
        // The wait before the second attempt, which finds no network.
        Thread.sleep(2_500)
        assertFalse(CoreServiceManager.isRunning())
        assertTrue(CoreServiceManager.isTurnedOn())

        WidgetProvider().onReceive(app, Intent(AppConfig.BROADCAST_ACTION_WIDGET_CLICK))
        awaitUntil("the widget did not stop the service") { service.isStopped() }
        destroy()
        awaitMessage(AppConfig.MSG_STATE_STOP_SUCCESS)
        assertEquals(false, MmkvManager.decodeSessionOn())
        assertEquals(2, starts())
    }
}

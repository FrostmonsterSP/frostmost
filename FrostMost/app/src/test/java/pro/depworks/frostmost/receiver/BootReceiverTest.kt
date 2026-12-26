package pro.depworks.frostmost.receiver

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.multiprocess.RemoteWorkManager
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.MmkvStorageTestCase

class BootReceiverTest : MmkvStorageTestCase() {
    private val context = mock<Context>()
    private val scheduler = mock<RemoteWorkManager>()

    private fun receive(action: String) {
        val intent = mock<Intent>()
        whenever(intent.action).thenReturn(action)
        mockStatic(Log::class.java).use {
            mockStatic(RemoteWorkManager::class.java).use { remote ->
                remote.`when`<RemoteWorkManager> { RemoteWorkManager.getInstance(context) }.thenReturn(scheduler)
                BootReceiver().onReceive(context, intent)
            }
        }
    }

    @Test
    fun theSubscriptionScheduleDoesNotDependOnTheVpn() {
        MmkvManager.encodeSessionOn(false)
        receive(Intent.ACTION_BOOT_COMPLETED)
        verify(scheduler).cancelUniqueWork("split_app_list")
        verify(context, never()).startForegroundService(any())
    }

    @Test
    fun anotherActionDoesNothing() {
        receive("unknown")
        verifyNoInteractions(scheduler)
    }
}

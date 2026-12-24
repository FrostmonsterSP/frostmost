package pro.depworks.frostmost.handler

import android.content.Context
import androidx.work.WorkerParameters
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock

class SubscriptionWorkerFactoryTest {
    private val context = mock<Context>()
    private val params = mock<WorkerParameters>()

    @Test
    fun restoresEveryStoredWorkerTypeAcrossPackageRenames() {
        val factory = SubscriptionUpdater.WorkerFactory
        assertInstanceOf(
            SubscriptionUpdater.UpdateTask::class.java,
            factory.createWorker(context, "legacy.client.handler.SubscriptionUpdater\$UpdateTask", params)
        )
        assertInstanceOf(
            SubscriptionUpdater.SplitAppListTask::class.java,
            factory.createWorker(context, "legacy.client.handler.SubscriptionUpdater\$SplitAppListTask", params)
        )
        assertInstanceOf(
            AppUpdateReminder.CheckTask::class.java,
            factory.createWorker(context, "legacy.client.handler.AppUpdateReminder\$CheckTask", params)
        )
    }

    @Test
    fun leavesOtherWorkersToWorkManager() {
        val factory = SubscriptionUpdater.WorkerFactory
        assertNull(factory.createWorker(context, "legacy.client.handler.Other\$UpdateTask", params))
        assertNull(factory.createWorker(context, "legacy.client.handler.SubscriptionUpdater\$Unknown", params))
    }
}

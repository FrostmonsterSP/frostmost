package pro.depworks.frostmost.service

import android.app.ActivityManager
import android.content.Context
import pro.depworks.frostmost.core.CoreConfigManager
import pro.depworks.frostmost.core.CoreNativeManager
import pro.depworks.frostmost.dto.RealPingEvent
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.extension.isComplexType
import pro.depworks.frostmost.extension.isNotNullEmpty
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.handler.SpeedtestManager
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

internal object RealPingExecutionLimiter {
    private val customConfigMutex = Mutex()

    suspend fun <T> run(configType: EConfigType, block: () -> T): T {
        // Custom profiles bypass speed-test trimming and start complete Xray configs.
        // Parallel teardown can abort the native probe process, so serialize their
        // JNI measurements globally across batches.
        return if (configType == EConfigType.CUSTOM) {
            customConfigMutex.withLock { block() }
        } else {
            block()
        }
    }
}

/**
 * Limits how often a batch reports progress. Every report is a notification update and, in the
 * server check, a broadcast to the UI, while a TCP batch can finish dozens of servers a second.
 */
internal class ProgressThrottle(private val intervalNanos: Long) {
    private var lastReport: Long? = null

    @Synchronized
    fun tryReport(nowNanos: Long): Boolean {
        val last = lastReport
        if (last != null && nowNanos - last < intervalNanos) return false
        lastReport = nowNanos
        return true
    }
}

/**
 * How many [servers] of one batch are checked at once. A real-delay check runs a core of its own, so memory and
 * processors limit it; a TCP check only waits for a socket.
 */
internal fun testConcurrency(servers: Int, processors: Int, isLowRam: Boolean, onlyTcp: Boolean): Int {
    val most = when {
        onlyTcp -> if (isLowRam) 16 else 32
        isLowRam -> 4
        else -> (processors * 2).coerceIn(4, 16)
    }
    return servers.coerceIn(1, most)
}

/**
 * Worker that runs a batch of real-ping tests independently.
 * Each batch owns its own CoroutineScope/dispatcher and can be cancelled separately.
 */
class RealPingWorkerService internal constructor(
    private val context: Context,
    private val guids: List<String>,
    private val onlyTcp: Boolean,
    private val executor: ExecutorService,
    private val onEvent: (RealPingEvent) -> Unit,
) {
    constructor(
        context: Context,
        guids: List<String>,
        onlyTcp: Boolean = false,
        onEvent: (RealPingEvent) -> Unit = {},
    ) : this(context, guids, onlyTcp, newExecutor(context, guids.size, onlyTcp), onEvent)

    private val job = SupervisorJob()
    private val dispatcher = executor.asCoroutineDispatcher()
    private val scope = CoroutineScope(job + dispatcher + CoroutineName("RealPingBatchWorker"))

    private val runningCount = AtomicInteger(0)
    private val totalCount = AtomicInteger(0)
    private val progressThrottle = ProgressThrottle(PROGRESS_INTERVAL_NANOS)

    init {
        // Closing belongs to the job, not to the last coroutine of the batch: a batch cancelled while
        // that coroutine is still queued never runs it, and the pool threads would stay forever.
        job.invokeOnCompletion { close() }
    }

    fun start() {
        val jobs = guids.map { guid ->
            totalCount.incrementAndGet()
            scope.launch {
                runningCount.incrementAndGet()
                try {
                    val result = if (onlyTcp) startTcping(guid) else startRealPing(guid)
                    if (scope.isActive) {
                        onEvent(RealPingEvent.Result(guid, result))
                    }
                } catch (_: Throwable) {
                    // ignore
                } finally {
                    val count = totalCount.decrementAndGet()
                    val left = runningCount.decrementAndGet()
                    if (scope.isActive && progressThrottle.tryReport(System.nanoTime())) {
                        onEvent(RealPingEvent.Progress("$left / $count"))
                    }
                }
            }
        }

        scope.launch {
            try {
                joinAll(*jobs.toTypedArray())
                if (isActive) {
                    onEvent(RealPingEvent.Finish("0"))
                }
            } finally {
                job.complete()
            }
        }
    }

    fun cancel() {
        job.cancel()
    }

    private fun close() {
        try {
            dispatcher.close()
        } catch (_: Throwable) {
            // ignore
        }
    }

    private suspend fun startRealPing(guid: String): Long {
        val retFailure = -1L

        val config = MmkvManager.decodeServerConfig(guid) ?: return retFailure
        if (!config.configType.isComplexType()
            && config.configType != EConfigType.HYSTERIA2
            && config.configType != EConfigType.WIREGUARD
            && config.alpn?.startsWith("h3") != true
            && config.server.isNotNullEmpty()
            && config.serverPort?.toIntOrNull() != null
        ) {
            val url = config.server.orEmpty()
            val port = config.serverPort.orEmpty().toInt()
            val tcpTime = SpeedtestManager.socketConnectTime(url, port, 1000)
            if (tcpTime <= -1L) {
                return retFailure
            }
        }

        val configResult = CoreConfigManager.getV2rayConfig4Speedtest(context, guid)
        if (!configResult.status) {
            return retFailure
        }
        return RealPingExecutionLimiter.run(config.configType) {
            CoreNativeManager.measureOutboundDelay(configResult.content, SettingsManager.getDelayTestUrl())
        }
    }

    private fun startTcping(guid: String): Long {
        val retFailure = -1L

        val config = MmkvManager.decodeServerConfig(guid) ?: return retFailure
        if (!config.configType.isComplexType()
            && config.configType != EConfigType.HYSTERIA2
            && config.configType != EConfigType.WIREGUARD
            && config.alpn?.split(',')?.all { it.trim().startsWith("h3") } != true
            && config.server.isNotNullEmpty()
            && config.serverPort?.toIntOrNull() != null
        ) {
            val url = config.server.orEmpty()
            val port = config.serverPort.orEmpty().toInt()
            val tcpTime = SpeedtestManager.socketConnectTime(url, port, 1000)

            return tcpTime
        }

        return retFailure
    }

    private companion object {
        const val PROGRESS_INTERVAL_NANOS = 300_000_000L

        fun newExecutor(context: Context, servers: Int, onlyTcp: Boolean): ExecutorService {
            val isLowRam = context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
            val threads = testConcurrency(servers, Runtime.getRuntime().availableProcessors(), isLowRam, onlyTcp)
            return Executors.newFixedThreadPool(threads)
        }
    }
}

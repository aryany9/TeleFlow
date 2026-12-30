package io.teleflow.monitoring

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import io.teleflow.automation.engine.AutomationEngine
import io.teleflow.automation.engine.AutomationRepository
import io.teleflow.core.common.AppDispatchers
import io.teleflow.core.models.MonitoringState
import io.teleflow.core.models.RuntimeIsolationStatus
import io.teleflow.core.models.TelegramAuthState
import io.teleflow.core.models.TelegramConnectionState
import io.teleflow.telegram.TelegramGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Runtime registry allowing [MonitoringForegroundService] to bind to the app's DI graph
 * without introducing circular module dependencies or reflection.
 */
object MonitoringRuntimeHost {
    @Volatile
    var dependencies: MonitoringDependencies? = null
}

data class MonitoringDependencies(
    val telegramGateway: TelegramGateway,
    val automationRepository: AutomationRepository,
    val automationEngine: AutomationEngine,
    val notificationManager: TeleFlowNotificationManager,
    val eventRouter: EventRouter,
    val dispatchers: AppDispatchers,
    val isolationStatusProvider: () -> RuntimeIsolationStatus,
    val onServiceRunningChanged: (Boolean) -> Unit
)

/**
 * Single shared foreground service for all enabled TeleFlow automations.
 *
 * Lifecycle rules:
 * - Started only after explicit user action (Start / Start All).
 * - Exposes a Stop All action right inside the persistent notification.
 * - Stops itself automatically when zero automations remain running.
 * - Does NOT restart on device reboot in V1.
 */
class MonitoringForegroundService : Service() {

    private var serviceScope: CoroutineScope? = null
    private var observerJob: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val deps = MonitoringRuntimeHost.dependencies
        if (deps == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_STOP_ALL) {
            val scope = serviceScope ?: CoroutineScope(SupervisorJob() + deps.dispatchers.io)
            scope.launch {
                deps.automationRepository.stopAll()
                stopMonitoring(deps)
            }
            return START_NOT_STICKY
        }

        val initialNotification = deps.notificationManager.buildMonitoringNotification(
            activeCount = 1,
            connectionSummary = "Starting…",
            stopIntent = buildStopIntent(this),
            openAppIntent = deps.notificationManager.buildOpenAppIntent()
        )
        startForegroundCompat(initialNotification)

        deps.eventRouter.start()
        deps.onServiceRunningChanged(true)

        if (observerJob == null) {
            val scope = CoroutineScope(SupervisorJob() + deps.dispatchers.io).also { serviceScope = it }
            observerJob = scope.launch {
                combine(
                    deps.automationRepository.automations,
                    deps.telegramGateway.connectionState,
                    deps.telegramGateway.authState
                ) { automations, connState, authState ->
                    Triple(automations.count { it.isEnabled }, connState, authState)
                }.collect { (activeCount, connState, authState) ->
                    if (activeCount == 0 || authState is TelegramAuthState.Closed || authState is TelegramAuthState.LoggingOut) {
                        stopMonitoring(deps)
                        return@collect
                    }
                    val connText = when (connState) {
                        TelegramConnectionState.READY -> "Connected"
                        TelegramConnectionState.CONNECTING -> "Connecting…"
                        TelegramConnectionState.CONNECTING_TO_PROXY -> "Connecting to proxy…"
                        TelegramConnectionState.UPDATING -> "Syncing updates…"
                        TelegramConnectionState.DISCONNECTED -> "Waiting for network"
                    }
                    val updated = deps.notificationManager.buildMonitoringNotification(
                        activeCount = activeCount,
                        connectionSummary = connText,
                        stopIntent = buildStopIntent(this@MonitoringForegroundService),
                        openAppIntent = deps.notificationManager.buildOpenAppIntent()
                    )
                    val nm = getSystemService(android.app.NotificationManager::class.java)
                    nm?.notify(TeleFlowNotificationManager.MONITORING_NOTIFICATION_ID, updated)
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun startForegroundCompat(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                TeleFlowNotificationManager.MONITORING_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(
                TeleFlowNotificationManager.MONITORING_NOTIFICATION_ID,
                notification
            )
        }
    }

    private fun stopMonitoring(deps: MonitoringDependencies) {
        deps.eventRouter.stop()
        deps.onServiceRunningChanged(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        observerJob?.cancel()
        observerJob = null
        serviceScope?.cancel()
        serviceScope = null
        MonitoringRuntimeHost.dependencies?.let { deps ->
            deps.eventRouter.stop()
            deps.onServiceRunningChanged(false)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "io.teleflow.monitoring.ACTION_START"
        const val ACTION_STOP_ALL = "io.teleflow.monitoring.ACTION_STOP_ALL"

        fun start(context: Context) {
            val intent = Intent(context, MonitoringForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, MonitoringForegroundService::class.java).apply {
                action = ACTION_STOP_ALL
            }
            runCatching { context.startService(intent) }
                .onFailure { context.stopService(Intent(context, MonitoringForegroundService::class.java)) }
        }

        private fun buildStopIntent(context: Context): PendingIntent {
            val intent = Intent(context, MonitoringForegroundService::class.java).apply {
                action = ACTION_STOP_ALL
            }
            return PendingIntent.getService(
                context,
                1,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}

/**
 * UI-facing controller reflecting honest live monitoring status.
 */
class MonitoringController(
    private val context: Context
) {
    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
    }

    fun startForegroundMonitoring() {
        MonitoringForegroundService.start(context)
    }

    fun stopForegroundMonitoring() {
        MonitoringForegroundService.stop(context)
    }

    fun buildMonitoringState(
        activeAutomationCount: Int,
        queuedEventCount: Int,
        droppedEventCount: Long,
        processedEventCount: Long,
        lastEventAtMs: Long?,
        connectionState: TelegramConnectionState,
        isolationStatus: RuntimeIsolationStatus,
        lastError: String?
    ): MonitoringState = MonitoringState(
        isServiceRunning = _isServiceRunning.value,
        activeAutomationCount = activeAutomationCount,
        queuedEventCount = queuedEventCount,
        droppedEventCount = droppedEventCount,
        processedEventCount = processedEventCount,
        lastEventAtMs = lastEventAtMs,
        connectionState = connectionState,
        isolationStatus = isolationStatus,
        lastError = lastError
    )
}

package io.teleflow.monitoring

import io.teleflow.automation.engine.AutomationEngine
import io.teleflow.automation.engine.AutomationRepository
import io.teleflow.core.common.AppDispatchers
import io.teleflow.core.models.ChannelMessage
import io.teleflow.telegram.TelegramGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Connects live TDLib channel message updates to [AutomationEngine] without polling.
 */
class EventRouter(
    private val telegramGateway: TelegramGateway,
    private val automationRepository: AutomationRepository,
    private val automationEngine: AutomationEngine,
    dispatchers: AppDispatchers
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private var collectorJob: Job? = null

    val isRunning: Boolean
        get() = collectorJob?.isActive == true

    @Synchronized
    fun start() {
        if (collectorJob?.isActive == true) return
        automationEngine.start()
        collectorJob = scope.launch {
            telegramGateway.incomingMessages.collect { message ->
                routeMessage(message)
            }
        }
    }

    @Synchronized
    fun stop() {
        collectorJob?.cancel()
        collectorJob = null
        automationEngine.stop()
    }

    suspend fun routeMessage(message: ChannelMessage): Int {
        val running = automationRepository.getRunning()
        if (running.isEmpty()) return 0
        return automationEngine.dispatch(message, running)
    }
}

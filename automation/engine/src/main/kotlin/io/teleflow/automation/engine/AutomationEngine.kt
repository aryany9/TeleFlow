package io.teleflow.automation.engine

import io.teleflow.automation.sdk.HostSdkActionSink
import io.teleflow.automation.sdk.HostSdkActionValidator
import io.teleflow.automation.sdk.SandboxExecutor
import io.teleflow.automation.sdk.ScriptExecutionRequest
import io.teleflow.automation.sdk.SdkActionResult
import io.teleflow.automation.sdk.SdkEventPayload
import io.teleflow.core.common.AppDispatchers
import io.teleflow.core.common.Clock
import io.teleflow.core.common.TeleFlowConstants
import io.teleflow.core.database.TeleFlowLocalRepository
import io.teleflow.core.models.Automation
import io.teleflow.core.models.AutomationExecution
import io.teleflow.core.models.ChannelMessage
import io.teleflow.core.models.SavedMatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EngineMetrics(
    val queuedCount: Int = 0,
    val droppedCount: Long = 0,
    val processedCount: Long = 0,
    val lastEventAtMs: Long? = null,
    val lastError: String? = null
)

data class PendingExecutionItem(
    val automation: Automation,
    val message: ChannelMessage,
    val eventKey: String
)

/**
 * Orchestrates bounded, deduplicated, non-blocking execution of matching automations.
 *
 * Delivery semantics (at-most-once per persisted event key):
 * - Before enqueueing, each `(accountUserId, chatId, messageId, automationId)` key is atomically
 *   claimed in Room's `processed_events` table.
 * - If the bounded queue is full, the event is explicitly dropped and counted rather than blocking
 *   TDLib's native update thread or consuming unbounded memory.
 * - Ordering is preserved FIFO within the single sequential execution worker.
 */
class AutomationEngine(
    private val localRepository: TeleFlowLocalRepository,
    private val sandboxExecutor: SandboxExecutor,
    private val notificationCallback: suspend (automationId: String, automationName: String, title: String, message: String) -> SdkActionResult,
    private val dispatchers: AppDispatchers,
    private val clock: Clock,
    private val maxQueueSize: Int = TeleFlowConstants.DEFAULT_MAX_QUEUE_SIZE,
    private val scriptTimeoutProvider: () -> Long = { TeleFlowConstants.DEFAULT_SCRIPT_TIMEOUT_MS }
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private var queue = Channel<PendingExecutionItem>(capacity = maxQueueSize)
    private var workerJob: Job? = null

    private val _metrics = MutableStateFlow(EngineMetrics())
    val metrics: StateFlow<EngineMetrics> = _metrics.asStateFlow()

    @Synchronized
    fun start() {
        if (workerJob?.isActive == true) return
        queue = Channel(capacity = maxQueueSize)
        workerJob = scope.launch {
            for (item in queue) {
                _metrics.update { it.copy(queuedCount = (it.queuedCount - 1).coerceAtLeast(0)) }
                executeItem(item)
            }
        }
    }

    @Synchronized
    fun stop() {
        workerJob?.cancel()
        workerJob = null
        queue.close()
        _metrics.update { it.copy(queuedCount = 0) }
    }

    /**
     * Evaluates channel selection and deduplication, then attempts a non-blocking enqueue
     * for every matching enabled automation.
     */
    suspend fun dispatch(message: ChannelMessage, runningAutomations: List<Automation>): Int {
        if (workerJob?.isActive != true) return 0
        var enqueued = 0
        val nowMs = clock.nowMs()

        for (automation in runningAutomations) {
            if (!automation.isEnabled) continue
            if (!automation.matchesChannel(message.chatId)) continue

            val eventKey = message.eventKeyFor(automation.id)
            val claimed = localRepository.tryClaimEvent(
                eventKey = eventKey,
                accountUserId = message.accountUserId,
                chatId = message.chatId,
                messageId = message.messageId,
                automationId = automation.id,
                processedAtMs = nowMs
            )
            if (!claimed) continue

            val offered = queue.trySend(PendingExecutionItem(automation, message, eventKey))
            if (offered.isSuccess) {
                enqueued++
                _metrics.update {
                    it.copy(
                        queuedCount = it.queuedCount + 1,
                        lastEventAtMs = nowMs
                    )
                }
            } else {
                // Bounded queue full: explicitly track drop without blocking TDLib.
                localRepository.incrementDroppedEvents(automation.id, nowMs)
                _metrics.update {
                    it.copy(
                        droppedCount = it.droppedCount + 1,
                        lastError = "Event queue full ($maxQueueSize); dropped event for '${automation.name}'."
                    )
                }
            }
        }
        return enqueued
    }

    private suspend fun executeItem(item: PendingExecutionItem) {
        val startedAtMs = clock.nowMs()
        val sink = object : HostSdkActionSink {
            override suspend fun onNotify(
                automationId: String,
                automationName: String,
                title: String,
                message: String
            ): SdkActionResult = notificationCallback(automationId, automationName, title, message)

            override suspend fun onSaveMatch(
                automationId: String,
                automationName: String,
                sourceMessage: ChannelMessage,
                note: String?,
                tags: List<String>
            ): SdkActionResult {
                localRepository.saveMatch(
                    SavedMatch(
                        automationId = automationId,
                        automationName = automationName,
                        accountUserId = sourceMessage.accountUserId,
                        chatId = sourceMessage.chatId,
                        channelTitle = sourceMessage.channelTitle,
                        channelUsername = sourceMessage.channelUsername,
                        messageId = sourceMessage.messageId,
                        messageText = sourceMessage.text,
                        messageTimestampEpochSeconds = sourceMessage.timestampEpochSeconds,
                        messageLink = sourceMessage.messageLink,
                        note = note,
                        tags = tags,
                        savedAtMs = clock.nowMs()
                    )
                )
                return SdkActionResult(true)
            }
        }

        val validator = HostSdkActionValidator(
            automationId = item.automation.id,
            automationName = item.automation.name,
            sourceMessage = item.message,
            grantedPermissions = item.automation.grantedPermissions,
            sink = sink
        )

        val request = ScriptExecutionRequest(
            automationId = item.automation.id,
            automationName = item.automation.name,
            script = item.automation.script,
            event = SdkEventPayload.fromChannelMessage(item.message),
            grantedPermissions = item.automation.grantedPermissions,
            timeoutMs = scriptTimeoutProvider()
        )

        val outcome = sandboxExecutor.execute(request, validator)
        val execution = AutomationExecution(
            automationId = item.automation.id,
            automationName = item.automation.name,
            chatId = item.message.chatId,
            channelTitle = item.message.channelTitle,
            messageId = item.message.messageId,
            eventKey = item.eventKey,
            startedAtMs = startedAtMs,
            durationMs = outcome.durationMs,
            succeeded = outcome.succeeded,
            timedOut = outcome.timedOut,
            notificationsSent = outcome.notificationsSent,
            matchesSaved = outcome.matchesSaved,
            scriptLogs = outcome.scriptLogs,
            errorSummary = outcome.errorSummary
        )
        localRepository.recordExecution(execution)

        _metrics.update {
            it.copy(
                processedCount = it.processedCount + 1,
                lastEventAtMs = startedAtMs + outcome.durationMs,
                lastError = if (!outcome.succeeded) outcome.errorSummary else it.lastError
            )
        }
    }
}

package io.teleflow.automation.sdk

import io.teleflow.core.common.RedactionUtils
import io.teleflow.core.common.TeleFlowConstants
import io.teleflow.core.models.ChannelMessage
import io.teleflow.core.models.LogLevel
import io.teleflow.core.models.RuntimeIsolationStatus
import io.teleflow.core.models.SdkPermission

/**
 * Sanitized event payload sent across the Binder IPC boundary to the isolated Python runtime.
 */
data class SdkEventPayload(
    val text: String,
    val chatId: Long,
    val channelTitle: String,
    val channelUsername: String?,
    val messageId: Long,
    val timestampEpochSeconds: Long,
    val messageLink: String?,
    val contentType: String
) {
    companion object {
        fun fromChannelMessage(msg: ChannelMessage): SdkEventPayload = SdkEventPayload(
            text = msg.text,
            chatId = msg.chatId,
            channelTitle = msg.channelTitle,
            channelUsername = msg.channelUsername,
            messageId = msg.messageId,
            timestampEpochSeconds = msg.timestampEpochSeconds,
            messageLink = msg.messageLink,
            contentType = msg.contentType.wireValue
        )
    }
}

data class SdkActionResult(
    val accepted: Boolean,
    val error: String? = null
)

data class ScriptExecutionRequest(
    val automationId: String,
    val automationName: String,
    val script: String,
    val event: SdkEventPayload,
    val grantedPermissions: Set<SdkPermission>,
    val timeoutMs: Long = TeleFlowConstants.DEFAULT_SCRIPT_TIMEOUT_MS
)

data class ScriptExecutionOutcome(
    val succeeded: Boolean,
    val timedOut: Boolean = false,
    val durationMs: Long,
    val notificationsSent: Int = 0,
    val matchesSaved: Int = 0,
    val scriptLogs: List<String> = emptyList(),
    val errorSummary: String? = null,
    val isolationStatus: RuntimeIsolationStatus = RuntimeIsolationStatus.RUNTIME_NOT_INITIALIZED
)

/**
 * Host-side sink invoked only AFTER [HostSdkActionValidator] verifies permissions, bounds, and rate limits.
 */
interface HostSdkActionSink {
    suspend fun onNotify(automationId: String, automationName: String, title: String, message: String): SdkActionResult
    suspend fun onSaveMatch(
        automationId: String,
        automationName: String,
        sourceMessage: ChannelMessage,
        note: String?,
        tags: List<String>
    ): SdkActionResult
}

/**
 * Enforces every capability request arriving from the isolated Python runtime on the host side.
 * Never trusts the Python process to enforce its own permissions.
 */
class HostSdkActionValidator(
    private val automationId: String,
    private val automationName: String,
    private val sourceMessage: ChannelMessage,
    private val grantedPermissions: Set<SdkPermission>,
    private val sink: HostSdkActionSink,
    private val maxNotificationsPerExecution: Int = 3,
    private val maxSavesPerExecution: Int = 3,
    private val maxLogsPerExecution: Int = TeleFlowConstants.DEFAULT_MAX_LOGS_PER_EXECUTION
) {
    private val lock = Any()
    private val collectedLogs = mutableListOf<String>()
    var notificationsSent: Int = 0
        private set
    var matchesSaved: Int = 0
        private set

    fun getLogs(): List<String> = synchronized(lock) { collectedLogs.toList() }

    suspend fun handleNotify(rawTitle: String, rawMessage: String): SdkActionResult {
        if (SdkPermission.NOTIFY !in grantedPermissions) {
            return SdkActionResult(false, "Permission denied: automation lacks 'notify' capability.")
        }
        synchronized(lock) {
            if (notificationsSent >= maxNotificationsPerExecution) {
                return SdkActionResult(false, "Rate limit exceeded: max $maxNotificationsPerExecution notifications per event.")
            }
        }
        val title = RedactionUtils.sanitizeSingleLine(rawTitle, TeleFlowConstants.DEFAULT_MAX_NOTIFICATION_TITLE_LEN)
            .ifBlank { automationName }
        val message = rawMessage.trim().take(TeleFlowConstants.DEFAULT_MAX_NOTIFICATION_BODY_LEN)
        if (message.isBlank()) {
            return SdkActionResult(false, "Notification message cannot be empty.")
        }
        val result = sink.onNotify(automationId, automationName, title, message)
        if (result.accepted) {
            synchronized(lock) { notificationsSent++ }
        }
        return result
    }

    suspend fun handleSaveMatch(rawNote: String?, rawTags: List<String>): SdkActionResult {
        if (SdkPermission.SAVE_MATCH !in grantedPermissions) {
            return SdkActionResult(false, "Permission denied: automation lacks 'save_match' capability.")
        }
        synchronized(lock) {
            if (matchesSaved >= maxSavesPerExecution) {
                return SdkActionResult(false, "Rate limit exceeded: max $maxSavesPerExecution saved matches per event.")
            }
        }
        val note = rawNote?.trim()?.take(TeleFlowConstants.DEFAULT_MAX_NOTE_LEN)?.takeIf { it.isNotEmpty() }
        val tags = rawTags
            .map { RedactionUtils.sanitizeSingleLine(it, TeleFlowConstants.DEFAULT_MAX_TAG_LEN) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(TeleFlowConstants.DEFAULT_MAX_TAGS)
        val result = sink.onSaveMatch(automationId, automationName, sourceMessage, note, tags)
        if (result.accepted) {
            synchronized(lock) { matchesSaved++ }
        }
        return result
    }

    fun handleLog(rawMessage: String, rawLevel: String): SdkActionResult {
        if (SdkPermission.LOG !in grantedPermissions) {
            return SdkActionResult(false, "Permission denied: automation lacks 'log' capability.")
        }
        val level = runCatching { LogLevel.valueOf(rawLevel.uppercase()) }.getOrDefault(LogLevel.INFO)
        val sanitized = RedactionUtils.redactForLog(rawMessage, maxLength = 300)
        synchronized(lock) {
            if (collectedLogs.size >= maxLogsPerExecution) {
                return SdkActionResult(false, "Log limit exceeded: max $maxLogsPerExecution entries per event.")
            }
            collectedLogs.add("[${level.name}] $sanitized")
        }
        return SdkActionResult(true)
    }
}

interface SandboxExecutor {
    suspend fun execute(
        request: ScriptExecutionRequest,
        validator: HostSdkActionValidator
    ): ScriptExecutionOutcome

    suspend fun validateScript(script: String): io.teleflow.core.models.ScriptValidationResult

    fun getIsolationStatus(): RuntimeIsolationStatus
}

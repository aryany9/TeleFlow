package io.teleflow.core.models

/**
 * Domain models for automations, SDK permissions, execution logs, and saved matches.
 */
enum class ChannelSelectionMode {
    ALL_SUBSCRIBED,
    SELECTED_CHANNELS
}

enum class TriggerType(val handlerName: String) {
    ON_MESSAGE("on_message")
}

enum class SdkPermission(
    val id: String,
    val displayName: String,
    val description: String,
    val implementedInV1: Boolean
) {
    NOTIFY(
        id = "notify",
        displayName = "Send Notifications",
        description = "Allows the script to post local Android notifications via app.notify().",
        implementedInV1 = true
    ),
    SAVE_MATCH(
        id = "save_match",
        displayName = "Save Matches Locally",
        description = "Allows the script to store matching message records in the local database via app.save_match().",
        implementedInV1 = true
    ),
    LOG(
        id = "log",
        displayName = "Write Execution Logs",
        description = "Allows the script to append non-sensitive log entries via app.log().",
        implementedInV1 = true
    );

    companion object {
        val defaultV1Set: Set<SdkPermission> = setOf(NOTIFY, SAVE_MATCH, LOG)

        fun fromId(id: String): SdkPermission? = entries.firstOrNull { it.id == id }
    }
}

enum class AutomationStatus {
    STOPPED,
    RUNNING,
    PAUSED,
    ERROR
}

data class AutomationStats(
    val totalExecutions: Long = 0,
    val successCount: Long = 0,
    val failureCount: Long = 0,
    val matchCount: Long = 0,
    val droppedEventCount: Long = 0,
    val lastExecutedAtMs: Long? = null,
    val lastErrorSummary: String? = null
)

data class Automation(
    val id: String,
    val name: String,
    val description: String = "",
    val script: String,
    val sdkVersion: String = "1.0",
    val channelSelectionMode: ChannelSelectionMode = ChannelSelectionMode.ALL_SUBSCRIBED,
    val selectedChannelIds: Set<Long> = emptySet(),
    val triggerType: TriggerType = TriggerType.ON_MESSAGE,
    val grantedPermissions: Set<SdkPermission> = SdkPermission.defaultV1Set,
    val status: AutomationStatus = AutomationStatus.STOPPED,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val stats: AutomationStats = AutomationStats()
) {
    val isEnabled: Boolean
        get() = status == AutomationStatus.RUNNING

    fun matchesChannel(chatId: Long): Boolean = when (channelSelectionMode) {
        ChannelSelectionMode.ALL_SUBSCRIBED -> true
        ChannelSelectionMode.SELECTED_CHANNELS -> chatId in selectedChannelIds
    }
}

enum class LogLevel {
    DEBUG,
    INFO,
    WARN,
    ERROR
}

/**
 * Execution audit entry. By design, full Telegram message content is NOT stored here by default.
 */
data class AutomationExecution(
    val id: Long = 0,
    val automationId: String,
    val automationName: String,
    val chatId: Long,
    val channelTitle: String,
    val messageId: Long,
    val eventKey: String,
    val startedAtMs: Long,
    val durationMs: Long,
    val succeeded: Boolean,
    val timedOut: Boolean = false,
    val notificationsSent: Int = 0,
    val matchesSaved: Int = 0,
    val scriptLogs: List<String> = emptyList(),
    val errorSummary: String? = null
)

/**
 * Explicitly saved matching message created only when a script calls app.save_match()
 * and holds [SdkPermission.SAVE_MATCH].
 */
data class SavedMatch(
    val id: Long = 0,
    val automationId: String,
    val automationName: String,
    val accountUserId: Long,
    val chatId: Long,
    val channelTitle: String,
    val channelUsername: String? = null,
    val messageId: Long,
    val messageText: String,
    val messageTimestampEpochSeconds: Long,
    val messageLink: String? = null,
    val note: String? = null,
    val tags: List<String> = emptyList(),
    val savedAtMs: Long = System.currentTimeMillis()
)

data class ScriptValidationIssue(
    val line: Int? = null,
    val message: String,
    val severity: Severity = Severity.ERROR
) {
    enum class Severity { ERROR, WARNING }
}

data class ScriptValidationResult(
    val isValid: Boolean,
    val issues: List<ScriptValidationIssue> = emptyList(),
    val detectedImports: List<String> = emptyList(),
    val sdkVersion: String = "1.0"
) {
    val errors: List<ScriptValidationIssue>
        get() = issues.filter { it.severity == ScriptValidationIssue.Severity.ERROR }
    val warnings: List<ScriptValidationIssue>
        get() = issues.filter { it.severity == ScriptValidationIssue.Severity.WARNING }
}

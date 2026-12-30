package io.teleflow.core.database

import io.teleflow.core.models.Automation
import io.teleflow.core.models.AutomationExecution
import io.teleflow.core.models.AutomationStats
import io.teleflow.core.models.AutomationStatus
import io.teleflow.core.models.ChannelSelectionMode
import io.teleflow.core.models.SavedMatch
import io.teleflow.core.models.SdkPermission
import io.teleflow.core.models.TelegramAccount
import io.teleflow.core.models.TelegramChannel
import io.teleflow.core.models.TriggerType
import org.json.JSONArray

object DatabaseMappers {
    fun TelegramAccountEntity.toDomain(): TelegramAccount = TelegramAccount(
        userId = userId,
        phoneNumberMasked = phoneNumberMasked,
        firstName = firstName,
        lastName = lastName,
        username = username,
        isActive = isActive,
        lastAuthenticatedAtMs = lastAuthenticatedAtMs
    )

    fun TelegramAccount.toEntity(): TelegramAccountEntity = TelegramAccountEntity(
        userId = userId,
        phoneNumberMasked = phoneNumberMasked,
        firstName = firstName,
        lastName = lastName,
        username = username,
        isActive = isActive,
        lastAuthenticatedAtMs = lastAuthenticatedAtMs
    )

    fun TelegramChannelEntity.toDomain(): TelegramChannel = TelegramChannel(
        chatId = chatId,
        title = title,
        username = username,
        isPrivate = isPrivate,
        memberCount = memberCount,
        lastSyncedAtMs = lastSyncedAtMs
    )

    fun TelegramChannel.toEntity(): TelegramChannelEntity = TelegramChannelEntity(
        chatId = chatId,
        title = title,
        username = username,
        isPrivate = isPrivate,
        memberCount = memberCount,
        lastSyncedAtMs = lastSyncedAtMs
    )

    fun AutomationEntity.toDomain(selectedChannelIds: Set<Long>): Automation = Automation(
        id = id,
        name = name,
        description = description,
        script = script,
        sdkVersion = sdkVersion,
        channelSelectionMode = runCatching { ChannelSelectionMode.valueOf(channelSelectionMode) }
            .getOrDefault(ChannelSelectionMode.ALL_SUBSCRIBED),
        selectedChannelIds = selectedChannelIds,
        triggerType = runCatching { TriggerType.valueOf(triggerType) }
            .getOrDefault(TriggerType.ON_MESSAGE),
        grantedPermissions = grantedPermissionsCsv
            .split(",")
            .mapNotNull { SdkPermission.fromId(it.trim()) }
            .toSet(),
        status = runCatching { AutomationStatus.valueOf(status) }
            .getOrDefault(AutomationStatus.STOPPED),
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
        stats = AutomationStats(
            totalExecutions = totalExecutions,
            successCount = successCount,
            failureCount = failureCount,
            matchCount = matchCount,
            droppedEventCount = droppedEventCount,
            lastExecutedAtMs = lastExecutedAtMs,
            lastErrorSummary = lastErrorSummary
        )
    )

    fun Automation.toEntity(): AutomationEntity = AutomationEntity(
        id = id,
        name = name,
        description = description,
        script = script,
        sdkVersion = sdkVersion,
        channelSelectionMode = channelSelectionMode.name,
        triggerType = triggerType.name,
        grantedPermissionsCsv = grantedPermissions.joinToString(",") { it.id },
        status = status.name,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
        totalExecutions = stats.totalExecutions,
        successCount = stats.successCount,
        failureCount = stats.failureCount,
        matchCount = stats.matchCount,
        droppedEventCount = stats.droppedEventCount,
        lastExecutedAtMs = stats.lastExecutedAtMs,
        lastErrorSummary = stats.lastErrorSummary
    )

    fun AutomationExecutionEntity.toDomain(): AutomationExecution = AutomationExecution(
        id = id,
        automationId = automationId,
        automationName = automationName,
        chatId = chatId,
        channelTitle = channelTitle,
        messageId = messageId,
        eventKey = eventKey,
        startedAtMs = startedAtMs,
        durationMs = durationMs,
        succeeded = succeeded,
        timedOut = timedOut,
        notificationsSent = notificationsSent,
        matchesSaved = matchesSaved,
        scriptLogs = decodeStringList(scriptLogsJson),
        errorSummary = errorSummary
    )

    fun AutomationExecution.toEntity(): AutomationExecutionEntity = AutomationExecutionEntity(
        id = id,
        automationId = automationId,
        automationName = automationName,
        chatId = chatId,
        channelTitle = channelTitle,
        messageId = messageId,
        eventKey = eventKey,
        startedAtMs = startedAtMs,
        durationMs = durationMs,
        succeeded = succeeded,
        timedOut = timedOut,
        notificationsSent = notificationsSent,
        matchesSaved = matchesSaved,
        scriptLogsJson = encodeStringList(scriptLogs),
        errorSummary = errorSummary
    )

    fun SavedMatchEntity.toDomain(): SavedMatch = SavedMatch(
        id = id,
        automationId = automationId,
        automationName = automationName,
        accountUserId = accountUserId,
        chatId = chatId,
        channelTitle = channelTitle,
        channelUsername = channelUsername,
        messageId = messageId,
        messageText = messageText,
        messageTimestampEpochSeconds = messageTimestampEpochSeconds,
        messageLink = messageLink,
        note = note,
        tags = decodeStringList(tagsJson),
        savedAtMs = savedAtMs
    )

    fun SavedMatch.toEntity(): SavedMatchEntity = SavedMatchEntity(
        id = id,
        automationId = automationId,
        automationName = automationName,
        accountUserId = accountUserId,
        chatId = chatId,
        channelTitle = channelTitle,
        channelUsername = channelUsername,
        messageId = messageId,
        messageText = messageText,
        messageTimestampEpochSeconds = messageTimestampEpochSeconds,
        messageLink = messageLink,
        note = note,
        tagsJson = encodeStringList(tags),
        savedAtMs = savedAtMs
    )

    fun encodeStringList(items: List<String>): String = JSONArray(items).toString()

    fun decodeStringList(raw: String): List<String> = runCatching {
        val arr = JSONArray(raw)
        List(arr.length()) { index -> arr.optString(index) }
    }.getOrDefault(emptyList())
}

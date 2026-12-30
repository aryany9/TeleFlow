package io.teleflow.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "telegram_accounts")
data class TelegramAccountEntity(
    @PrimaryKey val userId: Long,
    val phoneNumberMasked: String,
    val firstName: String,
    val lastName: String,
    val username: String?,
    val isActive: Boolean,
    val lastAuthenticatedAtMs: Long
)

@Entity(tableName = "telegram_channels")
data class TelegramChannelEntity(
    @PrimaryKey val chatId: Long,
    val title: String,
    val username: String?,
    val isPrivate: Boolean,
    val memberCount: Int?,
    val lastSyncedAtMs: Long
)

@Entity(tableName = "automations")
data class AutomationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val script: String,
    val sdkVersion: String,
    val channelSelectionMode: String,
    val triggerType: String,
    val grantedPermissionsCsv: String,
    val status: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val totalExecutions: Long,
    val successCount: Long,
    val failureCount: Long,
    val matchCount: Long,
    val droppedEventCount: Long,
    val lastExecutedAtMs: Long?,
    val lastErrorSummary: String?
)

@Entity(
    tableName = "automation_channels",
    primaryKeys = ["automationId", "chatId"],
    foreignKeys = [
        ForeignKey(
            entity = AutomationEntity::class,
            parentColumns = ["id"],
            childColumns = ["automationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("chatId")]
)
data class AutomationChannelEntity(
    val automationId: String,
    val chatId: Long
)

@Entity(
    tableName = "automation_executions",
    indices = [Index("automationId"), Index("startedAtMs")]
)
data class AutomationExecutionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val automationId: String,
    val automationName: String,
    val chatId: Long,
    val channelTitle: String,
    val messageId: Long,
    val eventKey: String,
    val startedAtMs: Long,
    val durationMs: Long,
    val succeeded: Boolean,
    val timedOut: Boolean,
    val notificationsSent: Int,
    val matchesSaved: Int,
    val scriptLogsJson: String,
    val errorSummary: String?
)

@Entity(
    tableName = "processed_events",
    indices = [Index("processedAtMs")]
)
data class ProcessedEventEntity(
    @PrimaryKey val eventKey: String,
    val accountUserId: Long,
    val chatId: Long,
    val messageId: Long,
    val automationId: String,
    val processedAtMs: Long
)

@Entity(
    tableName = "saved_matches",
    indices = [Index("automationId"), Index("savedAtMs"), Index("chatId")]
)
data class SavedMatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val automationId: String,
    val automationName: String,
    val accountUserId: Long,
    val chatId: Long,
    val channelTitle: String,
    val channelUsername: String?,
    val messageId: Long,
    val messageText: String,
    val messageTimestampEpochSeconds: Long,
    val messageLink: String?,
    val note: String?,
    val tagsJson: String,
    val savedAtMs: Long
)

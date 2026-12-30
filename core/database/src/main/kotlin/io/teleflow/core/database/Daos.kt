package io.teleflow.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TelegramAccountDao {
    @Query("SELECT * FROM telegram_accounts WHERE isActive = 1 LIMIT 1")
    fun observeActiveAccount(): Flow<TelegramAccountEntity?>

    @Query("SELECT * FROM telegram_accounts WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveAccount(): TelegramAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: TelegramAccountEntity)

    @Query("UPDATE telegram_accounts SET isActive = 0")
    suspend fun deactivateAll()

    @Query("DELETE FROM telegram_accounts")
    suspend fun clearAll()
}

@Dao
interface TelegramChannelDao {
    @Query("SELECT * FROM telegram_channels ORDER BY title COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<TelegramChannelEntity>>

    @Query("SELECT * FROM telegram_channels ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAll(): List<TelegramChannelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(channels: List<TelegramChannelEntity>)

    @Query("DELETE FROM telegram_channels WHERE chatId NOT IN (:activeChatIds)")
    suspend fun deleteMissing(activeChatIds: List<Long>)

    @Query("DELETE FROM telegram_channels")
    suspend fun clearAll()
}

@Dao
interface AutomationDao {
    @Query("SELECT * FROM automations ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<AutomationEntity>>

    @Query("SELECT * FROM automations WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<AutomationEntity?>

    @Query("SELECT * FROM automations WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AutomationEntity?

    @Query("SELECT * FROM automations")
    suspend fun getAll(): List<AutomationEntity>

    @Query("SELECT * FROM automations WHERE status = 'RUNNING'")
    suspend fun getRunning(): List<AutomationEntity>

    @Query("SELECT COUNT(*) FROM automations")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AutomationEntity)

    @Query("DELETE FROM automations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM automation_channels")
    fun observeAllChannelLinks(): Flow<List<AutomationChannelEntity>>

    @Query("SELECT chatId FROM automation_channels WHERE automationId = :automationId")
    suspend fun getChannelIds(automationId: String): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannelLinks(links: List<AutomationChannelEntity>)

    @Query("DELETE FROM automation_channels WHERE automationId = :automationId")
    suspend fun deleteChannelLinks(automationId: String)

    @Transaction
    suspend fun replaceAutomationWithChannels(
        entity: AutomationEntity,
        selectedChannelIds: Set<Long>
    ) {
        upsert(entity)
        deleteChannelLinks(entity.id)
        if (selectedChannelIds.isNotEmpty()) {
            insertChannelLinks(selectedChannelIds.map { AutomationChannelEntity(entity.id, it) })
        }
    }

    @Query("UPDATE automations SET status = :status, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, updatedAtMs: Long)

    @Query("UPDATE automations SET status = :status, updatedAtMs = :updatedAtMs WHERE status IN (:fromStatuses)")
    suspend fun bulkUpdateStatus(fromStatuses: List<String>, status: String, updatedAtMs: Long)

    @Query(
        """
        UPDATE automations SET
            totalExecutions = totalExecutions + 1,
            successCount = successCount + CASE WHEN :succeeded THEN 1 ELSE 0 END,
            failureCount = failureCount + CASE WHEN :succeeded THEN 0 ELSE 1 END,
            matchCount = matchCount + :matchesAdded,
            lastExecutedAtMs = :executedAtMs,
            lastErrorSummary = :errorSummary,
            updatedAtMs = :executedAtMs
        WHERE id = :id
        """
    )
    suspend fun recordExecutionStats(
        id: String,
        succeeded: Boolean,
        matchesAdded: Int,
        executedAtMs: Long,
        errorSummary: String?
    )

    @Query("UPDATE automations SET droppedEventCount = droppedEventCount + 1, updatedAtMs = :nowMs WHERE id = :id")
    suspend fun incrementDroppedEvents(id: String, nowMs: Long)
}

@Dao
interface AutomationExecutionDao {
    @Query("SELECT * FROM automation_executions ORDER BY startedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<AutomationExecutionEntity>>

    @Query("SELECT * FROM automation_executions WHERE automationId = :automationId ORDER BY startedAtMs DESC LIMIT :limit")
    fun observeForAutomation(automationId: String, limit: Int = 200): Flow<List<AutomationExecutionEntity>>

    @Insert
    suspend fun insert(entity: AutomationExecutionEntity): Long

    @Query("DELETE FROM automation_executions WHERE id NOT IN (SELECT id FROM automation_executions ORDER BY startedAtMs DESC LIMIT :keepCount)")
    suspend fun trimOld(keepCount: Int)

    @Query("DELETE FROM automation_executions")
    suspend fun clearAll()
}

@Dao
interface ProcessedEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun tryClaim(entity: ProcessedEventEntity): Long

    @Query("SELECT EXISTS(SELECT 1 FROM processed_events WHERE eventKey = :eventKey)")
    suspend fun exists(eventKey: String): Boolean

    @Query("DELETE FROM processed_events WHERE processedAtMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long)

    @Query("DELETE FROM processed_events")
    suspend fun clearAll()
}

@Dao
interface SavedMatchDao {
    @Query("SELECT * FROM saved_matches ORDER BY savedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<SavedMatchEntity>>

    @Query("SELECT COUNT(*) FROM saved_matches")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM saved_matches WHERE automationId = :automationId ORDER BY savedAtMs DESC LIMIT :limit")
    fun observeForAutomation(automationId: String, limit: Int = 200): Flow<List<SavedMatchEntity>>

    @Insert
    suspend fun insert(entity: SavedMatchEntity): Long

    @Query("DELETE FROM saved_matches WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM saved_matches")
    suspend fun clearAll()
}

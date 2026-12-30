package io.teleflow.core.database

import io.teleflow.core.database.DatabaseMappers.toDomain
import io.teleflow.core.database.DatabaseMappers.toEntity
import io.teleflow.core.models.Automation
import io.teleflow.core.models.AutomationExecution
import io.teleflow.core.models.AutomationStatus
import io.teleflow.core.models.SavedMatch
import io.teleflow.core.models.TelegramAccount
import io.teleflow.core.models.TelegramChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Local storage repository unifying Room DAOs behind clean domain model APIs.
 */
class TeleFlowLocalRepository(private val db: TeleFlowDatabase) {

    fun observeActiveAccount(): Flow<TelegramAccount?> =
        db.telegramAccountDao().observeActiveAccount().map { it?.toDomain() }

    suspend fun saveActiveAccount(account: TelegramAccount) {
        db.telegramAccountDao().deactivateAll()
        db.telegramAccountDao().upsert(account.toEntity())
    }

    suspend fun clearAccounts() {
        db.telegramAccountDao().clearAll()
    }

    fun observeChannels(): Flow<List<TelegramChannel>> =
        db.telegramChannelDao().observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getChannels(): List<TelegramChannel> =
        db.telegramChannelDao().getAll().map { it.toDomain() }

    suspend fun replaceChannels(channels: List<TelegramChannel>) {
        val dao = db.telegramChannelDao()
        if (channels.isEmpty()) {
            dao.clearAll()
        } else {
            dao.upsertAll(channels.map { it.toEntity() })
            dao.deleteMissing(channels.map { it.chatId })
        }
    }

    suspend fun clearChannels() {
        db.telegramChannelDao().clearAll()
    }

    fun observeAutomations(): Flow<List<Automation>> = combine(
        db.automationDao().observeAll(),
        db.automationDao().observeAllChannelLinks()
    ) { entities, links ->
        val linksById = links.groupBy({ it.automationId }, { it.chatId })
            .mapValues { (_, ids) -> ids.toSet() }
        entities.map { entity ->
            entity.toDomain(linksById[entity.id].orEmpty())
        }
    }

    suspend fun getAutomations(): List<Automation> {
        val dao = db.automationDao()
        return dao.getAll().map { entity ->
            entity.toDomain(dao.getChannelIds(entity.id).toSet())
        }
    }

    suspend fun getRunningAutomations(): List<Automation> {
        val dao = db.automationDao()
        return dao.getRunning().map { entity ->
            entity.toDomain(dao.getChannelIds(entity.id).toSet())
        }
    }

    suspend fun getAutomationById(id: String): Automation? {
        val dao = db.automationDao()
        val entity = dao.getById(id) ?: return null
        return entity.toDomain(dao.getChannelIds(id).toSet())
    }

    suspend fun automationCount(): Int = db.automationDao().count()

    suspend fun saveAutomation(automation: Automation) {
        db.automationDao().replaceAutomationWithChannels(
            entity = automation.toEntity(),
            selectedChannelIds = automation.selectedChannelIds
        )
    }

    suspend fun deleteAutomation(id: String) {
        db.automationDao().deleteById(id)
    }

    suspend fun updateAutomationStatus(id: String, status: AutomationStatus, nowMs: Long = System.currentTimeMillis()) {
        db.automationDao().updateStatus(id, status.name, nowMs)
    }

    suspend fun startAllAutomations(nowMs: Long = System.currentTimeMillis()) {
        db.automationDao().bulkUpdateStatus(
            fromStatuses = listOf(
                AutomationStatus.STOPPED.name,
                AutomationStatus.PAUSED.name,
                AutomationStatus.ERROR.name
            ),
            status = AutomationStatus.RUNNING.name,
            updatedAtMs = nowMs
        )
    }

    suspend fun stopAllAutomations(nowMs: Long = System.currentTimeMillis()) {
        db.automationDao().bulkUpdateStatus(
            fromStatuses = listOf(
                AutomationStatus.RUNNING.name,
                AutomationStatus.PAUSED.name
            ),
            status = AutomationStatus.STOPPED.name,
            updatedAtMs = nowMs
        )
    }

    suspend fun recordExecution(execution: AutomationExecution, keepCount: Int = 1_000) {
        db.automationExecutionDao().insert(execution.toEntity())
        db.automationExecutionDao().trimOld(keepCount)
        db.automationDao().recordExecutionStats(
            id = execution.automationId,
            succeeded = execution.succeeded,
            matchesAdded = execution.matchesSaved,
            executedAtMs = execution.startedAtMs + execution.durationMs,
            errorSummary = execution.errorSummary
        )
    }

    suspend fun incrementDroppedEvents(automationId: String, nowMs: Long = System.currentTimeMillis()) {
        db.automationDao().incrementDroppedEvents(automationId, nowMs)
    }

    fun observeRecentExecutions(limit: Int = 200): Flow<List<AutomationExecution>> =
        db.automationExecutionDao().observeRecent(limit).map { list -> list.map { it.toDomain() } }

    fun observeExecutionsForAutomation(automationId: String, limit: Int = 200): Flow<List<AutomationExecution>> =
        db.automationExecutionDao().observeForAutomation(automationId, limit)
            .map { list -> list.map { it.toDomain() } }

    suspend fun clearExecutions() {
        db.automationExecutionDao().clearAll()
    }

    /**
     * Atomically claims an event key for idempotent deduplication.
     * Returns true if this caller claimed the key (first time seen), false if already processed.
     */
    suspend fun tryClaimEvent(
        eventKey: String,
        accountUserId: Long,
        chatId: Long,
        messageId: Long,
        automationId: String,
        processedAtMs: Long = System.currentTimeMillis()
    ): Boolean {
        val insertedId = db.processedEventDao().tryClaim(
            ProcessedEventEntity(
                eventKey = eventKey,
                accountUserId = accountUserId,
                chatId = chatId,
                messageId = messageId,
                automationId = automationId,
                processedAtMs = processedAtMs
            )
        )
        return insertedId != -1L
    }

    suspend fun pruneProcessedEvents(olderThanMs: Long) {
        db.processedEventDao().deleteOlderThan(olderThanMs)
    }

    suspend fun saveMatch(match: SavedMatch): Long =
        db.savedMatchDao().insert(match.toEntity())

    fun observeSavedMatches(limit: Int = 200): Flow<List<SavedMatch>> =
        db.savedMatchDao().observeRecent(limit).map { list -> list.map { it.toDomain() } }

    fun observeSavedMatchCount(): Flow<Int> =
        db.savedMatchDao().observeCount()

    suspend fun deleteMatch(id: Long) {
        db.savedMatchDao().deleteById(id)
    }

    suspend fun clearSavedMatches() {
        db.savedMatchDao().clearAll()
    }

    suspend fun clearAllUserData() {
        db.automationExecutionDao().clearAll()
        db.savedMatchDao().clearAll()
        db.processedEventDao().clearAll()
        db.telegramChannelDao().clearAll()
        db.telegramAccountDao().clearAll()
    }
}

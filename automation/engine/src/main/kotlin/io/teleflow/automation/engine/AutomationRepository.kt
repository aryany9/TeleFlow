package io.teleflow.automation.engine

import io.teleflow.core.common.Clock
import io.teleflow.core.common.TeleFlowConstants
import io.teleflow.core.database.TeleFlowLocalRepository
import io.teleflow.core.models.Automation
import io.teleflow.core.models.AutomationStatus
import io.teleflow.core.models.ChannelSelectionMode
import io.teleflow.core.models.SdkPermission
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Manages automation lifecycle, seeding of the default Loot Finder template, duplication,
 * and portable JSON export/import for community sharing.
 */
class AutomationRepository(
    private val localRepository: TeleFlowLocalRepository,
    private val clock: Clock
) {
    val automations = localRepository.observeAutomations()
    val recentExecutions = localRepository.observeRecentExecutions()
    val savedMatches = localRepository.observeSavedMatches()
    val savedMatchCount = localRepository.observeSavedMatchCount()

    suspend fun ensureSeeded() {
        if (localRepository.automationCount() == 0) {
            localRepository.saveAutomation(DefaultTemplates.createLootFinder(clock.nowMs()))
        }
    }

    suspend fun getById(id: String): Automation? = localRepository.getAutomationById(id)

    suspend fun getRunning(): List<Automation> = localRepository.getRunningAutomations()

    suspend fun save(automation: Automation) {
        val now = clock.nowMs()
        val normalized = automation.copy(
            id = automation.id.ifBlank { UUID.randomUUID().toString() },
            name = automation.name.trim(),
            description = automation.description.trim(),
            updatedAtMs = now
        )
        localRepository.saveAutomation(normalized)
    }

    suspend fun duplicate(source: Automation): Automation {
        val now = clock.nowMs()
        val copy = source.copy(
            id = UUID.randomUUID().toString(),
            name = "${source.name} (Copy)",
            status = AutomationStatus.STOPPED,
            createdAtMs = now,
            updatedAtMs = now,
            stats = io.teleflow.core.models.AutomationStats()
        )
        localRepository.saveAutomation(copy)
        return copy
    }

    suspend fun delete(id: String) {
        localRepository.deleteAutomation(id)
    }

    suspend fun setStatus(id: String, status: AutomationStatus) {
        localRepository.updateAutomationStatus(id, status, clock.nowMs())
    }

    suspend fun startAll() {
        localRepository.startAllAutomations(clock.nowMs())
    }

    suspend fun stopAll() {
        localRepository.stopAllAutomations(clock.nowMs())
    }

    fun exportToJson(list: List<Automation>): String {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("name", a.name)
                    put("description", a.description)
                    put("script", a.script)
                    put("sdkVersion", a.sdkVersion)
                    put("channelSelectionMode", a.channelSelectionMode.name)
                    put("selectedChannelIds", JSONArray(a.selectedChannelIds.toList()))
                    put("grantedPermissions", JSONArray(a.grantedPermissions.map { it.id }))
                }
            )
        }
        return JSONObject().apply {
            put("format", "teleflow-automations-v1")
            put("sdkVersion", TeleFlowConstants.PYTHON_SDK_VERSION)
            put("automations", arr)
        }.toString(2)
    }

    suspend fun importFromJson(rawJson: String): Result<Int> = runCatching {
        val root = JSONObject(rawJson)
        val arr = root.getJSONArray("automations")
        var imported = 0
        val now = clock.nowMs()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val mode = runCatching {
                ChannelSelectionMode.valueOf(obj.optString("channelSelectionMode"))
            }.getOrDefault(ChannelSelectionMode.ALL_SUBSCRIBED)
            val channelIdsArr = obj.optJSONArray("selectedChannelIds") ?: JSONArray()
            val channelIds = buildSet {
                for (j in 0 until channelIdsArr.length()) {
                    add(channelIdsArr.getLong(j))
                }
            }
            val permsArr = obj.optJSONArray("grantedPermissions") ?: JSONArray()
            val perms = buildSet {
                for (j in 0 until permsArr.length()) {
                    SdkPermission.fromId(permsArr.optString(j))?.let(::add)
                }
            }.ifEmpty { SdkPermission.defaultV1Set }
            val automation = Automation(
                id = UUID.randomUUID().toString(),
                name = obj.getString("name").trim().ifBlank { "Imported Automation ${i + 1}" },
                description = obj.optString("description", ""),
                script = obj.getString("script"),
                sdkVersion = obj.optString("sdkVersion", TeleFlowConstants.PYTHON_SDK_VERSION),
                channelSelectionMode = mode,
                selectedChannelIds = channelIds,
                grantedPermissions = perms,
                // Always import in STOPPED state so the user reviews & consents before running.
                status = AutomationStatus.STOPPED,
                createdAtMs = now,
                updatedAtMs = now
            )
            localRepository.saveAutomation(automation)
            imported++
        }
        imported
    }
}

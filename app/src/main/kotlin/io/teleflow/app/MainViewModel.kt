package io.teleflow.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.teleflow.core.models.AppSettings
import io.teleflow.core.models.Automation
import io.teleflow.core.models.AutomationExecution
import io.teleflow.core.models.AutomationStatus
import io.teleflow.core.models.MonitoringState
import io.teleflow.core.models.RuntimeIsolationStatus
import io.teleflow.core.models.SavedMatch
import io.teleflow.core.models.ScriptValidationResult
import io.teleflow.core.models.TelegramAuthState
import io.teleflow.core.models.TelegramChannel
import io.teleflow.core.models.TelegramConnectionState
import io.teleflow.core.models.ThemePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(private val container: TeleFlowAppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val authState: StateFlow<TelegramAuthState> = container.telegramGateway.authState
    val connectionState: StateFlow<TelegramConnectionState> = container.telegramGateway.connectionState
    val channels: StateFlow<List<TelegramChannel>> = container.telegramGateway.channels
    val isSyncingChannels: StateFlow<Boolean> = container.telegramGateway.isSyncingChannels

    val automations: StateFlow<List<Automation>> = container.automationRepository.automations
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentExecutions: StateFlow<List<AutomationExecution>> =
        container.automationRepository.recentExecutions
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val savedMatches: StateFlow<List<SavedMatch>> =
        container.automationRepository.savedMatches
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val savedMatchCount: StateFlow<Int> =
        container.automationRepository.savedMatchCount
            .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val _isolationStatus = MutableStateFlow(RuntimeIsolationStatus.RUNTIME_NOT_INITIALIZED)
    val isolationStatus: StateFlow<RuntimeIsolationStatus> = _isolationStatus.asStateFlow()

    private val _isolationDiagnostic = MutableStateFlow(RuntimeIsolationStatus.RUNTIME_NOT_INITIALIZED.detail)
    val isolationDiagnostic: StateFlow<String> = _isolationDiagnostic.asStateFlow()

    private val _uiMessage = MutableStateFlow<String?>(null)
    val uiMessage: StateFlow<String?> = _uiMessage.asStateFlow()

    private val _hasNotificationPermission = MutableStateFlow(
        container.notificationManager.hasNotificationPermission()
    )
    val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

    val monitoringState: StateFlow<MonitoringState> = combine(
        container.monitoringController.isServiceRunning,
        automations,
        container.automationEngine.metrics,
        connectionState,
        _isolationStatus
    ) { running, list, metrics, conn, isolation ->
        container.monitoringController.buildMonitoringState(
            activeAutomationCount = list.count { it.isEnabled },
            queuedEventCount = metrics.queuedCount,
            droppedEventCount = metrics.droppedCount,
            processedEventCount = metrics.processedCount,
            lastEventAtMs = metrics.lastEventAtMs,
            connectionState = conn,
            isolationStatus = isolation,
            lastError = metrics.lastError
        ).copy(isServiceRunning = running)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MonitoringState())

    init {
        viewModelScope.launch {
            val current = container.settingsStore.getCurrent()
            val (apiId, apiHash) = container.resolveEffectiveApiCredentials(
                current.customApiId,
                current.customApiHash
            )
            container.telegramGateway.initialize(apiId, apiHash)
        }
        viewModelScope.launch {
            settings.collect { container.updateCachedTimeout(it.scriptTimeoutMs) }
        }
        probeIsolatedRuntime()
    }

    fun probeIsolatedRuntime() {
        viewModelScope.launch {
            val status = container.sandboxClient.probeRuntime()
            _isolationStatus.value = status
            _isolationDiagnostic.value = container.sandboxClient.getLastDiagnostic()
        }
    }

    fun refreshNotificationPermission() {
        _hasNotificationPermission.value = container.notificationManager.hasNotificationPermission()
    }

    fun clearMessage() {
        _uiMessage.value = null
    }

    fun showMessage(msg: String) {
        _uiMessage.value = msg
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            container.settingsStore.setOnboardingCompleted(true)
        }
    }

    fun saveApiCredentialsAndInit(apiId: Int, apiHash: String) {
        viewModelScope.launch {
            if (apiId <= 0 || apiHash.trim().length < 16) {
                _uiMessage.value = "Enter a valid numeric API ID and API hash from my.telegram.org."
                return@launch
            }
            container.settingsStore.setCustomApiCredentials(apiId, apiHash.trim())
            container.telegramGateway.initialize(apiId, apiHash.trim())
            _uiMessage.value = "API credentials saved locally."
        }
    }

    fun submitPhoneNumber(phone: String) {
        viewModelScope.launch {
            container.telegramGateway.submitPhoneNumber(phone)
                .onFailure { _uiMessage.value = it.message ?: "Failed to submit phone number." }
        }
    }

    fun submitAuthCode(code: String) {
        viewModelScope.launch {
            container.telegramGateway.submitAuthCode(code)
                .onFailure { _uiMessage.value = it.message ?: "Invalid verification code." }
        }
    }

    fun submitPassword(password: String) {
        viewModelScope.launch {
            container.telegramGateway.submitPassword(password)
                .onFailure { _uiMessage.value = it.message ?: "Invalid 2FA password." }
        }
    }

    fun resendCode() {
        viewModelScope.launch {
            container.telegramGateway.resendAuthCode()
                .onSuccess { _uiMessage.value = "Verification code requested again." }
                .onFailure { _uiMessage.value = it.message ?: "Could not resend verification code." }
        }
    }

    fun logout() {
        viewModelScope.launch {
            container.automationRepository.stopAll()
            container.monitoringController.stopForegroundMonitoring()
            container.telegramGateway.logout()
                .onSuccess { _uiMessage.value = "Logged out and cleared local Telegram session." }
                .onFailure { _uiMessage.value = it.message ?: "Logout encountered an error." }
        }
    }

    fun refreshChannels() {
        viewModelScope.launch {
            container.telegramGateway.refreshChannels()
                .onSuccess { _uiMessage.value = "Synced ${it.size} joined channel${if (it.size == 1) "" else "s"}." }
                .onFailure { _uiMessage.value = it.message ?: "Channel sync failed." }
        }
    }

    suspend fun validateScript(script: String): ScriptValidationResult =
        container.sandboxClient.validateScript(script)

    fun saveAutomation(automation: Automation, startAfterSave: Boolean = false) {
        viewModelScope.launch {
            val targetStatus = if (startAfterSave) AutomationStatus.RUNNING else automation.status
            container.automationRepository.save(automation.copy(status = targetStatus))
            if (startAfterSave) {
                ensureMonitoringServiceIfNeeded()
                _uiMessage.value = "Saved and started '${automation.name}'."
            } else {
                _uiMessage.value = "Saved '${automation.name}'."
            }
        }
    }

    fun setAutomationStatus(automation: Automation, newStatus: AutomationStatus) {
        viewModelScope.launch {
            container.automationRepository.setStatus(automation.id, newStatus)
            if (newStatus == AutomationStatus.RUNNING) {
                ensureMonitoringServiceIfNeeded()
            } else {
                stopServiceIfNothingRunning()
            }
        }
    }

    fun duplicateAutomation(automation: Automation) {
        viewModelScope.launch {
            container.automationRepository.duplicate(automation)
            _uiMessage.value = "Duplicated '${automation.name}'."
        }
    }

    fun deleteAutomation(automationId: String) {
        viewModelScope.launch {
            container.automationRepository.delete(automationId)
            stopServiceIfNothingRunning()
            _uiMessage.value = "Automation deleted."
        }
    }

    fun startAllAutomations() {
        viewModelScope.launch {
            if (automations.value.isEmpty()) {
                _uiMessage.value = "Create an automation first."
                return@launch
            }
            container.automationRepository.startAll()
            ensureMonitoringServiceIfNeeded()
            _uiMessage.value = "Monitoring started."
        }
    }

    fun stopAllAutomations() {
        viewModelScope.launch {
            container.automationRepository.stopAll()
            container.monitoringController.stopForegroundMonitoring()
            _uiMessage.value = "All automations stopped."
        }
    }

    private fun ensureMonitoringServiceIfNeeded() {
        if (!container.monitoringController.isServiceRunning.value) {
            container.monitoringController.startForegroundMonitoring()
        }
    }

    private suspend fun stopServiceIfNothingRunning() {
        val stillRunning = container.automationRepository.getRunning()
        if (stillRunning.isEmpty() && container.monitoringController.isServiceRunning.value) {
            container.monitoringController.stopForegroundMonitoring()
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            container.localRepository.clearExecutions()
            _uiMessage.value = "Execution logs cleared."
        }
    }

    fun clearSavedMatches() {
        viewModelScope.launch {
            container.localRepository.clearSavedMatches()
            _uiMessage.value = "Saved matches cleared."
        }
    }

    fun deleteSavedMatch(id: Long) {
        viewModelScope.launch {
            container.localRepository.deleteMatch(id)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setNotificationsEnabled(enabled) }
    }

    fun setScriptTimeoutMs(timeoutMs: Long) {
        viewModelScope.launch { container.settingsStore.setScriptTimeoutMs(timeoutMs) }
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch { container.settingsStore.setThemePreference(preference) }
    }

    fun exportAutomationsJson(): String =
        container.automationRepository.exportToJson(automations.value)

    fun importAutomationsJson(json: String) {
        viewModelScope.launch {
            container.automationRepository.importFromJson(json)
                .onSuccess { count ->
                    _uiMessage.value = "Imported $count automation${if (count == 1) "" else "s"} (stopped for review)."
                }
                .onFailure {
                    _uiMessage.value = "Import failed: ${it.message ?: "invalid JSON"}"
                }
        }
    }

    class Factory(private val container: TeleFlowAppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}

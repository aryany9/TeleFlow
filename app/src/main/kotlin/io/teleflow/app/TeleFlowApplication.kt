package io.teleflow.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TeleFlowApplication : Application() {

    lateinit var container: TeleFlowAppContainer
        private set

    private val appScope by lazy {
        CoroutineScope(SupervisorJob() + container.dispatchers.io)
    }

    override fun onCreate() {
        super.onCreate()
        container = TeleFlowAppContainer(this)
        container.notificationManager.ensureChannels()
        container.registerMonitoringHost()

        // Ensure default Loot Finder template exists (inactive) and reconcile monitoring state.
        // We never auto-start monitoring after process death or reboot in V1.
        appScope.launch {
            container.automationRepository.ensureSeeded()
            val settings = container.settingsStore.getCurrent()
            container.updateCachedTimeout(settings.scriptTimeoutMs)
            // Keep UI honest on cold start: service is not running until user starts it.
            container.monitoringController.setServiceRunning(false)
            // Reset persisted RUNNING states to PAUSED on cold start so UI never pretends
            // monitoring is live when the foreground service has not been started.
            val running = container.automationRepository.getRunning()
            running.forEach { automation ->
                container.automationRepository.setStatus(
                    automation.id,
                    io.teleflow.core.models.AutomationStatus.PAUSED
                )
            }
        }
    }
}

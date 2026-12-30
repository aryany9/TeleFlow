package io.teleflow.app

import android.content.Context
import io.teleflow.automation.engine.AutomationEngine
import io.teleflow.automation.engine.AutomationRepository
import io.teleflow.automation.isolation.SandboxClient
import io.teleflow.core.common.AppDispatchers
import io.teleflow.core.common.Clock
import io.teleflow.core.common.DefaultAppDispatchers
import io.teleflow.core.common.SystemClock
import io.teleflow.core.database.AppSettingsStore
import io.teleflow.core.database.TeleFlowDatabase
import io.teleflow.core.database.TeleFlowLocalRepository
import io.teleflow.core.security.KeystoreKeyManager
import io.teleflow.monitoring.EventRouter
import io.teleflow.monitoring.MonitoringController
import io.teleflow.monitoring.MonitoringDependencies
import io.teleflow.monitoring.MonitoringRuntimeHost
import io.teleflow.monitoring.TeleFlowNotificationManager
import io.teleflow.telegram.TdLibManager
import io.teleflow.telegram.TelegramAuthManager
import io.teleflow.telegram.TelegramChatRepository
import io.teleflow.telegram.TelegramGateway
import io.teleflow.telegram.TelegramUpdateHandler
import kotlinx.coroutines.flow.first

class TeleFlowAppContainer(private val appContext: Context) {

    val dispatchers: AppDispatchers = DefaultAppDispatchers()
    val clock: Clock = SystemClock

    val database: TeleFlowDatabase = TeleFlowDatabase.create(appContext)
    val localRepository: TeleFlowLocalRepository = TeleFlowLocalRepository(database)
    val settingsStore: AppSettingsStore = AppSettingsStore(appContext)
    val keyManager: KeystoreKeyManager = KeystoreKeyManager(appContext)

    val tdLibManager: TdLibManager = TdLibManager(
        context = appContext,
        keyManager = keyManager,
        dispatchers = dispatchers
    )
    val authManager: TelegramAuthManager = TelegramAuthManager(
        tdLibManager = tdLibManager,
        localRepository = localRepository,
        clock = clock
    )
    val chatRepository: TelegramChatRepository = TelegramChatRepository(
        tdLibManager = tdLibManager,
        localRepository = localRepository,
        clock = clock
    )
    val telegramGateway: TelegramGateway = TelegramUpdateHandler(
        tdLibManager = tdLibManager,
        authManager = authManager,
        chatRepository = chatRepository,
        dispatchers = dispatchers
    )

    val sandboxClient: SandboxClient = SandboxClient(
        context = appContext,
        dispatchers = dispatchers
    )
    val notificationManager: TeleFlowNotificationManager = TeleFlowNotificationManager(appContext)
    val monitoringController: MonitoringController = MonitoringController(appContext)

    val automationRepository: AutomationRepository = AutomationRepository(
        localRepository = localRepository,
        clock = clock
    )

    @Volatile
    private var cachedTimeoutMs: Long = 5_000L

    val automationEngine: AutomationEngine = AutomationEngine(
        localRepository = localRepository,
        sandboxExecutor = sandboxClient,
        notificationCallback = { _, automationName, title, message ->
            val currentSettings = settingsStore.settings.first()
            notificationManager.postAutomationAlert(
                automationName = automationName,
                title = title,
                message = message,
                notificationsEnabledInSettings = currentSettings.notificationsEnabled
            )
        },
        dispatchers = dispatchers,
        clock = clock,
        scriptTimeoutProvider = { cachedTimeoutMs }
    )

    val eventRouter: EventRouter = EventRouter(
        telegramGateway = telegramGateway,
        automationRepository = automationRepository,
        automationEngine = automationEngine,
        dispatchers = dispatchers
    )

    fun registerMonitoringHost() {
        MonitoringRuntimeHost.dependencies = MonitoringDependencies(
            telegramGateway = telegramGateway,
            automationRepository = automationRepository,
            automationEngine = automationEngine,
            notificationManager = notificationManager,
            eventRouter = eventRouter,
            dispatchers = dispatchers,
            isolationStatusProvider = { sandboxClient.getIsolationStatus() },
            onServiceRunningChanged = { running -> monitoringController.setServiceRunning(running) }
        )
    }

    fun updateCachedTimeout(timeoutMs: Long) {
        cachedTimeoutMs = timeoutMs
    }

    fun resolveEffectiveApiCredentials(customApiId: Int, customApiHash: String): Pair<Int, String> {
        return if (customApiId > 0 && customApiHash.isNotBlank()) {
            customApiId to customApiHash.trim()
        } else {
            BuildConfig.TELEGRAM_API_ID to BuildConfig.TELEGRAM_API_HASH
        }
    }
}

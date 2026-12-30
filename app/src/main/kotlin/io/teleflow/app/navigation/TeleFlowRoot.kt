package io.teleflow.app.navigation

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import io.teleflow.app.MainViewModel
import io.teleflow.app.ui.screens.AuthScreen
import io.teleflow.app.ui.screens.AutomationsScreen
import io.teleflow.app.ui.screens.ChannelsScreen
import io.teleflow.app.ui.screens.DashboardScreen
import io.teleflow.app.ui.screens.EditorScreen
import io.teleflow.app.ui.screens.LogsScreen
import io.teleflow.app.ui.screens.OnboardingScreen
import io.teleflow.app.ui.screens.SettingsScreen
import io.teleflow.core.models.Automation

private enum class AppTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Home", Icons.Default.Dashboard),
    AUTOMATIONS("Scripts", Icons.Default.Bolt),
    CHANNELS("Channels", Icons.Default.Forum),
    LOGS("Logs", Icons.Default.ListAlt),
    SETTINGS("Settings", Icons.Default.Settings)
}

private sealed interface OverlayRoute {
    data object None : OverlayRoute
    data object Auth : OverlayRoute
    data class Editor(val automation: Automation?) : OverlayRoute
}

@Composable
fun TeleFlowRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsState()
    val authState by viewModel.authState.collectAsState()
    val channels by viewModel.channels.collectAsState()
    val isSyncing by viewModel.isSyncingChannels.collectAsState()
    val automations by viewModel.automations.collectAsState()
    val executions by viewModel.recentExecutions.collectAsState()
    val savedMatches by viewModel.savedMatches.collectAsState()
    val savedMatchCount by viewModel.savedMatchCount.collectAsState()
    val monitoringState by viewModel.monitoringState.collectAsState()
    val isolationDiagnostic by viewModel.isolationDiagnostic.collectAsState()
    val hasNotificationPermission by viewModel.hasNotificationPermission.collectAsState()
    val uiMessage by viewModel.uiMessage.collectAsState()

    var activeTab by remember { mutableStateOf(AppTab.DASHBOARD) }
    var overlayRoute by remember { mutableStateOf<OverlayRoute>(OverlayRoute.None) }
    var logsFilterAutomationId by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshNotificationPermission()
    }

    LaunchedEffect(uiMessage) {
        val msg = uiMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    fun requestOrOpenNotificationSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun openAppDetailsSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        runCatching { context.startActivity(intent) }
    }

    if (!settings.onboardingCompleted) {
        OnboardingScreen(
            onContinue = {
                viewModel.completeOnboarding()
                overlayRoute = OverlayRoute.Auth
            }
        )
        return
    }

    when (val overlay = overlayRoute) {
        OverlayRoute.Auth -> {
            Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
                androidx.compose.foundation.layout.Box(modifier = Modifier.padding(padding)) {
                    AuthScreen(
                        authState = authState,
                        onSaveApiCredentials = viewModel::saveApiCredentialsAndInit,
                        onSubmitPhone = viewModel::submitPhoneNumber,
                        onSubmitCode = viewModel::submitAuthCode,
                        onSubmitPassword = viewModel::submitPassword,
                        onResendCode = viewModel::resendCode,
                        onSkipToDashboard = { overlayRoute = OverlayRoute.None }
                    )
                }
            }
        }

        is OverlayRoute.Editor -> {
            EditorScreen(
                existing = overlay.automation,
                channels = channels,
                onValidate = viewModel::validateScript,
                onSave = { automation, startAfter ->
                    viewModel.saveAutomation(automation, startAfterSave = startAfter)
                },
                onBack = { overlayRoute = OverlayRoute.None }
            )
        }

        OverlayRoute.None -> {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            ) { padding ->
                androidx.compose.foundation.layout.Box(modifier = Modifier.padding(padding)) {
                    when (activeTab) {
                        AppTab.DASHBOARD -> DashboardScreen(
                            authState = authState,
                            monitoringState = monitoringState,
                            isolationDiagnostic = isolationDiagnostic,
                            totalAutomations = automations.size,
                            savedMatchCount = savedMatchCount,
                            recentExecutions = executions,
                            hasNotificationPermission = hasNotificationPermission,
                            onRequestNotificationPermission = ::requestOrOpenNotificationSettings,
                            onOpenAuth = { overlayRoute = OverlayRoute.Auth },
                            onStartAll = viewModel::startAllAutomations,
                            onStopAll = viewModel::stopAllAutomations,
                            onCreateAutomation = { overlayRoute = OverlayRoute.Editor(null) },
                            onOpenLogs = {
                                logsFilterAutomationId = null
                                activeTab = AppTab.LOGS
                            },
                            onReprobeIsolation = viewModel::probeIsolatedRuntime
                        )

                        AppTab.AUTOMATIONS -> AutomationsScreen(
                            automations = automations,
                            onCreate = { overlayRoute = OverlayRoute.Editor(null) },
                            onEdit = { overlayRoute = OverlayRoute.Editor(it) },
                            onDuplicate = viewModel::duplicateAutomation,
                            onDelete = viewModel::deleteAutomation,
                            onSetStatus = viewModel::setAutomationStatus,
                            onViewLogs = { id ->
                                logsFilterAutomationId = id
                                activeTab = AppTab.LOGS
                            }
                        )

                        AppTab.CHANNELS -> ChannelsScreen(
                            channels = channels,
                            isSyncing = isSyncing,
                            onRefresh = viewModel::refreshChannels
                        )

                        AppTab.LOGS -> LogsScreen(
                            executions = executions,
                            savedMatches = savedMatches,
                            filterAutomationId = logsFilterAutomationId,
                            onClearFilter = { logsFilterAutomationId = null },
                            onClearLogs = viewModel::clearLogs,
                            onClearMatches = viewModel::clearSavedMatches,
                            onDeleteMatch = viewModel::deleteSavedMatch
                        )

                        AppTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            authState = authState,
                            hasNotificationPermission = hasNotificationPermission,
                            onOpenNotificationSettings = ::requestOrOpenNotificationSettings,
                            onOpenBatterySettings = ::openAppDetailsSettings,
                            onOpenAuth = { overlayRoute = OverlayRoute.Auth },
                            onLogout = viewModel::logout,
                            onToggleNotifications = viewModel::setNotificationsEnabled,
                            onChangeTheme = viewModel::setThemePreference,
                            onChangeTimeoutMs = viewModel::setScriptTimeoutMs,
                            onClearLogs = viewModel::clearLogs,
                            onClearMatches = viewModel::clearSavedMatches,
                            onExportJson = viewModel::exportAutomationsJson,
                            onImportJson = viewModel::importAutomationsJson
                        )
                    }
                }
            }
        }
    }
}

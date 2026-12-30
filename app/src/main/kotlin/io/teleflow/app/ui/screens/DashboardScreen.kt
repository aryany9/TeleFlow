package io.teleflow.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.teleflow.app.ui.components.StatusPill
import io.teleflow.app.ui.components.formatTimestamp
import io.teleflow.app.ui.theme.TeleFlowColors
import io.teleflow.core.models.AutomationExecution
import io.teleflow.core.models.MonitoringState
import io.teleflow.core.models.RuntimeIsolationStatus
import io.teleflow.core.models.TelegramAuthState
import io.teleflow.core.models.TelegramConnectionState

@Composable
fun DashboardScreen(
    authState: TelegramAuthState,
    monitoringState: MonitoringState,
    isolationDiagnostic: String,
    totalAutomations: Int,
    savedMatchCount: Int,
    recentExecutions: List<AutomationExecution>,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenAuth: () -> Unit,
    onStartAll: () -> Unit,
    onStopAll: () -> Unit,
    onCreateAutomation: () -> Unit,
    onOpenLogs: () -> Unit,
    onReprobeIsolation: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier.padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "TeleFlow",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Local Telegram automation engine",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!hasNotificationPermission) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = TeleFlowColors.AmberWarn.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsOff,
                            contentDescription = null,
                            tint = TeleFlowColors.AmberWarn
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Notification permission denied",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Alerts from app.notify() won't appear until granted.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onRequestNotificationPermission) {
                            Text("Enable")
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Account Status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val accountLabel = when (authState) {
                                is TelegramAuthState.Ready -> authState.account.displayName
                                TelegramAuthState.MissingApiCredentials -> "API credentials needed"
                                TelegramAuthState.WaitingPhoneNumber -> "Sign-in required"
                                is TelegramAuthState.WaitingCode -> "Awaiting code"
                                is TelegramAuthState.WaitingPassword -> "Awaiting 2FA password"
                                is TelegramAuthState.Error -> "Connection error"
                                TelegramAuthState.Closed -> "Signed out"
                                else -> "Initializing…"
                            }
                            Text(accountLabel, style = MaterialTheme.typography.titleMedium)
                        }
                        val (connLabel, connColor) = when {
                            authState is TelegramAuthState.Ready && monitoringState.connectionState == TelegramConnectionState.READY ->
                                "Connected" to TeleFlowColors.GreenSuccess
                            authState is TelegramAuthState.Ready && monitoringState.connectionState == TelegramConnectionState.UPDATING ->
                                "Syncing" to TeleFlowColors.SkyAccent
                            authState is TelegramAuthState.Ready ->
                                "Reconnecting" to TeleFlowColors.AmberWarn
                            else -> "Disconnected" to TeleFlowColors.Slate700
                        }
                        StatusPill(label = connLabel, color = connColor)
                    }

                    if (authState !is TelegramAuthState.Ready) {
                        OutlinedButton(
                            onClick = onOpenAuth,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Connect Telegram Account")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Monitoring Service", style = MaterialTheme.typography.bodyMedium)
                        StatusPill(
                            label = if (monitoringState.isServiceRunning) "Running" else "Stopped",
                            color = if (monitoringState.isServiceRunning) TeleFlowColors.GreenSuccess else TeleFlowColors.Slate700
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onStartAll,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Text("Start All", modifier = Modifier.padding(start = 4.dp))
                        }
                        OutlinedButton(
                            onClick = onStopAll,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Text("Stop All", modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    label = "Active Automations",
                    value = "${monitoringState.activeAutomationCount} / $totalAutomations",
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    label = "Saved Matches",
                    value = savedMatchCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    label = "Events Processed",
                    value = monitoringState.processedEventCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    label = "Queued / Dropped",
                    value = "${monitoringState.queuedEventCount} / ${monitoringState.droppedEventCount}",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            val isVerified = monitoringState.isolationStatus == RuntimeIsolationStatus.ISOLATED_CHAQUOPY_ACTIVE
            val color = if (isVerified) TeleFlowColors.GreenSuccess else TeleFlowColors.AmberWarn
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = color)
                            Text("Python Runtime", style = MaterialTheme.typography.titleMedium)
                        }
                        TextButton(onClick = onReprobeIsolation) {
                            Text("Re-check")
                        }
                    }
                    StatusPill(label = monitoringState.isolationStatus.label, color = color)
                    Text(
                        text = isolationDiagnostic,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Button(
                onClick = onCreateAutomation,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("Create Automation", modifier = Modifier.padding(start = 6.dp))
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Activity", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onOpenLogs) {
                    Text("View All")
                }
            }
        }

        if (recentExecutions.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = "No executions recorded yet. Start an automation and wait for a new channel message.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(recentExecutions.take(6), key = { it.id }) { exec ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exec.automationName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${exec.channelTitle} • ${formatTimestamp(exec.startedAtMs)} • ${exec.durationMs}ms",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            label = if (exec.timedOut) "Timeout" else if (exec.succeeded) "OK" else "Error",
                            color = if (exec.succeeded) TeleFlowColors.GreenSuccess else TeleFlowColors.RedError
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

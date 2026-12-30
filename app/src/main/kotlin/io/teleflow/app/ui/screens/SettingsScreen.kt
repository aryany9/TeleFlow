package io.teleflow.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.teleflow.core.common.TeleFlowConstants
import io.teleflow.core.models.AppSettings
import io.teleflow.core.models.TelegramAuthState
import io.teleflow.core.models.ThemePreference

@Composable
fun SettingsScreen(
    settings: AppSettings,
    authState: TelegramAuthState,
    hasNotificationPermission: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAuth: () -> Unit,
    onLogout: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onChangeTheme: (ThemePreference) -> Unit,
    onChangeTimeoutMs: (Long) -> Unit,
    onClearLogs: () -> Unit,
    onClearMatches: () -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var showExportDialog by remember { mutableStateOf<String?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importBuffer by remember { mutableStateOf("") }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)

        SettingsSection("Telegram Account") {
            when (authState) {
                is TelegramAuthState.Ready -> {
                    Text(authState.account.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        authState.account.phoneNumberMasked + (authState.account.username?.let { " • @$it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = { showLogoutConfirm = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Log Out & Wipe Session", color = MaterialTheme.colorScheme.error)
                    }
                }
                else -> {
                    Text("Not signed in", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onOpenAuth, modifier = Modifier.fillMaxWidth()) {
                        Text("Sign In to Telegram")
                    }
                }
            }
        }

        SettingsSection("Notifications & Reliability") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Allow automation notifications", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = settings.notificationsEnabled,
                    onCheckedChange = onToggleNotifications
                )
            }
            Text(
                text = if (hasNotificationPermission) "System permission: Granted" else "System permission: Denied — alerts cannot display.",
                style = MaterialTheme.typography.bodySmall,
                color = if (hasNotificationPermission) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
            OutlinedButton(onClick = onOpenNotificationSettings, modifier = Modifier.fillMaxWidth()) {
                Text("Open App Notification Settings")
            }
            Text(
                text = "Samsung Galaxy / OEM guidance: aggressive background battery savers can terminate local monitoring. Set battery usage to Unrestricted if desired. Android may still kill long-running services under memory pressure.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = onOpenBatterySettings, modifier = Modifier.fillMaxWidth()) {
                Text("Open App Battery Settings")
            }
        }

        SettingsSection("Appearance") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemePreference.entries.forEach { pref ->
                    FilterChip(
                        selected = settings.darkThemePreference == pref,
                        onClick = { onChangeTheme(pref) },
                        label = { Text(pref.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
        }

        SettingsSection("Execution Limit") {
            Text(
                "Per-event timeout: ${settings.scriptTimeoutMs / 1000.0}s",
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2_000L, 5_000L, 10_000L).forEach { ms ->
                    FilterChip(
                        selected = settings.scriptTimeoutMs == ms,
                        onClick = { onChangeTimeoutMs(ms) },
                        label = { Text("${ms / 1000}s") }
                    )
                }
            }
        }

        SettingsSection("Automations & Local Storage") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showExportDialog = onExportJson() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Export JSON")
                }
                OutlinedButton(
                    onClick = {
                        importBuffer = ""
                        showImportDialog = true
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Import JSON")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onClearLogs, modifier = Modifier.weight(1f)) {
                    Text("Clear Logs")
                }
                OutlinedButton(onClick = onClearMatches, modifier = Modifier.weight(1f)) {
                    Text("Clear Matches")
                }
            }
        }

        SettingsSection("About & Open-Source Licenses") {
            Text("TeleFlow v${TeleFlowConstants.APP_VERSION}", style = MaterialTheme.typography.bodyMedium)
            Text("Python Automation SDK ${TeleFlowConstants.PYTHON_SDK_VERSION}", style = MaterialTheme.typography.bodySmall)
            Text(
                TeleFlowConstants.UNOFFICIAL_DISCLOSURE,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "License: Apache License 2.0 • No ads, analytics, telemetry, or cloud backend.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = { showLicenseDialog = true }) {
                Text("View Third-Party Notices")
            }
        }
    }

    showExportDialog?.let { json ->
        AlertDialog(
            onDismissRequest = { showExportDialog = null },
            title = { Text("Exported Automations") },
            text = {
                OutlinedTextField(
                    value = json,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(json))
                    showExportDialog = null
                }) {
                    Text("Copy JSON")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = null }) { Text("Close") }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Automations JSON") },
            text = {
                OutlinedTextField(
                    value = importBuffer,
                    onValueChange = { importBuffer = it },
                    placeholder = { Text("Paste teleflow-automations-v1 JSON…") },
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onImportJson(importBuffer)
                    showImportDialog = false
                }) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Log out of Telegram?") },
            text = { Text("This stops monitoring, logs out the TDLib session, and deletes local session files and cached channels.") },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutConfirm = false
                    onLogout()
                }) {
                    Text("Log Out", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showLicenseDialog) {
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            title = { Text("Third-Party Notices") },
            text = {
                Text(
                    """
• TeleFlow — Apache License 2.0
• TDLib / io.github.tdlib-android:core — Boost Software License 1.0 (BSL-1.0)
• Chaquopy 17.2.0 — MIT License
• CPython 3.12 — Python Software Foundation License v2
• AndroidX / Jetpack Compose / Room / DataStore — Apache License 2.0
• Kotlin Coroutines — Apache License 2.0
• org.json — JSON License

See THIRD_PARTY_NOTICES.md in the repository for full attributions.
                    """.trimIndent(),
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicenseDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

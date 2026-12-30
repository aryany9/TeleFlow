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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.teleflow.app.ui.components.StatusPill
import io.teleflow.app.ui.components.formatTimestamp
import io.teleflow.app.ui.theme.TeleFlowColors
import io.teleflow.core.models.Automation
import io.teleflow.core.models.AutomationStatus
import io.teleflow.core.models.ChannelSelectionMode

@Composable
fun AutomationsScreen(
    automations: List<Automation>,
    onCreate: () -> Unit,
    onEdit: (Automation) -> Unit,
    onDuplicate: (Automation) -> Unit,
    onDelete: (String) -> Unit,
    onSetStatus: (Automation, AutomationStatus) -> Unit,
    onViewLogs: (String) -> Unit
) {
    var pendingDelete by remember { mutableStateOf<Automation?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Automations", style = MaterialTheme.typography.headlineMedium)
            Button(onClick = onCreate) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("New", modifier = Modifier.padding(start = 4.dp))
            }
        }

        if (automations.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Text(
                    text = "No automations yet. Tap New to create a Python script automation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(automations, key = { it.id }) { automation ->
                    AutomationCard(
                        automation = automation,
                        onEdit = { onEdit(automation) },
                        onDuplicate = { onDuplicate(automation) },
                        onDelete = { pendingDelete = automation },
                        onSetStatus = { status -> onSetStatus(automation, status) },
                        onViewLogs = { onViewLogs(automation.id) }
                    )
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete automation?") },
            text = { Text("Delete \"${target.name}\"? Existing saved matches remain in Logs until cleared.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(target.id)
                    pendingDelete = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AutomationCard(
    automation: Automation,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onSetStatus: (AutomationStatus) -> Unit,
    onViewLogs: () -> Unit
) {
    val (statusLabel, statusColor) = when (automation.status) {
        AutomationStatus.RUNNING -> "Running" to TeleFlowColors.GreenSuccess
        AutomationStatus.PAUSED -> "Paused" to TeleFlowColors.AmberWarn
        AutomationStatus.ERROR -> "Error" to TeleFlowColors.RedError
        AutomationStatus.STOPPED -> "Stopped" to TeleFlowColors.Slate700
    }

    val scopeLabel = when (automation.channelSelectionMode) {
        ChannelSelectionMode.ALL_SUBSCRIBED -> "All subscribed channels"
        ChannelSelectionMode.SELECTED_CHANNELS -> "${automation.selectedChannelIds.size} selected channel${if (automation.selectedChannelIds.size == 1) "" else "s"}"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = automation.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(label = statusLabel, color = statusColor)
            }

            if (automation.description.isNotBlank()) {
                Text(
                    text = automation.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "$scopeLabel • SDK ${automation.sdkVersion}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = "Matches: ${automation.stats.matchCount} • Runs: ${automation.stats.totalExecutions} • Last: ${formatTimestamp(automation.stats.lastExecutedAtMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (automation.status == AutomationStatus.RUNNING) {
                    OutlinedButton(onClick = { onSetStatus(AutomationStatus.PAUSED) }) {
                        Icon(Icons.Default.Pause, contentDescription = null)
                        Text("Pause", modifier = Modifier.padding(start = 4.dp))
                    }
                    OutlinedButton(onClick = { onSetStatus(AutomationStatus.STOPPED) }) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Text("Stop", modifier = Modifier.padding(start = 4.dp))
                    }
                } else {
                    Button(onClick = { onSetStatus(AutomationStatus.RUNNING) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Text("Start", modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onViewLogs) {
                    Icon(Icons.Default.ListAlt, contentDescription = "Logs")
                }
                IconButton(onClick = onDuplicate) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate")
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

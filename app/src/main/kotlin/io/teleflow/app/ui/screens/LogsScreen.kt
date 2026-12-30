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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.teleflow.app.ui.components.StatusPill
import io.teleflow.app.ui.components.formatTimestamp
import io.teleflow.app.ui.theme.CodeTextStyle
import io.teleflow.app.ui.theme.TeleFlowColors
import io.teleflow.core.models.AutomationExecution
import io.teleflow.core.models.SavedMatch

@Composable
fun LogsScreen(
    executions: List<AutomationExecution>,
    savedMatches: List<SavedMatch>,
    filterAutomationId: String?,
    onClearFilter: () -> Unit,
    onClearLogs: () -> Unit,
    onClearMatches: () -> Unit,
    onDeleteMatch: (Long) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val filteredExecutions = remember(executions, filterAutomationId) {
        if (filterAutomationId == null) executions
        else executions.filter { it.automationId == filterAutomationId }
    }
    val filteredMatches = remember(savedMatches, filterAutomationId) {
        if (filterAutomationId == null) savedMatches
        else savedMatches.filter { it.automationId == filterAutomationId }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Logs & Matches", style = MaterialTheme.typography.headlineMedium)
            if (filterAutomationId != null) {
                TextButton(onClick = onClearFilter) { Text("Show All") }
            } else {
                TextButton(
                    onClick = { if (selectedTab == 0) onClearLogs() else onClearMatches() }
                ) {
                    Text(if (selectedTab == 0) "Clear Logs" else "Clear Matches")
                }
            }
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Executions (${filteredExecutions.size})") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Saved Matches (${filteredMatches.size})") }
            )
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filteredExecutions.isEmpty()) {
                    item {
                        Text(
                            "No execution logs yet. Sensitive message content is excluded from logs by default.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(filteredExecutions, key = { it.id }) { exec ->
                        ExecutionLogCard(exec)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filteredMatches.isEmpty()) {
                    item {
                        Text(
                            "No saved matches yet. Messages are only stored when a script explicitly calls app.save_match().",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(filteredMatches, key = { it.id }) { match ->
                        SavedMatchCard(match = match, onDelete = { onDeleteMatch(match.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ExecutionLogCard(exec: AutomationExecution) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(exec.automationName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                StatusPill(
                    label = if (exec.timedOut) "Timeout" else if (exec.succeeded) "Success" else "Failed",
                    color = if (exec.succeeded) TeleFlowColors.GreenSuccess else TeleFlowColors.RedError
                )
            }
            Text(
                "${exec.channelTitle} • msg #${exec.messageId} • ${exec.durationMs}ms",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "${formatTimestamp(exec.startedAtMs)} • notify=${exec.notificationsSent}, saved=${exec.matchesSaved}",
                style = CodeTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            exec.errorSummary?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            exec.scriptLogs.forEach { line ->
                Text(line, style = CodeTextStyle, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun SavedMatchCard(
    match: SavedMatch,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(match.channelTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${match.automationName} • ${formatTimestamp(match.savedAtMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete match", tint = MaterialTheme.colorScheme.error)
                }
            }
            Text(match.messageText, style = MaterialTheme.typography.bodyMedium)
            match.note?.let { note ->
                Text("Note: $note", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
            }
            if (match.tags.isNotEmpty()) {
                Text("Tags: ${match.tags.joinToString(", ")}", style = MaterialTheme.typography.labelMedium)
            }
            match.messageLink?.let { link ->
                Text(link, style = CodeTextStyle, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

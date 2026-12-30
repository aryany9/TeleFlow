package io.teleflow.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.teleflow.app.ui.theme.CodeTextStyle
import io.teleflow.app.ui.theme.TeleFlowColors
import io.teleflow.automation.engine.DefaultTemplates
import io.teleflow.core.common.TeleFlowConstants
import io.teleflow.core.models.Automation
import io.teleflow.core.models.AutomationStatus
import io.teleflow.core.models.ChannelSelectionMode
import io.teleflow.core.models.ScriptValidationIssue
import io.teleflow.core.models.ScriptValidationResult
import io.teleflow.core.models.SdkPermission
import io.teleflow.core.models.TelegramChannel
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    existing: Automation?,
    channels: List<TelegramChannel>,
    onValidate: suspend (String) -> ScriptValidationResult,
    onSave: (Automation, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()

    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var description by remember(existing?.id) { mutableStateOf(existing?.description ?: "") }
    var script by remember(existing?.id) {
        mutableStateOf(existing?.script ?: DefaultTemplates.LOOT_FINDER_SCRIPT)
    }
    var channelMode by remember(existing?.id) {
        mutableStateOf(existing?.channelSelectionMode ?: ChannelSelectionMode.ALL_SUBSCRIBED)
    }
    var selectedChannelIds by remember(existing?.id) {
        mutableStateOf(existing?.selectedChannelIds ?: emptySet())
    }
    var channelQuery by remember { mutableStateOf("") }
    var grantedPermissions by remember(existing?.id) {
        mutableStateOf(existing?.grantedPermissions ?: SdkPermission.defaultV1Set)
    }
    var validationResult by remember { mutableStateOf<ScriptValidationResult?>(null) }
    var nameError by remember { mutableStateOf<String?>(null) }

    val lineCount = remember(script) { script.count { it == '\n' } + 1 }
    val lineNumbersText = remember(lineCount) { (1..lineCount).joinToString("\n") }
    val filteredChannels = remember(channels, channelQuery) {
        if (channelQuery.isBlank()) channels
        else channels.filter {
            it.title.contains(channelQuery, ignoreCase = true) ||
                it.username?.contains(channelQuery, ignoreCase = true) == true
        }
    }

    fun buildAutomation(): Automation = Automation(
        id = existing?.id ?: UUID.randomUUID().toString(),
        name = name.trim(),
        description = description.trim(),
        script = script,
        sdkVersion = TeleFlowConstants.PYTHON_SDK_VERSION,
        channelSelectionMode = channelMode,
        selectedChannelIds = if (channelMode == ChannelSelectionMode.SELECTED_CHANNELS) selectedChannelIds else emptySet(),
        grantedPermissions = grantedPermissions,
        status = existing?.status ?: AutomationStatus.STOPPED,
        createdAtMs = existing?.createdAtMs ?: System.currentTimeMillis(),
        updatedAtMs = System.currentTimeMillis(),
        stats = existing?.stats ?: io.teleflow.core.models.AutomationStats()
    )

    fun saveWithValidation(startAfter: Boolean) {
        if (name.isBlank()) {
            nameError = "Automation name is required."
            return
        }
        nameError = null
        scope.launch {
            val result = onValidate(script)
            validationResult = result
            if (result.isValid) {
                onSave(buildAutomation(), startAfter)
                onBack()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "New Automation" else "Edit Automation") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameError = null
                },
                label = { Text("Automation name") },
                isError = nameError != null,
                supportingText = nameError?.let { { Text(it) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Channel Scope", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = channelMode == ChannelSelectionMode.ALL_SUBSCRIBED,
                    onClick = { channelMode = ChannelSelectionMode.ALL_SUBSCRIBED },
                    label = { Text("All subscribed") }
                )
                FilterChip(
                    selected = channelMode == ChannelSelectionMode.SELECTED_CHANNELS,
                    onClick = { channelMode = ChannelSelectionMode.SELECTED_CHANNELS },
                    label = { Text("Selected (${selectedChannelIds.size})") }
                )
            }

            if (channelMode == ChannelSelectionMode.SELECTED_CHANNELS) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = channelQuery,
                            onValueChange = { channelQuery = it },
                            placeholder = { Text("Filter channels…") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (filteredChannels.isEmpty()) {
                            Text(
                                "No channels available. Sync channels on the Channels tab first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            filteredChannels.take(40).forEach { ch ->
                                val checked = ch.chatId in selectedChannelIds
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selectedChannelIds = if (isChecked) {
                                                selectedChannelIds + ch.chatId
                                            } else {
                                                selectedChannelIds - ch.chatId
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ch.title, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            (ch.username?.let { "@$it" } ?: "Private") + " • ${ch.chatId}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Python Script (SDK ${TeleFlowConstants.PYTHON_SDK_VERSION})", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = {
                    scope.launch { validationResult = onValidate(script) }
                }) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                    Text("Validate", modifier = Modifier.padding(start = 4.dp))
                }
            }

            // Monospace editor with line numbers and lightweight Python syntax highlighting.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(10.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                    .padding(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = lineNumbersText,
                        style = CodeTextStyle,
                        color = Color(0xFF64748B),
                        modifier = Modifier
                            .width(30.dp)
                            .padding(end = 6.dp)
                    )
                    BasicTextField(
                        value = script,
                        onValueChange = {
                            script = it
                            validationResult = null
                        },
                        textStyle = CodeTextStyle.copy(color = Color(0xFFE2E8F0)),
                        cursorBrush = SolidColor(Color(0xFF2DD4BF)),
                        visualTransformation = remember { PythonSyntaxTransformation() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    )
                }
            }

            validationResult?.let { result ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (result.isValid) {
                            TeleFlowColors.GreenSuccess.copy(alpha = 0.12f)
                        } else {
                            TeleFlowColors.RedError.copy(alpha = 0.12f)
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (result.isValid) "Validation passed (SDK ${result.sdkVersion})" else "Validation failed",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (result.isValid) TeleFlowColors.GreenSuccess else TeleFlowColors.RedError
                        )
                        result.issues.forEach { issue ->
                            val prefix = issue.line?.let { "Line $it: " } ?: ""
                            val color = if (issue.severity == ScriptValidationIssue.Severity.WARNING) {
                                TeleFlowColors.AmberWarn
                            } else {
                                TeleFlowColors.RedError
                            }
                            Text(
                                text = "$prefix${issue.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = color
                            )
                        }
                        if (result.detectedImports.isNotEmpty()) {
                            Text(
                                text = "Imports: ${result.detectedImports.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text("Permissions Summary", style = MaterialTheme.typography.titleMedium)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    SdkPermission.entries.forEach { perm ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = perm in grantedPermissions,
                                onCheckedChange = { checked ->
                                    grantedPermissions = if (checked) {
                                        grantedPermissions + perm
                                    } else {
                                        grantedPermissions - perm
                                    }
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(perm.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(perm.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { saveWithValidation(startAfter = false) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Text("Save", modifier = Modifier.padding(start = 4.dp))
                }
                Button(
                    onClick = { saveWithValidation(startAfter = true) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Text("Save & Start", modifier = Modifier.padding(start = 4.dp))
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private class PythonSyntaxTransformation : VisualTransformation {
    private val keywordRegex = Regex(
        """\b(def|if|elif|else|for|in|while|return|import|from|as|and|or|not|True|False|None|try|except|finally|with|pass|break|continue|class)\b"""
    )
    private val stringRegex = Regex("""\"(?:\\.|[^\"\\])*\"|'(?:\\.|[^'\\])*'""")
    private val commentRegex = Regex("""#.*$""", RegexOption.MULTILINE)

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val highlighted = buildAnnotatedString {
            append(raw)
            keywordRegex.findAll(raw).forEach { match ->
                addStyle(SpanStyle(color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold), match.range.first, match.range.last + 1)
            }
            stringRegex.findAll(raw).forEach { match ->
                addStyle(SpanStyle(color = Color(0xFF86EFAC)), match.range.first, match.range.last + 1)
            }
            commentRegex.findAll(raw).forEach { match ->
                addStyle(SpanStyle(color = Color(0xFF94A3B8)), match.range.first, match.range.last + 1)
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

package io.teleflow.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.teleflow.core.common.TeleFlowConstants

@Composable
fun OnboardingScreen(
    onContinue: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = TeleFlowConstants.APP_NAME,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Local-first channel automation with Python",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = TeleFlowConstants.UNOFFICIAL_DISCLOSURE,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(16.dp)
                )
            }

            OnboardingPoint(
                icon = Icons.Default.PhoneAndroid,
                title = "Runs locally on your phone",
                body = "No cloud backend, VPS, subscription, or external telemetry. Messages stay on your device unless you manually share a saved match."
            )
            OnboardingPoint(
                icon = Icons.Default.Lock,
                title = "Personal Telegram account via TDLib",
                body = "Uses Telegram's official TDLib MTProto client so you can monitor channels you have already joined without bot or admin permissions. Your local TDLib database is encrypted with an Android Keystore-wrapped key."
            )
            OnboardingPoint(
                icon = Icons.Default.Bolt,
                title = "Paste Python SDK 1.0 automations",
                body = "Create independent automations powered by on_message(event, app). Copy-paste scripts written by you or AI assistants and validate them before running."
            )
            OnboardingPoint(
                icon = Icons.Default.Security,
                title = "Explicit script permissions",
                body = "Scripts only receive sanitized event data and must be granted capabilities like notify(), save_match(), and log(). Execution is isolated behind a dedicated Android isolated service Binder boundary."
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Note: On Samsung Galaxy and other aggressive battery-management devices, you may need to set TeleFlow's battery usage to Unrestricted for reliable background monitoring. TeleFlow never auto-starts after a reboot in V1.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text("Continue to Setup")
            }
        }
    }
}

@Composable
private fun OnboardingPoint(
    icon: ImageVector,
    title: String,
    body: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(24.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

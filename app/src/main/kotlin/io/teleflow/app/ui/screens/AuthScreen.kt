package io.teleflow.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.teleflow.core.common.TeleFlowConstants
import io.teleflow.core.models.TelegramAuthState

@Composable
fun AuthScreen(
    authState: TelegramAuthState,
    onSaveApiCredentials: (Int, String) -> Unit,
    onSubmitPhone: (String) -> Unit,
    onSubmitCode: (String) -> Unit,
    onSubmitPassword: (String) -> Unit,
    onResendCode: () -> Unit,
    onSkipToDashboard: () -> Unit
) {
    var apiIdInput by remember { mutableStateOf("") }
    var apiHashInput by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Connect Account",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = TeleFlowConstants.UNOFFICIAL_DISCLOSURE,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (authState) {
                    TelegramAuthState.MissingApiCredentials -> {
                        Text(
                            text = "Telegram API Credentials Required",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Register an app at my.telegram.org/apps to obtain your own api_id and api_hash. Credentials stay strictly on this device and are never committed to source control.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = apiIdInput,
                            onValueChange = { apiIdInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("API ID (numeric)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = apiHashInput,
                            onValueChange = { apiHashInput = it },
                            label = { Text("API Hash") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                onSaveApiCredentials(apiIdInput.toIntOrNull() ?: 0, apiHashInput)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save & Initialize TDLib")
                        }
                    }

                    TelegramAuthState.Uninitialized,
                    TelegramAuthState.WaitingTdlibParameters,
                    TelegramAuthState.LoggingOut -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = when (authState) {
                                    TelegramAuthState.LoggingOut -> "Logging out and clearing local session…"
                                    else -> "Initializing encrypted TDLib session…"
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    TelegramAuthState.WaitingPhoneNumber,
                    TelegramAuthState.Closed -> {
                        Text(
                            text = "Step 1: Phone Number",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Enter your Telegram account phone number in international format. TDLib sends it directly to Telegram's MTProto servers.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { phoneInput = it },
                            label = { Text("Phone number") },
                            placeholder = { Text("+919876543210") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onSubmitPhone(phoneInput) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Request Login Code")
                        }
                    }

                    is TelegramAuthState.WaitingCode -> {
                        Text(
                            text = "Step 2: Verification Code",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Telegram sent a login code to ${authState.phoneNumberMasked}. Codes are never stored or logged by TeleFlow.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it.filter { ch -> ch.isDigit() } },
                            label = {
                                val lenHint = authState.codeLength?.let { " ($it digits)" }.orEmpty()
                                Text("Login code$lenHint")
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onSubmitCode(codeInput) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Verify Code")
                        }
                        OutlinedButton(
                            onClick = onResendCode,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Resend Code")
                        }
                    }

                    is TelegramAuthState.WaitingPassword -> {
                        Text(
                            text = "Step 3: Two-Step Verification",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (authState.passwordHint.isNotBlank()) {
                            Text(
                                text = "Hint: ${authState.passwordHint}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            label = { Text("2FA Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onSubmitPassword(passwordInput) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Unlock Account")
                        }
                    }

                    is TelegramAuthState.Ready -> {
                        Text(
                            text = "Connected as ${authState.account.displayName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Button(
                            onClick = onSkipToDashboard,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Dashboard")
                        }
                    }

                    is TelegramAuthState.Error -> {
                        Text(
                            text = "Connection Issue",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = authState.message,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "You can update your Telegram API credentials below or continue to explore automations offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = apiIdInput,
                            onValueChange = { apiIdInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("API ID (optional override)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = apiHashInput,
                            onValueChange = { apiHashInput = it },
                            label = { Text("API Hash (optional override)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                onSaveApiCredentials(apiIdInput.toIntOrNull() ?: 0, apiHashInput)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Retry with Credentials")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        TextButton(
            onClick = onSkipToDashboard,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text("Continue offline / configure later")
        }
    }
}

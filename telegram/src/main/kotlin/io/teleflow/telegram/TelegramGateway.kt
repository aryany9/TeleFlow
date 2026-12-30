package io.teleflow.telegram

import io.teleflow.core.models.ChannelMessage
import io.teleflow.core.models.TelegramAuthState
import io.teleflow.core.models.TelegramChannel
import io.teleflow.core.models.TelegramConnectionState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * High-level abstraction over the Telegram MTProto/TDLib client.
 * Allows unit tests to supply fakes without putting test doubles in production code.
 */
interface TelegramGateway {
    val authState: StateFlow<TelegramAuthState>
    val connectionState: StateFlow<TelegramConnectionState>
    val channels: StateFlow<List<TelegramChannel>>
    val incomingMessages: SharedFlow<ChannelMessage>
    val isSyncingChannels: StateFlow<Boolean>

    suspend fun initialize(apiId: Int, apiHash: String)
    suspend fun submitPhoneNumber(phoneNumber: String): Result<Unit>
    suspend fun submitAuthCode(code: String): Result<Unit>
    suspend fun submitPassword(password: String): Result<Unit>
    suspend fun resendAuthCode(): Result<Unit>
    suspend fun logout(): Result<Unit>
    suspend fun refreshChannels(): Result<List<TelegramChannel>>
    fun close()
}

data class TelegramApiCredentials(
    val apiId: Int,
    val apiHash: String
) {
    val isValid: Boolean
        get() = apiId > 0 && apiHash.isNotBlank() && apiHash.length >= 16
}

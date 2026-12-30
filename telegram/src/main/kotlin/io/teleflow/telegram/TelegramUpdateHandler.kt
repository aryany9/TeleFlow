package io.teleflow.telegram

import io.teleflow.core.common.AppDispatchers
import io.teleflow.core.models.ChannelMessage
import io.teleflow.core.models.TelegramAuthState
import io.teleflow.core.models.TelegramChannel
import io.teleflow.core.models.TelegramConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * Coordinates TDLib updates onto domain flows without ever blocking TDLib's native update thread.
 *
 * Startup replay protection:
 * - Messages flagged with `isFromOffline = true` are skipped during ordinary live monitoring
 *   so historical catch-up messages are not replayed as brand new automation triggers.
 * - Messages dated strictly before [monitoringEpochCutoffSeconds] are also ignored when set.
 */
class TelegramUpdateHandler(
    private val tdLibManager: TdLibManager,
    private val authManager: TelegramAuthManager,
    private val chatRepository: TelegramChatRepository,
    dispatchers: AppDispatchers
) : TelegramGateway {

    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private var collectorJob: Job? = null

    private val _connectionState = MutableStateFlow(TelegramConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<TelegramConnectionState> = _connectionState.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<ChannelMessage>(
        replay = 0,
        extraBufferCapacity = 256
    )
    override val incomingMessages: SharedFlow<ChannelMessage> = _incomingMessages.asSharedFlow()

    override val authState: StateFlow<TelegramAuthState> = authManager.authState
    override val channels: StateFlow<List<TelegramChannel>> = chatRepository.channels
    override val isSyncingChannels: StateFlow<Boolean> = chatRepository.isSyncing

    @Volatile
    private var liveCutoffEpochSeconds: Long = System.currentTimeMillis() / 1000L

    fun setLiveCutoffNow() {
        liveCutoffEpochSeconds = (System.currentTimeMillis() / 1000L) - 2L
    }

    override suspend fun initialize(apiId: Int, apiHash: String) {
        chatRepository.loadCachedChannels()
        val credentials = TelegramApiCredentials(apiId = apiId, apiHash = apiHash.trim())
        if (!credentials.isValid) {
            authManager.markMissingCredentials()
            return
        }

        if (collectorJob == null) {
            collectorJob = scope.launch {
                tdLibManager.updates.collect { update ->
                    handleUpdate(update)
                }
            }
        }

        val started = runCatching { tdLibManager.ensureStarted(credentials) }
        if (started.isFailure || started.getOrDefault(false).not()) {
            authManager.markError(
                "Could not start TDLib native library: ${started.exceptionOrNull()?.message ?: "unknown error"}"
            )
        }
    }

    private suspend fun handleUpdate(obj: TdApi.Object) {
        when (obj) {
            is TdApi.UpdateAuthorizationState -> {
                authManager.handleAuthorizationState(obj.authorizationState)
                if (obj.authorizationState is TdApi.AuthorizationStateReady) {
                    setLiveCutoffNow()
                    scope.launch { chatRepository.syncChannelsFromTelegram() }
                }
            }

            is TdApi.UpdateConnectionState -> {
                _connectionState.value = when (obj.state) {
                    is TdApi.ConnectionStateWaitingForNetwork -> TelegramConnectionState.DISCONNECTED
                    is TdApi.ConnectionStateConnecting -> TelegramConnectionState.CONNECTING
                    is TdApi.ConnectionStateConnectingToProxy -> TelegramConnectionState.CONNECTING_TO_PROXY
                    is TdApi.ConnectionStateUpdating -> TelegramConnectionState.UPDATING
                    is TdApi.ConnectionStateReady -> TelegramConnectionState.READY
                    else -> TelegramConnectionState.DISCONNECTED
                }
            }

            is TdApi.UpdateNewMessage -> {
                val msg = obj.message ?: return
                // Avoid replaying historical or offline catch-up messages on ordinary startup.
                if (msg.isFromOffline) return
                if (msg.date.toLong() < liveCutoffEpochSeconds) return

                val accountUserId = (authState.value as? TelegramAuthState.Ready)?.account?.userId ?: return
                val channel = chatRepository.getChannel(msg.chatId)
                // If it's a channel post for a newly joined channel, trigger an async sync.
                if (channel == null && msg.isChannelPost) {
                    scope.launch { chatRepository.syncChannelsFromTelegram() }
                }
                val mapped = TelegramMessageMapper.mapChannelMessage(
                    accountUserId = accountUserId,
                    message = msg,
                    channel = channel
                ) ?: return

                _incomingMessages.tryEmit(mapped)
            }

            is TdApi.UpdateNewChat -> {
                val chat = obj.chat ?: return
                chatRepository.handleChatUpdated(chat)
            }

            is TdApi.UpdateChatTitle -> {
                chatRepository.handleChatTitleUpdated(obj.chatId, obj.title)
            }

            is TdApi.UpdateSupergroup -> {
                val sg = obj.supergroup ?: return
                chatRepository.handleSupergroupUpdated(sg)
            }
        }
    }

    override suspend fun submitPhoneNumber(phoneNumber: String): Result<Unit> =
        authManager.submitPhoneNumber(phoneNumber)

    override suspend fun submitAuthCode(code: String): Result<Unit> =
        authManager.submitAuthCode(code)

    override suspend fun submitPassword(password: String): Result<Unit> =
        authManager.submitPassword(password)

    override suspend fun resendAuthCode(): Result<Unit> =
        authManager.resendAuthCode()

    override suspend fun logout(): Result<Unit> {
        val result = authManager.logout()
        if (result.isSuccess) {
            chatRepository.clearMemoryCache()
            tdLibManager.wipeLocalSessionFiles()
        }
        return result
    }

    override suspend fun refreshChannels(): Result<List<TelegramChannel>> =
        chatRepository.syncChannelsFromTelegram()

    override fun close() {
        collectorJob?.cancel()
        collectorJob = null
        tdLibManager.closeClient()
    }
}

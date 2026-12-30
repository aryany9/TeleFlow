package io.teleflow.core.models

/**
 * Immutable domain models for Telegram authentication, channels, and incoming messages.
 */
data class TelegramAccount(
    val userId: Long,
    val phoneNumberMasked: String,
    val firstName: String,
    val lastName: String = "",
    val username: String? = null,
    val isActive: Boolean = true,
    val lastAuthenticatedAtMs: Long = System.currentTimeMillis()
) {
    val displayName: String
        get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank {
            username?.let { "@$it" } ?: "Account $userId"
        }
}

data class TelegramChannel(
    val chatId: Long,
    val title: String,
    val username: String? = null,
    val isPrivate: Boolean,
    val memberCount: Int? = null,
    val lastSyncedAtMs: Long = System.currentTimeMillis()
)

enum class MessageContentType(val wireValue: String) {
    TEXT("text"),
    CAPTION_PHOTO("photo_caption"),
    CAPTION_VIDEO("video_caption"),
    CAPTION_DOCUMENT("document_caption"),
    CAPTION_AUDIO("audio_caption"),
    CAPTION_OTHER("media_caption"),
    UNSUPPORTED("unsupported")
}

/**
 * Sanitized, immutable message payload passed from TDLib mapping into routing and the Python SDK.
 * Never holds raw TDLib handles, session paths, or authorization secrets.
 */
data class ChannelMessage(
    val accountUserId: Long,
    val chatId: Long,
    val messageId: Long,
    val channelTitle: String,
    val channelUsername: String? = null,
    val text: String,
    val timestampEpochSeconds: Long,
    val messageLink: String? = null,
    val contentType: MessageContentType = MessageContentType.TEXT
) {
    fun eventKeyFor(automationId: String): String =
        "$accountUserId:$chatId:$messageId:$automationId"
}

sealed interface TelegramAuthState {
    data object Uninitialized : TelegramAuthState
    data object MissingApiCredentials : TelegramAuthState
    data object WaitingTdlibParameters : TelegramAuthState
    data object WaitingPhoneNumber : TelegramAuthState
    data class WaitingCode(
        val phoneNumberMasked: String,
        val codeLength: Int? = null
    ) : TelegramAuthState
    data class WaitingPassword(
        val passwordHint: String = "",
        val hasRecoveryEmail: Boolean = false
    ) : TelegramAuthState
    data class Ready(val account: TelegramAccount) : TelegramAuthState
    data object LoggingOut : TelegramAuthState
    data object Closed : TelegramAuthState
    data class Error(val message: String, val recoverable: Boolean = true) : TelegramAuthState
}

enum class TelegramConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTING_TO_PROXY,
    UPDATING,
    READY
}

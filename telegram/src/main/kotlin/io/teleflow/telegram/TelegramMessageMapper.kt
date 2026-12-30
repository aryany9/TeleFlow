package io.teleflow.telegram

import io.teleflow.core.models.ChannelMessage
import io.teleflow.core.models.MessageContentType
import io.teleflow.core.models.TelegramChannel
import org.drinkless.tdlib.TdApi

/**
 * Pure mapper converting TDLib messages and channel metadata into sanitized [ChannelMessage] events.
 * Zero TDLib handles or sensitive auth fields ever leave this mapper.
 */
object TelegramMessageMapper {

    /**
     * Extracts text or media caption from supported V1 TDLib message content types.
     * Returns null for unsupported message types (stickers, voice without caption, service msgs).
     */
    fun extractContent(content: TdApi.MessageContent?): Pair<String, MessageContentType>? = when (content) {
        is TdApi.MessageText -> {
            val text = content.text?.text?.trim().orEmpty()
            if (text.isNotEmpty()) text to MessageContentType.TEXT else null
        }
        is TdApi.MessagePhoto -> {
            val caption = content.caption?.text?.trim().orEmpty()
            if (caption.isNotEmpty()) caption to MessageContentType.CAPTION_PHOTO else null
        }
        is TdApi.MessageVideo -> {
            val caption = content.caption?.text?.trim().orEmpty()
            if (caption.isNotEmpty()) caption to MessageContentType.CAPTION_VIDEO else null
        }
        is TdApi.MessageDocument -> {
            val caption = content.caption?.text?.trim().orEmpty()
            if (caption.isNotEmpty()) caption to MessageContentType.CAPTION_DOCUMENT else null
        }
        is TdApi.MessageAudio -> {
            val caption = content.caption?.text?.trim().orEmpty()
            if (caption.isNotEmpty()) caption to MessageContentType.CAPTION_AUDIO else null
        }
        is TdApi.MessageAnimation -> {
            val caption = content.caption?.text?.trim().orEmpty()
            if (caption.isNotEmpty()) caption to MessageContentType.CAPTION_OTHER else null
        }
        else -> null
    }

    /**
     * Builds a best-effort Telegram link from channel metadata and TDLib message ID.
     * TDLib encodes server message IDs in the upper bits: `serverMsgId = tdlibMsgId shr 20`.
     */
    fun buildMessageLink(
        chatId: Long,
        channelUsername: String?,
        tdlibMessageId: Long
    ): String? {
        val serverMessageId = tdlibMessageId shr 20
        if (serverMessageId <= 0L) return null

        val cleanUsername = channelUsername?.trim()?.removePrefix("@").orEmpty()
        if (cleanUsername.isNotEmpty()) {
            return "https://t.me/$cleanUsername/$serverMessageId"
        }

        // Supergroup/channel chat IDs in TDLib use the -100<id> convention.
        val chatIdStr = chatId.toString()
        if (chatIdStr.startsWith("-100") && chatIdStr.length > 4) {
            val internalId = chatIdStr.removePrefix("-100")
            return "https://t.me/c/$internalId/$serverMessageId"
        }
        return null
    }

    /**
     * Maps a raw [TdApi.Message] to a sanitized [ChannelMessage], returning null if it should not
     * trigger V1 channel automations (non-channel, unsupported content, or empty text).
     */
    fun mapChannelMessage(
        accountUserId: Long,
        message: TdApi.Message,
        channel: TelegramChannel?
    ): ChannelMessage? {
        if (channel == null && !message.isChannelPost) return null
        val (text, contentType) = extractContent(message.content) ?: return null
        val channelTitle = channel?.title ?: "Channel ${message.chatId}"
        val channelUsername = channel?.username
        return ChannelMessage(
            accountUserId = accountUserId,
            chatId = message.chatId,
            messageId = message.id,
            channelTitle = channelTitle,
            channelUsername = channelUsername,
            text = text,
            timestampEpochSeconds = message.date.toLong(),
            messageLink = buildMessageLink(message.chatId, channelUsername, message.id),
            contentType = contentType
        )
    }

    fun extractPrimaryUsername(usernames: TdApi.Usernames?): String? {
        val active = usernames?.activeUsernames
        if (active != null && active.isNotEmpty()) {
            return active[0].takeIf { it.isNotBlank() }
        }
        return usernames?.editableUsername?.takeIf { it.isNotBlank() }
    }
}

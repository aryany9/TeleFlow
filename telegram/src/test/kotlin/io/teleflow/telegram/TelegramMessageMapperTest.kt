package io.teleflow.telegram

import io.teleflow.core.models.MessageContentType
import io.teleflow.core.models.TelegramChannel
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TelegramMessageMapperTest {

    @Test
    fun mapsPublicChannelTextMessageAndLink() {
        val channel = TelegramChannel(
            chatId = -1001234567890L,
            title = "Deals Hub",
            username = "dealshub",
            isPrivate = false
        )
        val msg = TdApi.Message().apply {
            id = 42L shl 20
            chatId = channel.chatId
            date = 1_735_000_000
            isChannelPost = true
            content = TdApi.MessageText(TdApi.FormattedText("Flash loot deal!", null), null, null)
        }
        val mapped = TelegramMessageMapper.mapChannelMessage(7L, msg, channel)
        assertNotNull(mapped)
        assertEquals("Flash loot deal!", mapped!!.text)
        assertEquals(MessageContentType.TEXT, mapped.contentType)
        assertEquals("https://t.me/dealshub/42", mapped.messageLink)
    }

    @Test
    fun mapsPrivateChannelMediaCaptionLink() {
        val channel = TelegramChannel(
            chatId = -100987654321L,
            title = "Private Drops",
            username = null,
            isPrivate = true
        )
        val msg = TdApi.Message().apply {
            id = 15L shl 20
            chatId = channel.chatId
            date = 1_735_000_123
            isChannelPost = true
            content = TdApi.MessagePhoto(null, null, TdApi.FormattedText("Photo loot caption", null), false, false, false)
        }
        val mapped = TelegramMessageMapper.mapChannelMessage(99L, msg, channel)
        assertNotNull(mapped)
        assertEquals("Photo loot caption", mapped!!.text)
        assertEquals(MessageContentType.CAPTION_PHOTO, mapped.contentType)
        assertEquals("https://t.me/c/987654321/15", mapped.messageLink)
    }

    @Test
    fun ignoresNonChannelMessagesAndEmptyCaptions() {
        val msg = TdApi.Message().apply {
            id = 5L shl 20
            chatId = 12345L
            isChannelPost = false
            content = TdApi.MessageText(TdApi.FormattedText("Direct message", null), null, null)
        }
        assertNull(TelegramMessageMapper.mapChannelMessage(1L, msg, null))

        val emptyCaption = TdApi.MessagePhoto(null, null, TdApi.FormattedText("   ", null), false, false, false)
        assertNull(TelegramMessageMapper.extractContent(emptyCaption))
    }
}

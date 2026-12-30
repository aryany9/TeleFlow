package io.teleflow.core.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {

    @Test
    fun channelMatchingRespectsSelectionMode() {
        val all = Automation(
            id = "a1",
            name = "All",
            script = "def on_message(event, app): pass",
            channelSelectionMode = ChannelSelectionMode.ALL_SUBSCRIBED
        )
        assertTrue(all.matchesChannel(-100123456L))

        val selected = all.copy(
            channelSelectionMode = ChannelSelectionMode.SELECTED_CHANNELS,
            selectedChannelIds = setOf(-100111L, -100222L)
        )
        assertTrue(selected.matchesChannel(-100111L))
        assertFalse(selected.matchesChannel(-100999L))
    }

    @Test
    fun eventKeyIncludesAccountChatMessageAndAutomation() {
        val msg = ChannelMessage(
            accountUserId = 42L,
            chatId = -100555L,
            messageId = 1048576L,
            channelTitle = "Deals",
            text = "Loot drop" ,
            timestampEpochSeconds = 1_700_000_000L
        )
        assertEquals("42:-100555:1048576:auto-1", msg.eventKeyFor("auto-1"))
    }
}

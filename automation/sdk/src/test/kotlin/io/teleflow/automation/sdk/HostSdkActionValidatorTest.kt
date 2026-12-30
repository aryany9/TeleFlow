package io.teleflow.automation.sdk

import io.teleflow.core.models.ChannelMessage
import io.teleflow.core.models.SdkPermission
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostSdkActionValidatorTest {

    private val sampleMsg = ChannelMessage(
        accountUserId = 1L,
        chatId = -1001234L,
        messageId = 2097152L,
        channelTitle = "Tech Deals",
        channelUsername = "techdeals",
        text = "Huge loot discount today",
        timestampEpochSeconds = 1_700_000_000L,
        messageLink = "https://t.me/techdeals/2"
    )

    private class FakeSink : HostSdkActionSink {
        val notifications = mutableListOf<Pair<String, String>>()
        val matches = mutableListOf<Pair<String?, List<String>>>()

        override suspend fun onNotify(
            automationId: String,
            automationName: String,
            title: String,
            message: String
        ): SdkActionResult {
            notifications.add(title to message)
            return SdkActionResult(true)
        }

        override suspend fun onSaveMatch(
            automationId: String,
            automationName: String,
            sourceMessage: ChannelMessage,
            note: String?,
            tags: List<String>
        ): SdkActionResult {
            matches.add(note to tags)
            return SdkActionResult(true)
        }
    }

    @Test
    fun deniesCapabilitiesWhenPermissionMissing() = runTest {
        val sink = FakeSink()
        val validator = HostSdkActionValidator(
            automationId = "auto1",
            automationName = "Test",
            sourceMessage = sampleMsg,
            grantedPermissions = setOf(SdkPermission.LOG),
            sink = sink
        )
        assertFalse(validator.handleNotify("Alert", "hi").accepted)
        assertFalse(validator.handleSaveMatch("note", listOf("loot")).accepted)
        assertTrue(validator.handleLog("allowed", "INFO").accepted)
        assertTrue(sink.notifications.isEmpty())
        assertTrue(sink.matches.isEmpty())
    }

    @Test
    fun enforcesPerExecutionRateLimits() = runTest {
        val sink = FakeSink()
        val validator = HostSdkActionValidator(
            automationId = "auto1",
            automationName = "Test",
            sourceMessage = sampleMsg,
            grantedPermissions = SdkPermission.defaultV1Set,
            sink = sink,
            maxNotificationsPerExecution = 2,
            maxSavesPerExecution = 1
        )
        assertTrue(validator.handleNotify("A", "1").accepted)
        assertTrue(validator.handleNotify("B", "2").accepted)
        assertFalse(validator.handleNotify("C", "3").accepted)
        assertEquals(2, validator.notificationsSent)

        assertTrue(validator.handleSaveMatch("first", listOf("a", "a", "b")).accepted)
        assertFalse(validator.handleSaveMatch("second", emptyList()).accepted)
        assertEquals(1, validator.matchesSaved)
        assertEquals(listOf("a", "b"), sink.matches.first().second)
    }

    @Test
    fun redactsSensitiveValuesInsideScriptLogs() {
        val sink = FakeSink()
        val validator = HostSdkActionValidator(
            automationId = "auto1",
            automationName = "Test",
            sourceMessage = sampleMsg,
            grantedPermissions = setOf(SdkPermission.LOG),
            sink = sink
        )
        assertTrue(validator.handleLog("token=supersecret123", "warn").accepted)
        val entry = validator.getLogs().first()
        assertTrue(entry.startsWith("[WARN]"))
        assertFalse(entry.contains("supersecret123"))
    }
}

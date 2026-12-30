package io.teleflow.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactionUtilsTest {

    @Test
    fun masksPhoneNumberPreservingEdges() {
        val masked = RedactionUtils.maskPhoneNumber("+919876543210")
        assertTrue(masked.startsWith("+91"))
        assertTrue(masked.endsWith("10"))
        assertFalse(masked.contains("98765432"))
    }

    @Test
    fun redactsHexSecretsAndKeyValuePairs() {
        val raw = "auth failed api_hash=0123456789abcdef0123456789abcdef password=secret otp=123456"
        val redacted = RedactionUtils.redactForLog(raw)
        assertFalse(redacted.contains("0123456789abcdef0123456789abcdef"))
        assertFalse(redacted.contains("secret"))
        assertFalse(redacted.contains("123456"))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun sanitizeSingleLineStripsNewlinesAndClamps() {
        assertEquals("hello world", RedactionUtils.sanitizeSingleLine("hello\n\tworld\r\n", 50))
        assertEquals("12345", RedactionUtils.sanitizeSingleLine("123456789", 5))
    }
}

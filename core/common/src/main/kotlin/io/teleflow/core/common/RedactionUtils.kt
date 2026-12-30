package io.teleflow.core.common

object RedactionUtils {
    private val phoneRegex = Regex("""\+?\d[\d\s\-()]{6,}\d""")
    private val hexSecretRegex = Regex("""\b[a-fA-F0-9]{32,64}\b""")
    private val otpLikeRegex = Regex("""\b\d{5,6}\b""")

    fun maskPhoneNumber(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.length < 4) return "***"
        val prefix = if (raw.trimStart().startsWith("+")) "+${digits.take(2)}" else digits.take(2)
        val suffix = digits.takeLast(2)
        val hiddenCount = (digits.length - 4).coerceAtLeast(3)
        return "$prefix${"*".repeat(hiddenCount)}$suffix"
    }

    fun redactForLog(input: String, maxLength: Int = 300): String {
        val redacted = input
            .replace(hexSecretRegex, "[REDACTED_HEX]")
            .replace(phoneRegex) { match -> maskPhoneNumber(match.value) }
            .replace(Regex("""(?i)(api_hash|password|otp|code|token|key)\s*[:=]\s*\S+""")) { m ->
                val keyName = m.groupValues[1]
                "$keyName=[REDACTED]"
            }
        return if (redacted.length > maxLength) redacted.take(maxLength) + "…" else redacted
    }

    fun sanitizeSingleLine(input: String, maxLength: Int): String {
        val cleaned = input.replace(Regex("""[\r\n\t]+"""), " ").trim()
        return if (cleaned.length > maxLength) cleaned.take(maxLength) else cleaned
    }

    fun looksLikeOtpOnly(input: String): Boolean = otpLikeRegex.matches(input.trim())
}

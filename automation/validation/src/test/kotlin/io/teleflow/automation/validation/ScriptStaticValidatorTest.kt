package io.teleflow.automation.validation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptStaticValidatorTest {

    @Test
    fun acceptsValidLootFinderScript() {
        val script = """
            import re

            def on_message(event, app):
                if "loot" in event.text.casefold():
                    app.notify(title="Loot!", message=event.text)
                    app.save_match(event=event, note="matched")
                    app.log("found")
        """.trimIndent()
        val result = ScriptStaticValidator.validate(script)
        assertTrue("Expected valid script, got: ${result.issues}", result.isValid)
        assertTrue("re" in result.detectedImports)
    }

    @Test
    fun rejectsMissingHandler() {
        val result = ScriptStaticValidator.validate("x = 1\nprint(x)\n")
        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.message.contains("on_message") })
    }

    @Test
    fun rejectsWrongHandlerArity() {
        val result = ScriptStaticValidator.validate("def on_message(event):\n    pass\n")
        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.message.contains("2 parameters") })
    }

    @Test
    fun rejectsBlockedImportsAndDangerousCalls() {
        val script = """
            import os
            from socket import socket
            def on_message(event, app):
                eval("1+1")
                open("/etc/passwd")
        """.trimIndent()
        val result = ScriptStaticValidator.validate(script)
        assertFalse(result.isValid)
        assertTrue(result.errors.size >= 4)
    }

    @Test
    fun rejectsDunderEscapeAttempts() {
        val script = """
            def on_message(event, app):
                x = "".__class__.__subclasses__()
        """.trimIndent()
        val result = ScriptStaticValidator.validate(script)
        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.message.contains("__subclasses__") })
    }

    @Test
    fun rejectsUnbalancedBrackets() {
        val script = """
            def on_message(event, app):
                app.log("oops"
        """.trimIndent()
        val result = ScriptStaticValidator.validate(script)
        assertFalse(result.isValid)
    }

    @Test
    fun rejectsOversizedScript() {
        val big = "def on_message(event, app):\n    pass\n" + "#".repeat(70_000)
        val result = ScriptStaticValidator.validate(big)
        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.message.contains("size") })
    }
}

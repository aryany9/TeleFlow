package io.teleflow.automation.validation

import io.teleflow.core.common.TeleFlowConstants
import io.teleflow.core.models.ScriptValidationIssue
import io.teleflow.core.models.ScriptValidationIssue.Severity
import io.teleflow.core.models.ScriptValidationResult

/**
 * Pure Kotlin static pre-validator for pasted Python scripts.
 *
 * Performs fast UI/save-time checks before sending code to the isolated Python AST validator:
 * - Maximum byte size
 * - Presence and signature of `def on_message(event, app):`
 * - Balanced parentheses/brackets/braces (outside strings and comments)
 * - Import allowlist check (defense-in-depth only)
 * - Warning/rejection of known dangerous builtins and dunder escapes
 *
 * IMPORTANT: Static validation is NOT a security sandbox.
 * Runtime isolation is enforced by the separate Android isolated process + Binder capability guard.
 */
object ScriptStaticValidator {

    val ALLOWED_STDLIB_MODULES: Set<String> = setOf(
        "re", "json", "math", "datetime", "time", "decimal", "fractions",
        "statistics", "string", "textwrap", "unicodedata", "collections",
        "itertools", "functools", "operator", "copy", "enum", "dataclasses",
        "typing", "hashlib", "hmac", "base64", "urllib.parse"
    )

    val BLOCKED_MODULES: Set<String> = setOf(
        "os", "sys", "subprocess", "socket", "ssl", "http", "urllib.request",
        "ftplib", "smtplib", "ctypes", "cffi", "importlib", "runpy", "pkgutil",
        "pathlib", "shutil", "tempfile", "glob", "io", "builtins", "inspect",
        "gc", "threading", "multiprocessing", "signal", "resource",
        "java", "android", "chaquopy", "com"
    )

    private val BLOCKED_CALL_REGEX = Regex(
        """\b(eval|exec|compile|open|__import__|input|breakpoint|globals|locals|vars|delattr|setattr)\s*\("""
    )
    private val DUNDER_ESCAPE_REGEX = Regex(
        """__(subclasses|bases|mro|globals|builtins|code|closure|dict|loader|spec)__"""
    )
    private val IMPORT_REGEX = Regex("""^\s*import\s+(.+)$""")
    private val FROM_IMPORT_REGEX = Regex("""^\s*from\s+([A-Za-z_][A-Za-z0-9_.]*)\s+import\s+(.+)$""")
    private val HANDLER_REGEX = Regex("""^\s*def\s+on_message\s*\(([^)]*)\)\s*(?:->[^:]+)?\s*:""")

    fun validate(
        script: String,
        maxBytes: Int = TeleFlowConstants.DEFAULT_MAX_SCRIPT_BYTES
    ): ScriptValidationResult {
        val issues = mutableListOf<ScriptValidationIssue>()
        val detectedImports = mutableListOf<String>()

        if (script.isBlank()) {
            return ScriptValidationResult(
                isValid = false,
                issues = listOf(ScriptValidationIssue(null, "Script cannot be empty."))
            )
        }

        val byteSize = script.toByteArray(Charsets.UTF_8).size
        if (byteSize > maxBytes) {
            issues.add(
                ScriptValidationIssue(
                    line = null,
                    message = "Script exceeds maximum allowed size ($byteSize bytes > $maxBytes bytes)."
                )
            )
        }

        var foundHandler = false
        var handlerHasValidArity = false

        val lines = script.lines()
        lines.forEachIndexed { idx, rawLine ->
            val lineNum = idx + 1
            val stripped = stripInlineComment(rawLine)
            if (stripped.isBlank()) return@forEachIndexed

            // Check handler definition.
            HANDLER_REGEX.find(stripped)?.let { match ->
                foundHandler = true
                val params = match.groupValues[1]
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                if (params.size == 2) {
                    handlerHasValidArity = true
                } else {
                    issues.add(
                        ScriptValidationIssue(
                            line = lineNum,
                            message = "on_message must accept exactly 2 parameters: def on_message(event, app):"
                        )
                    )
                }
            }

            // Check import statements.
            FROM_IMPORT_REGEX.find(stripped)?.let { match ->
                val moduleName = match.groupValues[1].trim()
                detectedImports.add(moduleName)
                checkImportModule(moduleName, lineNum, issues)
            } ?: IMPORT_REGEX.find(stripped)?.let { match ->
                val names = match.groupValues[1].split(",").map { part ->
                    part.trim().substringBefore(" as ").trim()
                }.filter { it.isNotEmpty() }
                names.forEach { moduleName ->
                    detectedImports.add(moduleName)
                    checkImportModule(moduleName, lineNum, issues)
                }
            }

            // Defense-in-depth checks for dangerous calls and dunder escapes.
            val codeOnly = stripQuotedStrings(stripped)
            BLOCKED_CALL_REGEX.find(codeOnly)?.let { match ->
                issues.add(
                    ScriptValidationIssue(
                        line = lineNum,
                        message = "Disallowed call '${match.groupValues[1]}()' is restricted by TeleFlow security policy."
                    )
                )
            }
            DUNDER_ESCAPE_REGEX.find(codeOnly)?.let { match ->
                issues.add(
                    ScriptValidationIssue(
                        line = lineNum,
                        message = "Disallowed introspection attribute '${match.value}' is restricted by TeleFlow security policy."
                    )
                )
            }
        }

        if (!foundHandler) {
            issues.add(
                ScriptValidationIssue(
                    line = null,
                    message = "Missing required entry point: define `def on_message(event, app):`."
                )
            )
        } else if (!handlerHasValidArity && issues.none { it.message.contains("on_message must accept") }) {
            issues.add(
                ScriptValidationIssue(
                    line = null,
                    message = "Handler `on_message` must accept exactly 2 parameters: `(event, app)`."
                )
            )
        }

        checkBracketBalance(script, issues)

        return ScriptValidationResult(
            isValid = issues.none { it.severity == Severity.ERROR },
            issues = issues,
            detectedImports = detectedImports.distinct(),
            sdkVersion = TeleFlowConstants.PYTHON_SDK_VERSION
        )
    }

    private fun checkImportModule(
        moduleName: String,
        lineNum: Int,
        issues: MutableList<ScriptValidationIssue>
    ) {
        val root = moduleName.substringBefore(".")
        if (moduleName in ALLOWED_STDLIB_MODULES || root in ALLOWED_STDLIB_MODULES) {
            return
        }
        if (moduleName in BLOCKED_MODULES || root in BLOCKED_MODULES) {
            issues.add(
                ScriptValidationIssue(
                    line = lineNum,
                    message = "Import '$moduleName' is blocked. Network, filesystem, process, and Java/Android bridge modules are forbidden in V1."
                )
            )
        } else {
            issues.add(
                ScriptValidationIssue(
                    line = lineNum,
                    message = "Import '$moduleName' is not in the TeleFlow SDK 1.0 allowlist."
                )
            )
        }
    }

    private fun checkBracketBalance(script: String, issues: MutableList<ScriptValidationIssue>) {
        val stack = ArrayDeque<Pair<Char, Int>>()
        val openers = mapOf(')' to '(', ']' to '[', '}' to '{')
        var inSingle = false
        var inDouble = false
        var escaped = false
        var inComment = false
        var line = 1

        for (ch in script) {
            if (ch == '\n') {
                line++
                inComment = false
                escaped = false
                continue
            }
            if (inComment) continue
            if (escaped) {
                escaped = false
                continue
            }
            if ((inSingle || inDouble) && ch == '\\') {
                escaped = true
                continue
            }
            if (ch == '\'' && !inDouble) {
                inSingle = !inSingle
                continue
            }
            if (ch == '"' && !inSingle) {
                inDouble = !inDouble
                continue
            }
            if (inSingle || inDouble) continue
            if (ch == '#') {
                inComment = true
                continue
            }

            when (ch) {
                '(', '[', '{' -> stack.addLast(ch to line)
                ')', ']', '}' -> {
                    val expected = openers[ch]
                    if (stack.isEmpty() || stack.last().first != expected) {
                        issues.add(ScriptValidationIssue(line, "Unmatched closing '$ch'."))
                        return
                    }
                    stack.removeLast()
                }
            }
        }
        if (stack.isNotEmpty()) {
            val (unclosed, unclosedLine) = stack.last()
            issues.add(ScriptValidationIssue(unclosedLine, "Unclosed '$unclosed'."))
        }
    }

    private fun stripInlineComment(line: String): String {
        var inSingle = false
        var inDouble = false
        var escaped = false
        for (i in line.indices) {
            val ch = line[i]
            if (escaped) {
                escaped = false
                continue
            }
            if ((inSingle || inDouble) && ch == '\\') {
                escaped = true
                continue
            }
            if (ch == '\'' && !inDouble) inSingle = !inSingle
            else if (ch == '"' && !inSingle) inDouble = !inDouble
            else if (ch == '#' && !inSingle && !inDouble) return line.substring(0, i)
        }
        return line
    }

    private fun stripQuotedStrings(line: String): String {
        return line
            .replace(Regex("""\"(?:\\.|[^\"\\])*\""""), "\"\"")
            .replace(Regex("""'(?:\\.|[^'\\])*'"""), "''")
    }
}

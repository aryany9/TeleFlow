package io.teleflow.automation.isolation

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import io.teleflow.automation.sdk.HostSdkActionValidator
import io.teleflow.automation.sdk.SandboxExecutor
import io.teleflow.automation.sdk.ScriptExecutionOutcome
import io.teleflow.automation.sdk.ScriptExecutionRequest
import io.teleflow.automation.sdk.SdkEventPayload
import io.teleflow.automation.validation.ScriptStaticValidator
import io.teleflow.core.common.AppDispatchers
import io.teleflow.core.common.RedactionUtils
import io.teleflow.core.models.RuntimeIsolationStatus
import io.teleflow.core.models.ScriptValidationIssue
import io.teleflow.core.models.ScriptValidationResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

/**
 * Host-side client communicating exclusively via [IPythonSandboxService] Binder IPC.
 *
 * Guarantees:
 * - Never executes user Python inside the main application process.
 * - Enforces hard execution timeouts and terminates/unbinds the isolated worker on timeout.
 * - Validates every capability callback on the host side via [HostSdkActionValidator].
 */
class SandboxClient(
    private val context: Context,
    private val dispatchers: AppDispatchers
) : SandboxExecutor {

    private val bindMutex = Mutex()

    @Volatile
    private var service: IPythonSandboxService? = null

    @Volatile
    private var activeConnection: ServiceConnection? = null

    @Volatile
    private var isolationStatus: RuntimeIsolationStatus = RuntimeIsolationStatus.RUNTIME_NOT_INITIALIZED

    @Volatile
    private var lastDiagnostic: String = isolationStatus.detail

    override fun getIsolationStatus(): RuntimeIsolationStatus = isolationStatus

    fun getLastDiagnostic(): String = lastDiagnostic

    suspend fun probeRuntime(): RuntimeIsolationStatus = withContext(dispatchers.io) {
        val svc = ensureBound() ?: return@withContext RuntimeIsolationStatus.RUNTIME_ERROR.also {
            isolationStatus = it
            lastDiagnostic = "Failed to bind IsolatedPythonService."
        }
        runCatching {
            val json = JSONObject(svc.probeIsolation())
            val code = json.optString("statusCode", RuntimeIsolationStatus.RUNTIME_ERROR.name)
            val parsed = runCatching { RuntimeIsolationStatus.valueOf(code) }
                .getOrDefault(RuntimeIsolationStatus.RUNTIME_ERROR)
            isolationStatus = parsed
            lastDiagnostic = json.optString("detail", parsed.detail)
            parsed
        }.getOrElse { err ->
            isolationStatus = RuntimeIsolationStatus.RUNTIME_ERROR
            lastDiagnostic = "Isolation probe failed: ${RedactionUtils.redactForLog(err.message ?: "unknown")}"
            RuntimeIsolationStatus.RUNTIME_ERROR
        }
    }

    override suspend fun validateScript(script: String): ScriptValidationResult = withContext(dispatchers.io) {
        // Always run fast static validation first.
        val localResult = ScriptStaticValidator.validate(script)
        if (!localResult.isValid) return@withContext localResult

        val svc = ensureBound() ?: return@withContext localResult
        runCatching {
            val raw = withTimeout(5_000L) { svc.validateScript(script) }
            parseValidationJson(raw)
        }.getOrElse { localResult }
    }

    override suspend fun execute(
        request: ScriptExecutionRequest,
        validator: HostSdkActionValidator
    ): ScriptExecutionOutcome = withContext(dispatchers.io) {
        val startMs = System.currentTimeMillis()
        val svc = ensureBound() ?: return@withContext ScriptExecutionOutcome(
            succeeded = false,
            durationMs = System.currentTimeMillis() - startMs,
            errorSummary = "Could not bind to isolated Python worker service.",
            isolationStatus = RuntimeIsolationStatus.RUNTIME_ERROR
        )

        val eventJson = encodeEvent(request.event)
        val bridge = object : ISdkHostBridge.Stub() {
            override fun notify(title: String, message: String): String {
                val res = runBlocking { validator.handleNotify(title, message) }
                return JSONObject().apply {
                    put("accepted", res.accepted)
                    put("error", res.error ?: JSONObject.NULL)
                }.toString()
            }

            override fun saveMatch(note: String?, tagsJson: String?): String {
                val tags = parseStringArray(tagsJson)
                val res = runBlocking { validator.handleSaveMatch(note, tags) }
                return JSONObject().apply {
                    put("accepted", res.accepted)
                    put("error", res.error ?: JSONObject.NULL)
                }.toString()
            }

            override fun log(message: String, level: String): String {
                val res = validator.handleLog(message, level)
                return JSONObject().apply {
                    put("accepted", res.accepted)
                    put("error", res.error ?: JSONObject.NULL)
                }.toString()
            }
        }

        try {
            val rawOutcome = withTimeout(request.timeoutMs) {
                svc.executeScript(request.script, eventJson, bridge)
            }
            val json = JSONObject(rawOutcome)
            val statusCode = json.optString("statusCode", isolationStatus.name)
            val parsedStatus = runCatching { RuntimeIsolationStatus.valueOf(statusCode) }
                .getOrDefault(isolationStatus)
            isolationStatus = parsedStatus
            ScriptExecutionOutcome(
                succeeded = json.optBoolean("succeeded", false),
                timedOut = false,
                durationMs = json.optLong("durationMs", System.currentTimeMillis() - startMs),
                notificationsSent = validator.notificationsSent,
                matchesSaved = validator.matchesSaved,
                scriptLogs = validator.getLogs(),
                errorSummary = json.optString("errorSummary").takeIf { it.isNotBlank() && it != "null" },
                isolationStatus = parsedStatus
            )
        } catch (_: TimeoutCancellationException) {
            // Hard-terminate isolated worker so runaway loops cannot keep consuming CPU.
            killAndUnbind()
            ScriptExecutionOutcome(
                succeeded = false,
                timedOut = true,
                durationMs = System.currentTimeMillis() - startMs,
                notificationsSent = validator.notificationsSent,
                matchesSaved = validator.matchesSaved,
                scriptLogs = validator.getLogs(),
                errorSummary = "Execution timed out after ${request.timeoutMs} ms; isolated worker terminated.",
                isolationStatus = isolationStatus
            )
        } catch (t: Throwable) {
            killAndUnbind()
            ScriptExecutionOutcome(
                succeeded = false,
                timedOut = false,
                durationMs = System.currentTimeMillis() - startMs,
                notificationsSent = validator.notificationsSent,
                matchesSaved = validator.matchesSaved,
                scriptLogs = validator.getLogs(),
                errorSummary = "Isolated worker error: ${RedactionUtils.redactForLog(t.message ?: t::class.java.simpleName)}",
                isolationStatus = RuntimeIsolationStatus.RUNTIME_ERROR
            )
        }
    }

    private suspend fun ensureBound(): IPythonSandboxService? = bindMutex.withLock {
        service?.let { if (it.asBinder().isBinderAlive) return@withLock it }

        val boundDeferred = CompletableDeferred<IPythonSandboxService?>()
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val proxy = IPythonSandboxService.Stub.asInterface(binder)
                service = proxy
                if (!boundDeferred.isCompleted) boundDeferred.complete(proxy)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                service = null
            }

            override fun onBindingDied(name: ComponentName?) {
                service = null
            }
        }
        activeConnection = conn
        val intent = Intent(context, IsolatedPythonService::class.java)
        val started = runCatching {
            context.bindService(intent, conn, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
        if (!started) {
            activeConnection = null
            return@withLock null
        }

        return@withLock try {
            withTimeout(5_000L) { boundDeferred.await() }
        } catch (_: TimeoutCancellationException) {
            unbindQuietly()
            null
        }
    }

    fun killAndUnbind() {
        runCatching { service?.terminateProcess() }
        unbindQuietly()
    }

    private fun unbindQuietly() {
        service = null
        val conn = activeConnection
        activeConnection = null
        if (conn != null) {
            runCatching { context.unbindService(conn) }
        }
    }

    private fun encodeEvent(event: SdkEventPayload): String = JSONObject().apply {
        put("text", event.text)
        put("chat_id", event.chatId)
        put("channel_title", event.channelTitle)
        put("channel_username", event.channelUsername ?: JSONObject.NULL)
        put("message_id", event.messageId)
        put("timestamp", event.timestampEpochSeconds)
        put("message_link", event.messageLink ?: JSONObject.NULL)
        put("content_type", event.contentType)
    }.toString()

    private fun parseValidationJson(raw: String): ScriptValidationResult {
        val json = JSONObject(raw)
        val issuesArr = json.optJSONArray("issues") ?: JSONArray()
        val issues = List(issuesArr.length()) { i ->
            val obj = issuesArr.getJSONObject(i)
            val line = if (obj.isNull("line")) null else obj.optInt("line")
            val severity = if (obj.optString("severity") == "WARNING") {
                ScriptValidationIssue.Severity.WARNING
            } else {
                ScriptValidationIssue.Severity.ERROR
            }
            ScriptValidationIssue(
                line = line,
                message = obj.optString("message"),
                severity = severity
            )
        }
        val importsArr = json.optJSONArray("detectedImports") ?: JSONArray()
        val imports = List(importsArr.length()) { i -> importsArr.optString(i) }
        return ScriptValidationResult(
            isValid = json.optBoolean("isValid", false),
            issues = issues,
            detectedImports = imports,
            sdkVersion = json.optString("sdkVersion", "1.0")
        )
    }

    private fun parseStringArray(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i -> arr.optString(i) }
        }.getOrDefault(emptyList())
    }
}

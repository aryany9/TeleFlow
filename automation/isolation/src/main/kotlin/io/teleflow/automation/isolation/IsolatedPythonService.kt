package io.teleflow.automation.isolation

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.Process
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import io.teleflow.automation.validation.ScriptStaticValidator
import io.teleflow.core.common.TeleFlowConstants
import io.teleflow.core.models.RuntimeIsolationStatus
import org.json.JSONArray
import org.json.JSONObject

/**
 * Android isolated service (`android:isolatedProcess="true"`) hosting the Python script boundary.
 *
 * Security invariants:
 * - Holds zero Android permissions and has no network or host-file access.
 * - Never receives Telegram session files, encryption keys, or TDLib objects.
 * - Never silently pretends CPython is sandboxed if isolated bootstrap fails; instead reports
 *   honest diagnostics through [IPythonSandboxService.probeIsolation].
 */
class IsolatedPythonService : Service() {

    @Volatile
    private var pythonStarted: Boolean = false

    @Volatile
    private var initError: String? = null

    @Synchronized
    private fun ensureRuntimeProbed() {
        if (pythonStarted || initError != null) return
        if (!IsolatedProcessCheck.isIsolatedProcess()) {
            initError = "Refusing to execute untrusted script outside android:isolatedProcess=\"true\"."
            return
        }
        try {
            val platform = IsolatedChaquopyPlatform(applicationContext)
            if (!platform.tryLoadNativeLibraries()) {
                initError = platform.diagnosticMessage
                    ?: "Native CPython libraries could not be loaded inside isolated process."
                return
            }
            if (!Python.isStarted()) {
                Python.start(platform)
            }
            // Verify shipped TeleFlow SDK modules are actually importable in this isolated process.
            val py = Python.getInstance()
            py.getModule("teleflow_runner")
            pythonStarted = true
        } catch (t: Throwable) {
            initError = "Isolated CPython bootstrap incomplete (${t::class.java.simpleName}: ${t.message ?: "requires read-only FD AssetFinder"})."
            pythonStarted = false
        }
    }

    private val binder = object : IPythonSandboxService.Stub() {

        override fun probeIsolation(): String {
            ensureRuntimeProbed()
            val isolated = IsolatedProcessCheck.isIsolatedProcess()
            val status = when {
                !isolated -> RuntimeIsolationStatus.RUNTIME_ERROR
                pythonStarted -> RuntimeIsolationStatus.ISOLATED_CHAQUOPY_ACTIVE
                else -> RuntimeIsolationStatus.ISOLATED_AST_UNAVAILABLE
            }
            val detail = when {
                pythonStarted -> "Isolated CPython initialized and teleflow_runner verified inside UID ${Process.myUid()}."
                !isolated -> "Service is NOT running in an isolated UID (uid=${Process.myUid()})."
                else -> initError ?: status.detail
            }
            return JSONObject().apply {
                put("isIsolated", isolated)
                put("uid", Process.myUid())
                put("pid", Process.myPid())
                put("pythonStarted", pythonStarted)
                put("statusCode", status.name)
                put("detail", detail)
            }.toString()
        }

        override fun validateScript(script: String): String {
            ensureRuntimeProbed()
            if (pythonStarted) {
                return runCatching {
                    val validator = Python.getInstance().getModule("teleflow_validator")
                    validator.callAttr("validate_script_json", script).toString()
                }.getOrElse {
                    staticValidationJson(script, note = "CPython AST fallback used: ${it.message}")
                }
            }
            return staticValidationJson(
                script = script,
                note = "Validated with Kotlin static pre-validator (isolated CPython AST bootstrap pending device verification)."
            )
        }

        override fun executeScript(
            script: String,
            eventJson: String,
            bridge: ISdkHostBridge
        ): String {
            ensureRuntimeProbed()
            if (!IsolatedProcessCheck.isIsolatedProcess()) {
                return JSONObject().apply {
                    put("succeeded", false)
                    put("durationMs", 0L)
                    put("statusCode", RuntimeIsolationStatus.RUNTIME_ERROR.name)
                    put("errorSummary", "Execution refused: worker is not running in android:isolatedProcess=\"true\".")
                }.toString()
            }

            if (!pythonStarted) {
                return JSONObject().apply {
                    put("succeeded", false)
                    put("durationMs", 0L)
                    put("statusCode", RuntimeIsolationStatus.ISOLATED_AST_UNAVAILABLE.name)
                    put(
                        "errorSummary",
                        "Isolated CPython runtime is not active yet: ${initError ?: "stock Chaquopy AndroidPlatform cannot access SharedPreferences/filesDir inside isolatedProcess"}. Execution refused rather than downgrading to main app process."
                    )
                }.toString()
            }

            return try {
                val py = Python.getInstance()
                val runner = py.getModule("teleflow_runner")
                val callbacks = BridgeCallbackAdapter(bridge)
                val notifyFn = PyObject.fromJava(callbacks).get("notify")
                val saveFn = PyObject.fromJava(callbacks).get("saveMatch")
                val logFn = PyObject.fromJava(callbacks).get("log")
                val rawResult = runner.callAttr(
                    "execute_script",
                    script,
                    eventJson,
                    notifyFn,
                    saveFn,
                    logFn
                ).toString()
                val json = JSONObject(rawResult)
                json.put("statusCode", RuntimeIsolationStatus.ISOLATED_CHAQUOPY_ACTIVE.name)
                json.toString()
            } catch (t: Throwable) {
                JSONObject().apply {
                    put("succeeded", false)
                    put("durationMs", 0L)
                    put("statusCode", RuntimeIsolationStatus.RUNTIME_ERROR.name)
                    put("errorSummary", "${t::class.java.simpleName}: ${t.message ?: "runtime failure"}")
                }.toString()
            }
        }

        override fun terminateProcess() {
            Process.killProcess(Process.myPid())
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    private fun staticValidationJson(script: String, note: String?): String {
        val result = ScriptStaticValidator.validate(script)
        val issuesArr = JSONArray()
        result.issues.forEach { issue ->
            issuesArr.put(
                JSONObject().apply {
                    put("line", issue.line ?: JSONObject.NULL)
                    put("severity", issue.severity.name)
                    put("message", issue.message)
                }
            )
        }
        if (note != null && result.isValid) {
            issuesArr.put(
                JSONObject().apply {
                    put("line", JSONObject.NULL)
                    put("severity", "WARNING")
                    put("message", note)
                }
            )
        }
        return JSONObject().apply {
            put("isValid", result.isValid)
            put("sdkVersion", TeleFlowConstants.PYTHON_SDK_VERSION)
            put("detectedImports", JSONArray(result.detectedImports))
            put("issues", issuesArr)
        }.toString()
    }

    private class BridgeCallbackAdapter(private val bridge: ISdkHostBridge) {
        fun notify(title: String, message: String): Boolean {
            val res = JSONObject(bridge.notify(title, message))
            return res.optBoolean("accepted", false)
        }

        fun saveMatch(note: String?, tags: List<String>?): Boolean {
            val tagsJson = JSONArray(tags.orEmpty()).toString()
            val res = JSONObject(bridge.saveMatch(note, tagsJson))
            return res.optBoolean("accepted", false)
        }

        fun log(message: String, level: String): Boolean {
            val res = JSONObject(bridge.log(message, level))
            return res.optBoolean("accepted", false)
        }
    }
}

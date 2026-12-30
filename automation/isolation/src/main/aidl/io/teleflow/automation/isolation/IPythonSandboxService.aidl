package io.teleflow.automation.isolation;

import io.teleflow.automation.isolation.ISdkHostBridge;

/**
 * Binder IPC contract from the host app process into the android:isolatedProcess="true"
 * Python runtime service. Only sanitized JSON event data and script text cross this boundary.
 */
interface IPythonSandboxService {
    /**
     * Returns JSON describing process isolation verification (isIsolated, uid, pid,
     * pythonStarted, statusCode, detail).
     */
    String probeIsolation();

    /**
     * Validates Python script syntax, handler signature, and import policy.
     * Returns JSON matching ScriptValidationResult.
     */
    String validateScript(String script);

    /**
     * Executes a validated user script against a sanitized JSON event payload.
     * SDK actions call back strictly through [bridge]. Returns JSON outcome.
     */
    String executeScript(String script, String eventJson, in ISdkHostBridge bridge);

    /**
     * Requests immediate termination of the isolated worker process (e.g., on timeout).
     */
    void terminateProcess();
}

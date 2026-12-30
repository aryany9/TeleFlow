package io.teleflow.core.models

/**
 * Monitoring service state and security isolation status reported across the UI.
 */
enum class RuntimeIsolationStatus(
    val label: String,
    val isHardwareVerifiedSandbox: Boolean,
    val detail: String
) {
    ISOLATED_CHAQUOPY_ACTIVE(
        label = "Isolated CPython Active",
        isHardwareVerifiedSandbox = true,
        detail = "Scripts are executing inside android:isolatedProcess=\"true\" with a verified Binder-only host boundary."
    ),
    ISOLATED_AST_UNAVAILABLE(
        label = "Isolated Process Bound (CPython Unverified)",
        isHardwareVerifiedSandbox = false,
        detail = "android:isolatedProcess=\"true\" Binder boundary is active, but stock Chaquopy AndroidPlatform requires SharedPreferences and filesDir which isolated processes cannot access. CPython execution inside the isolated process requires device verification of IsolatedChaquopyPlatform."
    ),
    RUNTIME_NOT_INITIALIZED(
        label = "Runtime Not Started",
        isHardwareVerifiedSandbox = false,
        detail = "The isolated Python worker has not been started yet."
    ),
    RUNTIME_ERROR(
        label = "Runtime Error",
        isHardwareVerifiedSandbox = false,
        detail = "The isolated worker failed to initialize or pass its isolation self-test."
    )
}

data class MonitoringState(
    val isServiceRunning: Boolean = false,
    val activeAutomationCount: Int = 0,
    val queuedEventCount: Int = 0,
    val droppedEventCount: Long = 0,
    val processedEventCount: Long = 0,
    val lastEventAtMs: Long? = null,
    val connectionState: TelegramConnectionState = TelegramConnectionState.DISCONNECTED,
    val isolationStatus: RuntimeIsolationStatus = RuntimeIsolationStatus.RUNTIME_NOT_INITIALIZED,
    val lastError: String? = null
)

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val scriptTimeoutMs: Long = 5_000L,
    val maxQueueSize: Int = 128,
    val maxScriptBytes: Int = 65_536,
    val maxLogRetentionCount: Int = 1_000,
    val darkThemePreference: ThemePreference = ThemePreference.SYSTEM,
    val customApiId: Int = 0,
    val customApiHash: String = ""
)

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK
}

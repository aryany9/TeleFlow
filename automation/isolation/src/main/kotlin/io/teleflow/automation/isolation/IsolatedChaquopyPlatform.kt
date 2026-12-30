package io.teleflow.automation.isolation

import android.content.Context
import android.os.Build
import android.os.Process
import com.chaquo.python.Python
import org.json.JSONObject
import java.io.File

/**
 * Feasibility prototype for bootstrapping Chaquopy CPython inside an Android
 * `android:isolatedProcess="true"` service.
 *
 * VERIFIED UPSTREAM BLOCKER (Phase 0/3 source inspection of Chaquopy AndroidPlatform.java):
 * - Stock `AndroidPlatform(context)` unconditionally calls `getSharedPreferences(...)`,
 *   which throws `SecurityException: Isolated process not allowed to call getSharedPreferences`.
 * - Stock `AndroidPlatform.getPath()` extracts bootstrap archives into `context.getFilesDir()`,
 *   and `java.android.initialize()` sets `HOME`/`TMPDIR`/`cacert.pem` under app-private directories
 *   that are denied to isolated UIDs (99000..99999) by POSIX DAC and SELinux.
 *
 * This custom [Python.Platform] avoids SharedPreferences and attempts initialization using
 * only read-only native library loading and process-accessible paths. It MUST be verified on
 * physical Android hardware / emulator before claiming CPython-in-isolatedProcess is production-ready.
 */
object IsolatedProcessCheck {
    const val FIRST_ISOLATED_UID = 99_000
    const val LAST_ISOLATED_UID = 99_999

    fun isIsolatedProcess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Process.isIsolated()
        } else {
            val appId = Process.myUid() % 100_000
            appId in FIRST_ISOLATED_UID..LAST_ISOLATED_UID
        }
    }
}

class IsolatedChaquopyPlatform(
    private val context: Context
) : Python.Platform() {

    private var bootstrapError: String? = null
    private var loadedNativeLibs = false

    val diagnosticMessage: String?
        get() = bootstrapError

    fun tryLoadNativeLibraries(): Boolean {
        return try {
            val buildJsonText = context.assets.open("chaquopy/build.json").bufferedReader().use { it.readText() }
            val buildJson = JSONObject(buildJsonText)
            val version = buildJson.getString("python_version")
            val versionMajor = version.substringBefore(".")

            for (suffix in listOf("chaquopy", "python")) {
                System.loadLibrary("crypto_$suffix")
                System.loadLibrary("ssl_$suffix")
                System.loadLibrary("sqlite3_$suffix")
            }
            System.loadLibrary("python$version")
            System.loadLibrary("python$versionMajor")
            System.loadLibrary("chaquopy_java")
            loadedNativeLibs = true
            true
        } catch (t: Throwable) {
            bootstrapError = "${t::class.java.simpleName}: ${t.message}"
            false
        }
    }

    override fun getPath(): String? {
        // An isolated process has no writable app-private filesDir.
        // We intentionally do NOT call context.getFilesDir() or getSharedPreferences() here.
        val procFdDir = File("/proc/self/fd")
        if (!procFdDir.exists()) {
            bootstrapError = "No accessible /proc/self/fd or writable isolated storage for PYTHONPATH."
        }
        return null
    }

    override fun onStart(py: Python) {
        if (!loadedNativeLibs) return
        // Do NOT call java.android.initialize(context, ...) because upstream importer.py
        // expects SharedPreferences and writable Context.getFilesDir() / getCacheDir().
        // Future hardware-verified iteration: pass read-only ParcelFileDescriptors from the
        // host for stdlib-common.imy, bootstrap.imy, and app.imy via IPythonSandboxService.
    }
}

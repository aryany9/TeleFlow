package io.teleflow.telegram

import android.content.Context
import android.os.Build
import io.teleflow.core.common.AppDispatchers
import io.teleflow.core.common.RedactionUtils
import io.teleflow.core.common.TeleFlowConstants
import io.teleflow.core.security.KeystoreKeyManager
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Owns the native TDLib [Client] lifecycle, local encrypted database directory, and update fan-out.
 *
 * Security notes:
 * - TDLib database lives strictly inside app-private [Context.getNoBackupFilesDir]/tdlib.
 * - Encryption key is generated and wrapped by [KeystoreKeyManager] (Android Keystore AES-256-GCM).
 * - Internal TDLib verbosity is clamped and errors are redacted before logging.
 */
class TdLibManager(
    private val context: Context,
    private val keyManager: KeystoreKeyManager,
    private val dispatchers: AppDispatchers
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val _updates = MutableSharedFlow<TdApi.Object>(
        replay = 0,
        extraBufferCapacity = 256
    )
    val updates: SharedFlow<TdApi.Object> = _updates.asSharedFlow()

    @Volatile
    private var client: Client? = null

    @Volatile
    private var isNativeLoaded = false

    @Volatile
    private var activeCredentials: TelegramApiCredentials? = null

    private val databaseDir: File
        get() = File(context.noBackupFilesDir, "tdlib_db")

    private val filesDir: File
        get() = File(context.noBackupFilesDir, "tdlib_files")

    @Synchronized
    fun ensureStarted(credentials: TelegramApiCredentials): Boolean {
        if (!credentials.isValid) return false
        activeCredentials = credentials
        if (client != null) return true

        if (!isNativeLoaded) {
            Client.setLogMessageHandler(1) { verbosityLevel, message ->
                // Never log secrets or raw phone numbers from TDLib native logs.
                if (verbosityLevel <= 1) {
                    RedactionUtils.redactForLog(message)
                }
            }
            System.loadLibrary("tdjni")
            isNativeLoaded = true
        }

        databaseDir.mkdirs()
        filesDir.mkdirs()

        client = Client.create(
            { obj ->
                if (obj != null) {
                    // Non-blocking emit onto buffered SharedFlow so TDLib's thread never stalls.
                    _updates.tryEmit(obj)
                }
            },
            { _ ->
                // Update exception handler — keep TDLib thread alive and redacted.
            },
            { _ ->
                // Default exception handler.
            }
        )
        return true
    }

    suspend fun sendTdlibParameters(): TdApi.Ok = withContext(dispatchers.io) {
        val creds = activeCredentials
            ?: throw IllegalStateException("Telegram API credentials have not been configured.")
        val encryptionKey = keyManager.getOrCreateTdlibDatabaseKey()
        val params = TdApi.SetTdlibParameters().apply {
            useTestDc = false
            databaseDirectory = databaseDir.absolutePath
            filesDirectory = filesDir.absolutePath
            databaseEncryptionKey = encryptionKey
            useFileDatabase = false
            useChatInfoDatabase = true
            useMessageDatabase = true
            useSecretChats = false
            apiId = creds.apiId
            apiHash = creds.apiHash
            systemLanguageCode = "en"
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".take(64)
            systemVersion = Build.VERSION.RELEASE ?: "Android"
            applicationVersion = TeleFlowConstants.APP_VERSION
        }
        send(params)
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun <T : TdApi.Object> send(function: TdApi.Function<T>): T {
        val currentClient = client
            ?: throw IllegalStateException("TDLib client is not initialized.")
        return suspendCancellableCoroutine { cont: CancellableContinuation<T> ->
            currentClient.send(
                function,
                { result ->
                    if (!cont.isActive) return@send
                    when (result) {
                        is TdApi.Error -> {
                            cont.resumeWithException(
                                TdLibException(result.code, RedactionUtils.redactForLog(result.message))
                            )
                        }
                        else -> {
                            cont.resume(result as T)
                        }
                    }
                },
                { throwable ->
                    if (cont.isActive) {
                        cont.resumeWithException(throwable)
                    }
                }
            )
        }
    }

    @Synchronized
    fun closeClient() {
        val existing = client
        client = null
        if (existing != null) {
            runCatching {
                existing.send(TdApi.Close()) { /* best-effort close */ }
            }
        }
    }

    suspend fun wipeLocalSessionFiles() = withContext(dispatchers.io) {
        closeClient()
        runCatching { databaseDir.deleteRecursively() }
        runCatching { filesDir.deleteRecursively() }
        keyManager.rotateAndWipeTdlibKey()
    }
}

class TdLibException(
    val code: Int,
    override val message: String
) : Exception("TDLib error $code: $message")

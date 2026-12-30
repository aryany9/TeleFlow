# Security Model & Isolation Findings

## Threat Model

All user-pasted Python scripts (including AI-generated code) are treated as **untrusted code**. We explicitly do **not** treat AST validation, import allowlists, or restricted builtins as a standalone security sandbox.

## Implemented Defences

1. **Compile-time module boundary**: `:automation:isolation` cannot depend on `:telegram`, `:core:database`, or `:core:security`.
2. **OS process isolation**: `IsolatedPythonService` is declared with `android:isolatedProcess="true"` and `android:exported="false"`, running under an isolated UID (`99000–99999`) with zero permissions, no network access, and no access to `/data/data/io.teleflow.app/`.
3. **Narrow AIDL Binder contract**: Only script text, sanitized `SdkEventPayload` JSON, and capability callbacks (`notify`, `saveMatch`, `log`) cross Binder IPC.
4. **Host-side enforcement**: `HostSdkActionValidator` verifies granted permissions, length caps, rate limits (max 3 notifications and 3 saved matches per event), and log redaction on every callback.
5. **TDLib database encryption**: 256-bit random DEK generated via `SecureRandom` and wrapped with Android Keystore (`AES/GCM/NoPadding`), stored in `noBackupFilesDir`.
6. **Backup exclusion**: `android:allowBackup="false"` and strict `data_extraction_rules.xml`.
7. **Timeout enforcement**: Hard coroutine timeout (default 5 seconds) kills and unbinds the isolated worker process via `terminateProcess()`.
8. **Defense-in-depth validation**: Static Kotlin validator + Python AST validator check script size, `on_message(event, app)` signature, allowlisted imports, blocked calls, and dunder introspection escapes.
9. **Privacy by default**: Full Telegram message contents are NOT written to execution logs; messages are persisted only when a script explicitly calls `app.save_match()`.

## Verified Chaquopy `isolatedProcess` Blocker (Honest Disclosure)

During Phase 0/3 source inspection of upstream Chaquopy (`AndroidPlatform.java` and `java/android/__init__.py`), we verified that:

- Stock `AndroidPlatform(context)` unconditionally calls `context.getSharedPreferences(...)`, which throws `SecurityException` inside an Android `isolatedProcess="true"` service.
- Stock `AndroidPlatform.getPath()` extracts `stdlib-common.imy`, `bootstrap.imy`, and `bootstrap-native/<abi>` into `context.getFilesDir()`, and `java.android.initialize()` sets `HOME`/`TMPDIR`/`cacert.pem` inside app-private directories denied to isolated UIDs.

### How TeleFlow Handles This

- TeleFlow **refuses to silently downgrade** by running untrusted Python inside the main application process.
- `IsolatedPythonService` probes whether `IsolatedChaquopyPlatform` can bootstrap CPython inside the isolated UID.
- If it cannot (until a read-only `ParcelFileDescriptor` / custom `AssetFinder` bootstrap is verified on Android hardware), it reports `RuntimeIsolationStatus.ISOLATED_AST_UNAVAILABLE` honestly in the Dashboard UI and refuses execution rather than exposing the main process.

### Path to Hardware-Verified Isolated CPython

1. In the host process, unpack Chaquopy's `stdlib-common.imy`, `bootstrap.imy`, and `app.imy` once into `noBackupFilesDir/python_assets/`.
2. Open read-only `ParcelFileDescriptor`s (`MODE_READ_ONLY`) and pass them over `IPythonSandboxService` during `initializeRuntime()`.
3. Provide a tiny custom Python meta-path `zipimport` / `ParcelFileDescriptor` loader in `IsolatedChaquopyPlatform.onStart()` that reads purely from `/proc/self/fd/<N>` without touching `SharedPreferences` or `filesDir`.
4. Run instrumented tests on a real arm64 Android device and x86_64 emulator verifying that `os.open("/data/data/io.teleflow.app/...", ...)` fails with `EACCES`, network sockets fail with `EACCES`, and `on_message(event, app)` executes end-to-end.

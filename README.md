# TeleFlow

**This is an unofficial application using the Telegram API.**

TeleFlow is an open-source, local-first Android automation platform. Connect your personal Telegram account via official TDLib (MTProto), browse channels you have already joined, paste custom Python scripts powered by **TeleFlow SDK 1.0**, and trigger local Android notifications or database matches when new messages arrive.

No cloud backend, VPS, subscription, BotFather bot, or channel admin access is required.

---

## Key Features (V1)

- **Personal Telegram Login via TDLib 1.8.73** (`io.github.tdlib-android:core:0.1.7`): Phone number, login code, 2FA password, logout, and Keystore-encrypted local TDLib database.
- **Channel Discovery & Filtering**: Monitor **all subscribed broadcast channels** or select specific public/private channels.
- **Independent Automations**: Create, edit, duplicate, delete, validate, start, pause, and stop automations independently.
- **Python SDK 1.0 (`on_message(event, app)`)**: Stable versioned contract with `app.notify()`, `app.save_match()`, and `app.log()`.
- **OS-Isolated Worker Boundary**: Untrusted scripts are routed strictly across AIDL Binder IPC to `IsolatedPythonService` (`android:isolatedProcess="true"`).
- **Local-First Storage**: Room database, DataStore preferences, zero telemetry, zero outbound message uploads, and `allowBackup="false"`.
- **Foreground Monitoring Service**: Single shared `specialUse` foreground service with a persistent notification and **Stop All** action. No auto-restart after reboot in V1.
- **Built-in Demo Template**: Ships with **Telegram Loot Finder** (inactive by default).

---

## Status Matrix

| Area | Status | Notes |
| --- | --- | --- |
| Modular Gradle Architecture | Implemented & Compiled | 11 modules separating core, Telegram, Python isolation, engine, monitoring, and UI |
| Jetpack Compose Material 3 UI | Implemented & Compiled | Onboarding, Auth, Dashboard, Automations, Channels, Editor, Logs/Matches, Settings |
| TDLib MTProto Integration | Implemented & Unit-Tested | Uses real `io.github.tdlib-android:core:0.1.7`; requires developer API credentials for live login testing |
| Python SDK 1.0 & AST Validator | Implemented & Unit-Tested | Tested directly on CPython 3.12 via `scripts/verify_python_sdk.py` |
| Isolated Process Boundary | Implemented; **CPython bootstrap pending hardware verification** | `android:isolatedProcess="true"` + AIDL Binder contract implemented; see [`docs/SECURITY.md`](docs/SECURITY.md) for the verified Chaquopy `AndroidPlatform` blocker |
| Foreground Service (`specialUse`) | Implemented | Manifest type, subtype property, `POST_NOTIFICATIONS` handling, Samsung battery guidance |
| Automated Device / Live Telegram E2E Tests | Deferred | No Android emulator/device or developer test Telegram account is present in the build VM |

---

## Building From Source

### Prerequisites

- JDK 17+ (JDK 21 supported)
- Android SDK with `platforms;android-35` and `build-tools;35.0.0`
- Python 3.12 on `PATH` (for Chaquopy bytecode/build integration)
- No local Android NDK required (`libtdjni.so` and CPython are prebuilt for `arm64-v8a` and `x86_64`)

### Configure Credentials

Copy `local.properties.example` to `local.properties` (untracked) and optionally provide your Telegram API credentials from `https://my.telegram.org/apps`:

```properties
sdk.dir=/opt/android-sdk
TELEGRAM_API_ID=123456
TELEGRAM_API_HASH=your_api_hash_here
```

You can also pass `TELEGRAM_API_ID` and `TELEGRAM_API_HASH` as environment variables, or enter them inside the app during sign-in. **Never commit real credentials.**

### Build & Test

```bash
# Run Python SDK 1.0 unit tests directly with CPython 3.12
python3 scripts/verify_python_sdk.py

# Run Kotlin JVM & Android unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

Debug APK output path:

```text
app/build/outputs/apk/debug/app-debug.apk
```

---

## Generating Scripts with AI Assistants

Ask Claude, Gemini, or ChatGPT to write an automation using [`docs/PYTHON_SDK.md`](docs/PYTHON_SDK.md). TeleFlow **never** sends your Telegram messages to any AI service automatically.

Example template (`Telegram Loot Finder`):

```python
def on_message(event, app):

    if "loot" in event.text.casefold():

        app.notify(
            title="Loot detected!",
            message=event.channel_title + "\n" + event.text
        )

        app.save_match(
            event=event,
            note="Keyword loot detected"
        )

        app.log("Matching message detected")
```

---

## Documentation

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Module layout, event pipeline, and delivery semantics
- [`docs/PYTHON_SDK.md`](docs/PYTHON_SDK.md) — Complete SDK 1.0 contract and AI-assistant prompt guide
- [`docs/TELEGRAM_SETUP.md`](docs/TELEGRAM_SETUP.md) — Obtaining API credentials, TDLib setup, and compliance notes
- [`docs/SECURITY.md`](docs/SECURITY.md) — Threat model, isolated-process findings, and honest limitations
- [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) — Contributor guidelines
- [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) — Dependency licenses and F-Droid notes

## License

Apache License 2.0. See [`LICENSE`](LICENSE) and [`NOTICE`](NOTICE).

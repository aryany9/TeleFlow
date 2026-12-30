# TeleFlow Architecture

## Module Graph

```text
:app (Compose Material 3 UI, Navigation, Manual DI Container)
 ├── :monitoring (MonitoringForegroundService, EventRouter, TeleFlowNotificationManager)
 ├── :automation:engine (AutomationEngine, AutomationRepository, DefaultTemplates)
 ├── :automation:isolation (Chaquopy 17.2.0 ONLY here, AIDL Binder IPC, IsolatedPythonService)
 ├── :telegram (TDLib 1.8.73 via io.github.tdlib-android:core:0.1.7)
 ├── :core:database (Room DB + Preferences DataStore)
 ├── :core:security (Android Keystore AES-256-GCM DB key wrapper, ScriptSecurityPolicy)
 ├── :core:common (Dispatchers, Clock, Constants, RedactionUtils)
 └── :core:models (Pure Kotlin immutable domain models)
```

Notice the compile-time security boundary: `:automation:isolation` has **no** dependency on `:telegram`, `:core:database`, or `:core:security`.

## Event Pipeline

```text
Telegram MTProto Servers
        │
        ▼
TDLib updateNewMessage (live, non-offline)
        │
        ▼
TelegramMessageMapper (sanitizes to ChannelMessage; drops unsupported media/empty captions)
        │
        ▼
EventRouter (never blocks TDLib native update thread)
        │
        ▼
Automation Channel Filter (ALL_SUBSCRIBED vs SELECTED_CHANNELS)
        │
        ▼
Room ProcessedEvent atomic claim (accountUserId:chatId:messageId:automationId)
        │
        ▼
Bounded FIFO Channel (capacity 128; drops counted explicitly under backpressure)
        │
        ▼
SandboxClient ──AIDL Binder IPC──▶ IsolatedPythonService (isolatedProcess="true")
        │                                    │
        │◀────────ISdkHostBridge─────────────┘ (notify / saveMatch / log)
        ▼
HostSdkActionValidator (permission check, rate limit, length cap, redaction)
        │
        ▼
TeleFlowNotificationManager / SavedMatch (Room) / AutomationExecution (Room)
```

## Delivery & Recovery Semantics

- **At-most-once per persisted event key**: Each `(accountUserId, chatId, messageId, automationId)` key is inserted with `OnConflictStrategy.IGNORE` before execution. Duplicate updates are skipped.
- **No exactly-once claim**: If the OS terminates the app between claiming the key and finishing script execution, that event is not automatically replayed.
- **No historical startup replay**: `UpdateNewMessage` items marked `isFromOffline == true` or dated before the live monitoring cutoff timestamp are skipped.
- **Disconnection handling**: TDLib handles reconnection automatically. Events that arrive after reconnecting as offline catch-up are intentionally skipped by default so old backlog alerts do not flood the user.
- **Cold-start honesty**: In V1, monitoring never auto-restarts on reboot or process death. Persisted `RUNNING` automations reconcile to `PAUSED` on cold start until the user explicitly taps Start.

## Foreground Service Classification

TeleFlow uses `android:foregroundServiceType="specialUse"` with `FOREGROUND_SERVICE_SPECIAL_USE` and `android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE`:

- `dataSync` was rejected because continuous event-driven channel monitoring is not a finite upload/download/backup job and Android 15+ enforces strict timeouts/restrictions.
- `remoteMessaging` was rejected because its official definition covers transferring text messages between user devices for messaging continuity.
- `specialUse` accurately describes a user-initiated persistent local automation monitor. **Distribution implication**: Google Play submissions require Play Console justification review for `specialUse`.

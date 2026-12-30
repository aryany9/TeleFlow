# Contributing to TeleFlow

Contributions are welcome under the Apache License 2.0.

## Guidelines

1. Keep Telegram integration (`:telegram`), Python isolation (`:automation:isolation`), engine (`:automation:engine`), and UI (`:app`) strictly decoupled.
2. Never add advertising, analytics, tracking, Firebase, or mandatory Google Play Services dependencies.
3. Never commit API credentials, phone numbers, session files, or keystores.
4. Preserve backward compatibility in `TeleFlow SDK 1.0`. Breaking changes require a new SDK major version.
5. Run both `python3 scripts/verify_python_sdk.py` and `./gradlew testDebugUnitTest assembleDebug` before opening a pull request.

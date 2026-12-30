# Third-Party Notices

TeleFlow uses the following open-source libraries. No advertising, analytics, tracking, Firebase, or proprietary cloud SDKs are included.

| Dependency | Version | License | Notes |
| --- | --- | --- | --- |
| TDLib (via `io.github.tdlib-android:core`) | `0.1.7` (TDLib `1.8.73`) | Boost Software License 1.0 (BSL-1.0) | Prebuilt Android JNI binaries (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`), 16 KB page-aligned |
| Chaquopy (`com.chaquo.python`) | `17.2.0` | MIT License | Open-source Android Python build plugin & runtime |
| CPython | `3.12` | Python Software Foundation License v2 | Bundled via Chaquopy for `arm64-v8a` and `x86_64` |
| Kotlin / Kotlin Coroutines | `2.0.21` / `1.9.0` | Apache License 2.0 | Language & async runtime |
| AndroidX Core / Lifecycle / Activity / Navigation | BOM/pinned in `gradle/libs.versions.toml` | Apache License 2.0 | Android Jetpack libraries |
| Jetpack Compose / Material 3 | BOM `2024.12.01` | Apache License 2.0 | UI framework |
| Room | `2.6.1` | Apache License 2.0 | Local SQLite database |
| DataStore Preferences | `1.1.1` | Apache License 2.0 | Local preferences storage |
| `org.json:json` | `20240303` | Public Domain / JSON License | Unit-test/JVM JSON utilities |
| JUnit | `4.13.2` | Eclipse Public License 1.0 | Test-only dependency |

### F-Droid Considerations

- `io.github.tdlib-android:core` ships prebuilt binaries from public CI (`https://github.com/AkashPriyadarshii/tdlib-android`). For strict F-Droid inclusion, contributors should verify reproducible source-build recipes for TDLib (`libtdjni.so`) and Chaquopy's CPython toolchain.
- Zero Google Play Services or Firebase dependencies are used.

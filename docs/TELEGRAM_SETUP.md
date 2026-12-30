# Telegram API & TDLib Setup

## Obtaining API Credentials

1. Visit [https://my.telegram.org/apps](https://my.telegram.org/apps) and log in with your developer Telegram account.
2. Create an application entry to receive your `api_id` (integer) and `api_hash` (hex string).
3. Put them in your untracked `local.properties` file (or pass them via environment variables):

```properties
TELEGRAM_API_ID=1234567
TELEGRAM_API_HASH=0123456789abcdef0123456789abcdef
```

**Never commit `local.properties` or real credentials to Git.**

## Native Library Packaging

TeleFlow depends on `io.github.tdlib-android:core:0.1.7` (TDLib `1.8.73`, Boost Software License 1.0), which bundles `libtdjni.so` built with Android NDK r27c and 16 KB ELF page alignment (`-Wl,-z,max-page-size=16384`). TeleFlow filters ABIs to `arm64-v8a` and `x86_64` to match Python 3.12 support.

## Testing With a Dedicated Test Account

For live integration testing:
- Use a developer-owned test phone number and a private test channel.
- Never require a user's primary account for automated test suites.

## Telegram API Compliance Checklist

- Unofficial disclosure displayed in onboarding, auth, settings, README, and `NOTICE`.
- No official Telegram logo or impersonation; launcher name is `TeleFlow`.
- No hiding, stripping, or interfering with official sponsored messages.
- No use of channel messages to train, fine-tune, or deploy AI/ML models.
- No automatic forwarding of monitored messages to any AI assistant or cloud service.
- No spam, mass messaging, or automated channel joining.

# TeleFlow Python Automation SDK 1.0

**SDK Version:** `1.0`  
**Runtime:** CPython `3.12` (via Chaquopy `17.2.0` on `arm64-v8a` and `x86_64`)

TeleFlow scripts are plain Python modules implementing a single entry point:

```python
def on_message(event, app):
    ...
```

## `event` Object (Immutable)

| Attribute | Type | Notes |
| --- | --- | --- |
| `event.text` | `str` | Message text or media caption |
| `event.chat_id` | `int` | TDLib chat ID (e.g. `-1001234567890`) |
| `event.channel_title` | `str` | Display title of the channel |
| `event.channel_username` | `Optional[str]` | Public username without `@`, or `None` for private channels |
| `event.message_id` | `int` | TDLib message identifier |
| `event.timestamp` | `int` | Unix epoch timestamp (seconds) |
| `event.message_link` | `Optional[str]` | Best-effort `https://t.me/...` link, or `None` |
| `event.content_type` | `str` | `text`, `photo_caption`, `video_caption`, `document_caption`, `audio_caption`, or `media_caption` |

## `app` Object (V1 Capabilities)

| Method | Required Permission | Behaviour |
| --- | --- | --- |
| `app.notify(title: str, message: str) -> bool` | `notify` | Requests a local Android notification (max 3 per event) |
| `app.save_match(event: Event, note: str = None, tags: list[str] = None) -> bool` | `save_match` | Stores the matching message in the local database (max 3 per event) |
| `app.log(message: str, level: str = "INFO") -> bool` | `log` | Appends a redacted execution log entry (`DEBUG`, `INFO`, `WARN`, `ERROR`) |

### Reserved Future Capabilities (NOT implemented in V1)

- `app.send_message()`
- `app.forward_message()`
- `app.http_request()`
- `app.get_channel()`
- `app.get_saved_matches()`
- `app.schedule()`
- `app.delete_match()`

## Allowed Standard Library Modules

`re`, `json`, `math`, `datetime`, `time`, `decimal`, `fractions`, `statistics`, `string`, `textwrap`, `unicodedata`, `collections`, `itertools`, `functools`, `operator`, `copy`, `enum`, `dataclasses`, `typing`, `hashlib`, `hmac`, `base64`, `urllib.parse`.

No arbitrary `pip` installs, filesystem access, network access, or Java/Android/TDLib imports are allowed.

## Examples

### 1. Telegram Loot Finder (Default Template)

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

### 2. Regex Price Drop Alert

```python
import re

def on_message(event, app):
    match = re.search(r"(₹|\$|Rs\.?)\s*(\d{2,4})\b", event.text, re.IGNORECASE)
    if match:
        price = int(match.group(2))
        if price <= 499:
            app.notify(
                title=f"Deal under 500 in {event.channel_title}",
                message=event.text
            )
            app.save_match(event=event, note=f"Price {price}", tags=["price-drop"])
            app.log(f"Matched price={price}", level="INFO")
```

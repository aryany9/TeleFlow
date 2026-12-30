"""TeleFlow Python Automation SDK (v1.0).

This module defines the stable, versioned public contract exposed to user scripts:
    def on_message(event, app):
        ...

Do NOT import TDLib, Android, or network modules inside user scripts.
All side effects go exclusively through the capability-validated `app` object.
"""

from dataclasses import dataclass
from typing import Iterable, Optional

SDK_VERSION = "1.0"


@dataclass(frozen=True)
class Event:
    """Sanitized, immutable snapshot of an incoming Telegram channel message."""

    text: str
    chat_id: int
    channel_title: str
    channel_username: Optional[str]
    message_id: int
    timestamp: int
    message_link: Optional[str]
    content_type: str = "text"


class AppCapabilityError(PermissionError):
    """Raised when the host process rejects an SDK capability call."""


class App:
    """Capability-gated host bridge provided to `on_message(event, app)`."""

    sdk_version = SDK_VERSION

    def __init__(self, notify_cb, save_match_cb, log_cb):
        self._notify_cb = notify_cb
        self._save_match_cb = save_match_cb
        self._log_cb = log_cb

    def notify(self, title: str, message: str) -> bool:
        """Request a local Android notification via the host-side validator."""
        if not isinstance(title, str) or not isinstance(message, str):
            raise TypeError("app.notify(title, message) requires string arguments.")
        return bool(self._notify_cb(title, message))

    def save_match(
        self,
        event: Event,
        note: Optional[str] = None,
        tags: Optional[Iterable[str]] = None,
    ) -> bool:
        """Persist a matching message record in the local TeleFlow database."""
        if not isinstance(event, Event):
            raise TypeError("app.save_match(event, ...) requires the Event object.")
        if note is not None and not isinstance(note, str):
            raise TypeError("note must be a string or None.")
        normalized_tags = []
        if tags is not None:
            if isinstance(tags, (str, bytes)):
                raise TypeError("tags must be an iterable of strings, not a single string.")
            for item in tags:
                if not isinstance(item, str):
                    raise TypeError("Each tag must be a string.")
                normalized_tags.append(item)
        return bool(self._save_match_cb(note, normalized_tags))

    def log(self, message: str, level: str = "INFO") -> bool:
        """Append a non-sensitive execution log entry."""
        if not isinstance(message, str):
            message = str(message)
        if not isinstance(level, str):
            level = "INFO"
        return bool(self._log_cb(message, level.upper()))

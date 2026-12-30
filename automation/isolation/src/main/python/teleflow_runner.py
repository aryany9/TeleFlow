"""Execution harness for TeleFlow user scripts inside the isolated Python worker."""

import builtins
import importlib
import json
import time
import traceback
from typing import Callable, Dict, List, Optional

from teleflow_sdk import App, Event
from teleflow_validator import is_module_allowed, validate_script

_SAFE_BUILTIN_NAMES = (
    "abs",
    "all",
    "any",
    "bool",
    "bytes",
    "chr",
    "dict",
    "divmod",
    "enumerate",
    "filter",
    "float",
    "frozenset",
    "getattr",
    "hasattr",
    "hash",
    "hex",
    "int",
    "isinstance",
    "issubclass",
    "iter",
    "len",
    "list",
    "map",
    "max",
    "min",
    "next",
    "object",
    "oct",
    "ord",
    "pow",
    "range",
    "repr",
    "reversed",
    "round",
    "set",
    "slice",
    "sorted",
    "str",
    "sum",
    "tuple",
    "type",
    "zip",
    "Exception",
    "ValueError",
    "TypeError",
    "KeyError",
    "IndexError",
    "AttributeError",
    "ZeroDivisionError",
    "RuntimeError",
    "PermissionError",
    "True",
    "False",
    "None",
)


def _make_safe_import():
    def _restricted_import(name, globals=None, locals=None, fromlist=(), level=0):
        if level != 0 or not is_module_allowed(name):
            raise ImportError(f"Module '{name}' is blocked by TeleFlow security policy.")
        return importlib.import_module(name)

    return _restricted_import


def _build_restricted_builtins(log_cb: Callable[[str, str], bool]) -> Dict:
    safe = {name: getattr(builtins, name) for name in _SAFE_BUILTIN_NAMES if hasattr(builtins, name)}
    safe["__import__"] = _make_safe_import()

    def _safe_print(*args, **kwargs):
        sep = kwargs.get("sep", " ")
        text = sep.join(str(a) for a in args)
        log_cb(text, "INFO")

    safe["print"] = _safe_print
    return safe


def _event_from_dict(data: Dict) -> Event:
    return Event(
        text=str(data.get("text", "")),
        chat_id=int(data.get("chat_id", 0)),
        channel_title=str(data.get("channel_title", "")),
        channel_username=data.get("channel_username"),
        message_id=int(data.get("message_id", 0)),
        timestamp=int(data.get("timestamp", 0)),
        message_link=data.get("message_link"),
        content_type=str(data.get("content_type", "text")),
    )


def execute_script(
    script: str,
    event_json: str,
    notify_cb: Callable[[str, str], bool],
    save_match_cb: Callable[[Optional[str], List[str]], bool],
    log_cb: Callable[[str, str], bool],
) -> str:
    start = time.monotonic()

    validation = validate_script(script)
    if not validation["isValid"]:
        first_error = next(
            (i["message"] for i in validation["issues"] if i["severity"] == "ERROR"),
            "Script validation failed.",
        )
        duration_ms = int((time.monotonic() - start) * 1000)
        return json.dumps(
            {
                "succeeded": False,
                "durationMs": duration_ms,
                "errorSummary": first_error,
            }
        )

    try:
        event_data = json.loads(event_json)
        event = _event_from_dict(event_data)
    except Exception as exc:
        duration_ms = int((time.monotonic() - start) * 1000)
        return json.dumps(
            {
                "succeeded": False,
                "durationMs": duration_ms,
                "errorSummary": f"Malformed event payload: {exc}",
            }
        )

    restricted_globals: Dict = {
        "__builtins__": _build_restricted_builtins(log_cb),
        "__name__": "__teleflow_user_script__",
    }
    app = App(notify_cb=notify_cb, save_match_cb=save_match_cb, log_cb=log_cb)

    try:
        code = compile(script, "<teleflow_script>", "exec")
        exec(code, restricted_globals)
        handler = restricted_globals.get("on_message")
        if not callable(handler):
            raise RuntimeError("Script does not define a callable on_message(event, app).")
        handler(event, app)
        duration_ms = int((time.monotonic() - start) * 1000)
        return json.dumps(
            {
                "succeeded": True,
                "durationMs": duration_ms,
                "errorSummary": None,
            }
        )
    except Exception as exc:
        tb_lines = traceback.format_exception_only(type(exc), exc)
        summary = "".join(tb_lines).strip()
        duration_ms = int((time.monotonic() - start) * 1000)
        return json.dumps(
            {
                "succeeded": False,
                "durationMs": duration_ms,
                "errorSummary": summary[:400],
            }
        )

#!/usr/bin/env python3
"""Unit tests executed directly against the shipped TeleFlow Python SDK 1.0 modules."""

import json
import os
import sys
import unittest

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PYTHON_SRC = os.path.join(REPO_ROOT, "automation", "isolation", "src", "main", "python")
sys.path.insert(0, PYTHON_SRC)

import teleflow_runner  # noqa: E402
import teleflow_validator  # noqa: E402


LOOT_FINDER_SCRIPT = '''
def on_message(event, app):

    if "loot" in event.text.casefold():

        app.notify(
            title="Loot detected!",
            message=event.channel_title + "\\n" + event.text
        )

        app.save_match(
            event=event,
            note="Keyword loot detected"
        )

        app.log("Matching message detected")
'''


class TeleFlowPythonSdkTests(unittest.TestCase):
    def _sample_event(self, text="Flash LOOT drop 90% off!"):
        return json.dumps(
            {
                "text": text,
                "chat_id": -100123456,
                "channel_title": "Deals Hub",
                "channel_username": "dealshub",
                "message_id": 42 << 20,
                "timestamp": 1735000000,
                "message_link": "https://t.me/dealshub/42",
                "content_type": "text",
            }
        )

    def test_valid_loot_finder_matches_and_calls_sdk(self):
        notifies, saves, logs = [], [], []
        raw = teleflow_runner.execute_script(
            LOOT_FINDER_SCRIPT,
            self._sample_event(),
            notify_cb=lambda t, m: (notifies.append((t, m)), True)[1],
            save_match_cb=lambda n, tags: (saves.append((n, tags)), True)[1],
            log_cb=lambda m, lvl: (logs.append((m, lvl)), True)[1],
        )
        outcome = json.loads(raw)
        self.assertTrue(outcome["succeeded"], outcome)
        self.assertEqual(len(notifies), 1)
        self.assertEqual(notifies[0][0], "Loot detected!")
        self.assertEqual(len(saves), 1)
        self.assertEqual(saves[0][0], "Keyword loot detected")
        self.assertEqual(logs[0][0], "Matching message detected")

    def test_non_matching_message_performs_no_actions(self):
        called = []
        raw = teleflow_runner.execute_script(
            LOOT_FINDER_SCRIPT,
            self._sample_event(text="Normal news update"),
            notify_cb=lambda t, m: (called.append("notify"), True)[1],
            save_match_cb=lambda n, tags: (called.append("save"), True)[1],
            log_cb=lambda m, lvl: (called.append("log"), True)[1],
        )
        self.assertTrue(json.loads(raw)["succeeded"])
        self.assertEqual(called, [])

    def test_syntax_error_rejected(self):
        res = teleflow_validator.validate_script("def on_message(event, app):\n    if True\n        pass")
        self.assertFalse(res["isValid"])
        self.assertTrue(any("Syntax error" in i["message"] for i in res["issues"]))

    def test_missing_handler_rejected(self):
        res = teleflow_validator.validate_script("x = 123")
        self.assertFalse(res["isValid"])

    def test_blocked_imports_rejected(self):
        for mod in ("os", "subprocess", "socket", "java", "android", "chaquopy"):
            res = teleflow_validator.validate_script(
                f"import {mod}\ndef on_message(event, app):\n    pass\n"
            )
            self.assertFalse(res["isValid"], f"Expected {mod} to be blocked")

    def test_allowed_stdlib_import_works_at_runtime(self):
        script = '''
import re
def on_message(event, app):
    if re.search(r"\\b\\d{2}%\\s*off\\b", event.text, re.IGNORECASE):
        app.log("discount_match", level="INFO")
'''
        logs = []
        raw = teleflow_runner.execute_script(
            script,
            self._sample_event("Big 50% off sale!"),
            notify_cb=lambda t, m: True,
            save_match_cb=lambda n, tags: True,
            log_cb=lambda m, lvl: (logs.append((m, lvl)), True)[1],
        )
        self.assertTrue(json.loads(raw)["succeeded"])
        self.assertEqual(logs, [("discount_match", "INFO")])

    def test_runtime_exception_captured_cleanly(self):
        script = '''
def on_message(event, app):
    _ = 1 / 0
'''
        raw = teleflow_runner.execute_script(
            script,
            self._sample_event(),
            notify_cb=lambda t, m: True,
            save_match_cb=lambda n, tags: True,
            log_cb=lambda m, lvl: True,
        )
        outcome = json.loads(raw)
        self.assertFalse(outcome["succeeded"])
        self.assertIn("ZeroDivisionError", outcome["errorSummary"])

    def test_dunder_escape_rejected(self):
        script = '''
def on_message(event, app):
    return "".__class__.__subclasses__()
'''
        res = teleflow_validator.validate_script(script)
        self.assertFalse(res["isValid"])

    def test_optional_event_fields_supported(self):
        event_json = json.dumps({"text": "hello", "chat_id": -1001, "channel_title": "Private", "message_id": 1, "timestamp": 1})
        logs = []
        script = '''
def on_message(event, app):
    app.log(f"{event.channel_username}:{event.message_link}")
'''
        raw = teleflow_runner.execute_script(
            script,
            event_json,
            notify_cb=lambda t, m: True,
            save_match_cb=lambda n, tags: True,
            log_cb=lambda m, lvl: (logs.append(m), True)[1],
        )
        self.assertTrue(json.loads(raw)["succeeded"])
        self.assertEqual(logs, ["None:None"])


if __name__ == "__main__":
    unittest.main(verbosity=2)

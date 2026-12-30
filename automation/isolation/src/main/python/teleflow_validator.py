"""AST-based validator for TeleFlow Python SDK 1.0 scripts.

IMPORTANT: AST validation, import allowlisting, and restricted builtins are defense-in-depth
only. They are NOT a standalone security sandbox against adversarial Python code. Primary
isolation must come from the OS process boundary (android:isolatedProcess="true") and
host-side Binder capability validation.
"""

import ast
import json
from typing import Dict, List, Set

SDK_VERSION = "1.0"
DEFAULT_MAX_BYTES = 65_536

ALLOWED_STDLIB_MODULES: Set[str] = {
    "re",
    "json",
    "math",
    "datetime",
    "time",
    "decimal",
    "fractions",
    "statistics",
    "string",
    "textwrap",
    "unicodedata",
    "collections",
    "itertools",
    "functools",
    "operator",
    "copy",
    "enum",
    "dataclasses",
    "typing",
    "hashlib",
    "hmac",
    "base64",
    "urllib.parse",
}

BLOCKED_MODULES: Set[str] = {
    "os",
    "sys",
    "subprocess",
    "socket",
    "ssl",
    "http",
    "urllib.request",
    "ftplib",
    "smtplib",
    "ctypes",
    "cffi",
    "importlib",
    "runpy",
    "pkgutil",
    "pathlib",
    "shutil",
    "tempfile",
    "glob",
    "io",
    "builtins",
    "inspect",
    "gc",
    "threading",
    "multiprocessing",
    "signal",
    "resource",
    "java",
    "android",
    "chaquopy",
    "com",
}

BLOCKED_CALL_NAMES: Set[str] = {
    "eval",
    "exec",
    "compile",
    "open",
    "__import__",
    "input",
    "breakpoint",
    "globals",
    "locals",
    "vars",
    "delattr",
    "setattr",
}

BLOCKED_DUNDER_ATTRS: Set[str] = {
    "__subclasses__",
    "__bases__",
    "__mro__",
    "__globals__",
    "__builtins__",
    "__code__",
    "__closure__",
    "__dict__",
    "__loader__",
    "__spec__",
}


def is_module_allowed(module_name: str) -> bool:
    if module_name in ALLOWED_STDLIB_MODULES:
        return True
    root = module_name.split(".", 1)[0]
    if module_name in BLOCKED_MODULES or root in BLOCKED_MODULES:
        return False
    return root in ALLOWED_STDLIB_MODULES


def validate_script(script: str, max_bytes: int = DEFAULT_MAX_BYTES) -> Dict:
    issues: List[Dict] = []
    detected_imports: List[str] = []

    if not isinstance(script, str) or not script.strip():
        return {
            "isValid": False,
            "sdkVersion": SDK_VERSION,
            "detectedImports": [],
            "issues": [{"line": None, "severity": "ERROR", "message": "Script cannot be empty."}],
        }

    byte_len = len(script.encode("utf-8"))
    if byte_len > max_bytes:
        issues.append(
            {
                "line": None,
                "severity": "ERROR",
                "message": f"Script exceeds maximum size ({byte_len} bytes > {max_bytes} bytes).",
            }
        )

    try:
        tree = ast.parse(script, filename="<teleflow_script>", mode="exec")
    except SyntaxError as exc:
        issues.append(
            {
                "line": exc.lineno,
                "severity": "ERROR",
                "message": f"Syntax error: {exc.msg}",
            }
        )
        return {
            "isValid": False,
            "sdkVersion": SDK_VERSION,
            "detectedImports": [],
            "issues": issues,
        }

    on_message_defs = [
        node
        for node in tree.body
        if isinstance(node, ast.FunctionDef) and node.name == "on_message"
    ]
    if not on_message_defs:
        issues.append(
            {
                "line": None,
                "severity": "ERROR",
                "message": "Missing required top-level handler: def on_message(event, app):",
            }
        )
    else:
        fn = on_message_defs[0]
        positional_count = len(fn.args.posonlyargs) + len(fn.args.args)
        has_varargs = fn.args.vararg is not None
        if positional_count != 2 or has_varargs:
            issues.append(
                {
                    "line": fn.lineno,
                    "severity": "ERROR",
                    "message": "on_message must accept exactly 2 positional parameters: (event, app).",
                }
            )

    for node in ast.walk(tree):
        if isinstance(node, ast.Import):
            for alias in node.names:
                name = alias.name
                detected_imports.append(name)
                if not is_module_allowed(name):
                    issues.append(
                        {
                            "line": node.lineno,
                            "severity": "ERROR",
                            "message": f"Import '{name}' is not allowed in TeleFlow SDK {SDK_VERSION}.",
                        }
                    )
        elif isinstance(node, ast.ImportFrom):
            mod = node.module or ""
            detected_imports.append(mod)
            if node.level > 0 or not is_module_allowed(mod):
                issues.append(
                    {
                        "line": node.lineno,
                        "severity": "ERROR",
                        "message": f"Import from '{mod or '.'}' is not allowed in TeleFlow SDK {SDK_VERSION}.",
                    }
                )
        elif isinstance(node, ast.Call):
            if isinstance(node.func, ast.Name) and node.func.id in BLOCKED_CALL_NAMES:
                issues.append(
                    {
                        "line": node.lineno,
                        "severity": "ERROR",
                        "message": f"Call to '{node.func.id}()' is restricted by TeleFlow security policy.",
                    }
                )
        elif isinstance(node, ast.Attribute):
            if node.attr in BLOCKED_DUNDER_ATTRS:
                issues.append(
                    {
                        "line": node.lineno,
                        "severity": "ERROR",
                        "message": f"Access to attribute '{node.attr}' is restricted by TeleFlow security policy.",
                    }
                )
        elif isinstance(node, ast.AsyncFunctionDef) and node.name == "on_message":
            issues.append(
                {
                    "line": node.lineno,
                    "severity": "ERROR",
                    "message": "Async on_message is not supported in V1; use `def on_message(event, app):`.",
                }
            )

    deduped_imports = sorted(set(i for i in detected_imports if i))
    is_valid = all(issue["severity"] != "ERROR" for issue in issues)
    return {
        "isValid": is_valid,
        "sdkVersion": SDK_VERSION,
        "detectedImports": deduped_imports,
        "issues": issues,
    }


def validate_script_json(script: str, max_bytes: int = DEFAULT_MAX_BYTES) -> str:
    return json.dumps(validate_script(script, max_bytes=max_bytes))

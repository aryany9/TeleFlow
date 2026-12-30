package io.teleflow.core.security

/**
 * Defense-in-depth policy constants for user Python scripts.
 *
 * IMPORTANT: Import allowlists, AST inspection, and restricted builtins are NOT a standalone
 * security sandbox. Primary isolation must come from the OS process boundary
 * (android:isolatedProcess="true") and host-side Binder IPC capability validation.
 */
object ScriptSecurityPolicy {
    val ALLOWED_STDLIB_MODULES: Set<String> = setOf(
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
        "urllib.parse"
    )

    val BLOCKED_MODULES: Set<String> = setOf(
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
        "com"
    )

    val BLOCKED_CALL_NAMES: Set<String> = setOf(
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
        "setattr"
    )
}

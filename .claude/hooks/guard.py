#!/usr/bin/env python3
"""PreToolUse guard: blocks secret-file reads and prod-touching Convex commands."""
import json
import re
import sys

data = json.load(sys.stdin)
tool = data.get("tool_name", "")
tool_input = data.get("tool_input", {})


def block(reason):
    print(reason, file=sys.stderr)
    sys.exit(2)


def ask(reason):
    print(json.dumps({
        "hookSpecificOutput": {
            "hookEventName": "PreToolUse",
            "permissionDecision": "ask",
            "permissionDecisionReason": reason,
        }
    }))
    sys.exit(0)


ENV_FILE = re.compile(r"\.env(\.[\w.]+)?$")

if tool in ("Read", "Edit", "Write"):
    path = tool_input.get("file_path", "")
    if ENV_FILE.search(path):
        block(f"Blocked: {path} is a secrets file. List variable names via bash instead, ask the user for values.")

if tool == "Bash":
    cmd = tool_input.get("command", "")
    if re.search(r"\bconvex\s+deploy\b", cmd):
        ask("convex deploy — requires explicit user approval.")
    if re.search(r"\bconvex\s+(run|env\s+set|import|data\s+delete)\b.*--prod", cmd) or re.search(
        r"\bconvex\b.*--prod\b.*\b(run|env\s+set|import)\b", cmd
    ):
        ask("convex command against prod — requires explicit user approval.")
    if re.search(r"\b(cat|less|more|head|tail|bat|vim|nano|code|open)\b[^|;&]*\.env(\.[\w.]+)?\b", cmd):
        block("Blocked: reading .env files. Use `grep -o '^[A-Z_]*' <file>` to list variable names only.")

sys.exit(0)

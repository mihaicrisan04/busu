#!/usr/bin/env python3
"""PreToolUse guard: blocks reading secret files (.env*) — values must come from the user."""
import json
import re
import sys

data = json.load(sys.stdin)
tool = data.get("tool_name", "")
tool_input = data.get("tool_input", {})


def block(reason):
    print(reason, file=sys.stderr)
    sys.exit(2)


ENV_FILE = re.compile(r"\.env(\.[\w.]+)?$")

if tool in ("Read", "Edit", "Write"):
    path = tool_input.get("file_path", "")
    if ENV_FILE.search(path):
        block(f"Blocked: {path} is a secrets file. List variable names via `grep -o '^[A-Z_]*'`, ask the user for values.")

if tool == "Bash":
    cmd = tool_input.get("command", "")
    if re.match(r"\s*git\b", cmd):
        sys.exit(0)
    if re.search(r"\b(cat|less|more|head|tail|bat|vim|nano|code|open)\b[^|;&]*\.env(\.[\w.]+)?\b", cmd):
        block("Blocked: reading .env files. Use `grep -o '^[A-Z_]*' <file>` to list variable names only.")

sys.exit(0)

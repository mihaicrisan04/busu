#!/usr/bin/env python3
"""PreToolUse guard: blocks reading secret files (.env*, local.properties, keystore.properties).
Values must come from the user; listing names with `grep -o '^[A-Z_]*' <file>` is allowed."""
import json
import os
import re
import shlex
import sys

data = json.load(sys.stdin)
tool = data.get("tool_name", "")
tool_input = data.get("tool_input", {})

SECRET_NAME = re.compile(r"^(\.env(\.(?!example$)[\w.-]+)?|local\.properties|keystore\.properties)$")
SECRET_IN_TEXT = re.compile(
    r"(^|[\s/'\"=<{,])(\.env(?!\.example\b)(\.[\w.-]+)?|local\.properties|keystore\.properties)(?=$|[\s'\"`)*,}])"
)
READER = re.compile(r"\b(cat|less|more|head|tail|bat|vim|nano|code|open|grep|rg|sed|awk|strings|xxd|diff)\b")
NAMES_ONLY = re.compile(r"^\s*grep\s+-o\s+(['\"])\^\[A-Z_\]\*\1\s+[^-\s]\S*\s*$")
HINT = "List variable names with `grep -o '^[A-Z_]*' <file>` and ask the user for values."


def without_search_pattern(part):
    """grep and rg take the pattern first: a secret file's name there is searched for, not read."""
    try:
        words = shlex.split(part)
    except ValueError:
        return part
    if not words or words[0] not in ("grep", "rg"):
        return part
    pattern = next((i for i, word in enumerate(words[1:], 1) if not word.startswith("-")), None)
    return " ".join(words[:pattern] + words[pattern + 1 :]) if pattern else part


def block(what):
    print(f"Blocked: {what} is a secrets file. {HINT}", file=sys.stderr)
    sys.exit(2)


if tool in ("Read", "Edit", "Write", "Grep"):
    path = tool_input.get("file_path") or tool_input.get("path") or ""
    if SECRET_NAME.match(os.path.basename(path.rstrip("/"))):
        block(path)
    if tool == "Grep" and SECRET_IN_TEXT.search(tool_input.get("glob", "")):
        block(tool_input["glob"])

if tool == "Bash":
    cmd = tool_input.get("command", "")
    for part in re.split(r"[|;&\n]+", cmd):
        if NAMES_ONLY.match(part) or re.match(r"\s*git\b(?!.*--no-index)", part):
            continue
        if READER.search(part) and (found := SECRET_IN_TEXT.search(without_search_pattern(part.strip()))):
            block(found.group(2))

sys.exit(0)

"""Print "true" when what the android CI job takes from mise.toml differs between a commit and HEAD, else "false"."""

import subprocess
import sys
import tomllib


def android_parts(ref):
    text = subprocess.check_output(["git", "show", f"{ref}:mise.toml"], text=True)
    config = tomllib.loads(text)
    tasks = config.pop("tasks", {})
    tools = config.pop("tools", {})
    return (
        config,  # env, settings and anything added later
        {name: tools.get(name) for name in ("java", "bun")},
        {name: task for name, task in tasks.items() if "android" in name},
    )


try:
    changed = android_parts(sys.argv[1]) != android_parts("HEAD")
except (subprocess.CalledProcessError, tomllib.TOMLDecodeError):
    changed = True  # can't tell, so run the job
print(str(changed).lower())

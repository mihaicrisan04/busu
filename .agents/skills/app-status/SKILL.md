---
name: app-status
description: Run Busu's remote app switch, busu-cluj.app/status.json. Covers maintenance windows (the apps show "Busu e la revizie" while the backend is down) and forced updates (minVersion), plus checking what's live. Use when Mihai asks to put the app in maintenance, take it out, block old versions, force an update, or asks what the apps currently see.
---

# App status: maintenance + forced update

How the switch works, the commands and testing: `docs/app-status.md`. This skill is the operator's checklist on top of it.

## Ground rules

- **Mihai asking is the approval** for the edit and the `landing:deploy` that goes with it ("put Busu in maintenance", "require 1.2.0 on iOS"). A Convex deploy, the migration itself or a merge still need their own go.
- **Deploy from a clean `origin/main`.** `landing:deploy` ships the whole site from the checkout it runs in, so a feature branch or dirty tree ships that work too:
  ```bash
  git fetch origin && git worktree add --detach ~/.t3/worktrees/busu-cluj/status origin/main
  cd ~/.t3/worktrees/busu-cluj/status && mise run worktree:setup   # also copies the Vercel link
  ```
  Remove it with `git worktree remove` when done. Never under `/tmp`: worktrees there get deleted mid-task.
- **`main` is what's live.** Every landing merge redeploys `main`'s `status.json`, so a switch flipped only by hand lasts until the next landing merge.
- **Messages:** both languages, voice per `docs/copy.md` ("Mut serverul…", "Revin pe la…"). Leave `until` out when there's no honest ETA.
- **Verify every deploy:** `curl -s https://busu-cluj.app/status.json` shows the change; `curl -sI … | grep -i cache-control` says `max-age=60`. Changes reach open apps within about a minute.

## Maintenance window

1. `mise run app:maintenance on "<ro>" [HH:MM] --en "<en>"`, `mise run landing:deploy`, verify.
2. Wait 60–90 s, then tell Mihai it's safe to start. The downtime itself is his, or a separately approved step.
3. When the backend is confirmed healthy (Better Stack, buses loading): `mise run app:maintenance off`, deploy, verify.
4. Nothing to commit if on and off happened in the same window. If it stays on longer, open a `chore(landing): …` PR with the change right away and hold other landing merges until it's in.

## Forced update (minVersion)

1. Only gated builds (1.1.0+) can be blocked. Before raising it, pull from PostHog how many active users per platform are below the target (`$app_version` on recent events) and show Mihai. Raising it is his call.
2. Never set a version that isn't live in that store yet.
3. One platform at a time: `mise run app:min-version ios 1.2.0`, deploy, verify.
4. Commit it: a `chore(landing): iOS needs 1.2.0 or newer` PR, so `main` matches what's live.

## Check what's live

`curl -s https://busu-cluj.app/status.json` (what the apps see) vs `mise run app:status` (what the next deploy from this checkout ships). If they differ, reconcile before deploying anything else from the landing site.

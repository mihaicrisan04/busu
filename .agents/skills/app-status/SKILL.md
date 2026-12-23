---
name: app-status
description: Check Busu's live status, manage maintenance windows or require a minimum app version.
---

# App status

See `docs/app-status.md`. A request to change status covers the edit and `mise run landing:deploy`. Other actions such as a migration, PR or merge need their own request.

1. Compare `curl -s https://busu-cluj.app/status.json` with `mise run app:status`. Resolve differences first. Use a clean, current origin/main checkout because the entire site ships. For a fresh worktree run `mise run worktree:setup`. Avoid /tmp.
2. Make the requested change below. After each deploy read back the live JSON and verify Cache-Control max-age=60.
3. Landing merges overwrite manual changes. For persistent changes prepare a chore(landing) PR and flag conflicting merges. A maintenance window that opens and closes together needs no commit.

## Maintenance window

Use `mise run app:maintenance on "<ro>" [HH:MM] --en "<en>"` in the voice of `docs/copy.md`. Omit ETA if unknown. Deploy, verify and allow 60–90 seconds for propagation before downtime. Once Better Stack and live buses confirm recovery, use `mise run app:maintenance off`, deploy and verify.

## Forced update

Only builds from 1.1.0 honor the switch. Show active users below the target by platform from recent PostHog events using `$app_version`. Confirm the target is live in that store. Apply one platform at a time with `mise run app:min-version ios 1.2.0` using the requested platform and version, then deploy and verify.

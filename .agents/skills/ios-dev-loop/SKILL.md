---
name: ios-dev-loop
description: Debugging the iOS app without Xcode — simulator logs, screenshots, Convex decode failures, build errors, and when Xcode is the right tool. Use when an iOS build fails, data doesn't show up, or a change needs checking on a simulator. The build/test commands themselves are in apps/ios/AGENTS.md.
---

# iOS dev loop (no Xcode)

Commands and when to launch: `apps/ios/AGENTS.md`. This skill is what to do when something goes wrong.

## Looking at a running app

Only when the task asks for UI verification:

```bash
xcrun simctl launch --console-pty busu-dev com.mihaicrisan.busucluj.dev   # the app's print() output
```

The app logs with `print()` only (no os_log subsystem), so `log stream` shows nothing of ours.

Screenshots, recordings and interaction (tap, swipe, type, accessibility tree) go through T3 Code's device tools only: `device_list` → `device_open`, then the `agent-device` command it returns. Not `simctl io`, not XcodeBuildMCP. The full verification flow is the `verify-busu` skill.

## Build failures

- Pipe xcodebuild through `xcbeautify --quieter`; raw output is enormous.
- New targets, dependencies or settings go in `project.yml`, never in Xcode (the project is regenerated on every `ios:build`).
- "out-of-date resolved file": `project.yml` and `Package.resolved` disagree, run `mise run ios:packages`.
- Broken package checkouts: once no other worktree is building, `rm -rf ~/Library/Caches/busu-spm` (shared by all of them) and rebuild.

## Data that doesn't show up

Read `.claude/docs/transit-data-model.md` first (tables, joins, the `liveVehicles` / `routeBundle` shapes; badge = `routeShortName`, not `label`). Then the two Convex number traps:

- **Responses:** numbers from queries arrive tagged and need `@ConvexInt` / `@ConvexFloat`. Plain JSON from actions does not. Mixing them up gives "data isn't in the correct format".
- **Requests:** a Swift `Int64` argument encodes as int64, which a `v.number()` validator rejects before the function runs, so the call silently returns nil. Send `Double(...)` for those args (e.g. `routeId`).

Launch with `--console-pty` to see these errors.

## "PosterBoard quit unexpectedly" dialogs

The simulator's wallpaper service is crash-looping on a bad StandBy clock descriptor (`descriptors must have descriptorIdentifiers` in its log), an iOS 27 runtime bug that is harmless to the app. Once nothing else is using that simulator, `mise run ios:simulator:reset-posters busu-dev` (or `"Busu Tests"`) stops it. A new simulator can still crash once on its first boot. The task is temporary: it and this section go once a runtime ships without the bug.

## When Xcode is the right tool

Instruments, animation tuning, signing and capabilities. Open with `xed apps/ios`, and mirror any project change into `project.yml`.

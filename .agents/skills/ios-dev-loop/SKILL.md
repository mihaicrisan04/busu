---
name: ios-dev-loop
description: Diagnose Busu iOS builds, simulator failures and Convex decoding errors.
---

# iOS dev loop (no Xcode)

Use `verify-busu` for device access and launches. The app logs via print, so use a captured console when available. Unified log streams miss app output.

## Build failures

- Pipe xcodebuild through `xcbeautify --quieter`; raw output is enormous.
- New targets, dependencies or settings go in `project.yml`, never in Xcode (the project is regenerated on every `ios:build`).
- For stale resolution run `mise run ios:packages`. If checkouts are corrupt the cache is shared at `~/Library/Caches/busu-spm`. Do not clear it during another build.

## Data that doesn't show up

Read `.claude/docs/transit-data-model.md` first (tables, joins, the `liveVehicles` / `routeBundle` shapes; badge = `routeShortName`, not `label`). Then the two Convex number traps:

- **Responses:** numbers from queries arrive tagged and need `@ConvexInt` / `@ConvexFloat`. Plain JSON from actions does not. Mixing them up gives "data isn't in the correct format".
- **Requests:** a Swift `Int64` argument encodes as int64, which a `v.number()` validator rejects before the function runs, so the call silently returns nil. Send `Double(...)` for those args (e.g. `routeId`).

## "PosterBoard quit unexpectedly" dialogs

The simulator's wallpaper service is crash-looping on a bad StandBy clock descriptor (`descriptors must have descriptorIdentifiers` in its log), an iOS 27 runtime bug that is harmless to the app. Once nothing else is using that simulator, `mise run ios:simulator:reset-posters busu-dev` (or `"Busu Tests"`) stops it. A new simulator can still crash once on its first boot. The task is temporary: it and this section go once a runtime ships without the bug.

## When Xcode is the right tool

Instruments, animation tuning, signing and capabilities. Open with `xed apps/ios`, and mirror any project change into `project.yml`.

## Freezes and false alarms seen before

| What you see | Cause | Where |
|---|---|---|
| the app freezes when a switch that touches PostHog is flipped | PostHog's lock and SwiftUI's update lock wait on each other: PostHog calls stay on `trackQueue` | `Telemetry.apply`, BUSU-187 |
| main thread stuck in a date loop | CoreLocation gives `distantPast` or `distantFuture` for a visit it didn't fully record | `VisitRecord.isComplete`, BUSU-107 |
| every read times out after 30 s with a working network | a Convex socket stuck by a deadlock in SDK 0.8. 0.9 fixes that one, but Android 1.4.0 and 1.5.0 still report timeouts, so there is another cause (iOS: none from 1.4.0 as of 2026-12-22) | BUSU-167; Sentry's `ws.*` tags say what the socket was doing |
| Sentry shows watchdog kills from one phone, each with another git sha | dev builds reinstalled over a running app, not crashes | tracking is on in production only |
| Sentry shows hangs of several minutes on an idle main thread | the old hang detector counted time in the background; MetricKit replaced it | `Telemetry.startSentry` |

To see where a frozen simulator app is stuck: `pgrep -fl 'Busu.app/Busu'` (the path has the simulator's UDID), then `sample <pid> 3`.

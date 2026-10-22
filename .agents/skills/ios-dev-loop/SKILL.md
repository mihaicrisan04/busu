---
name: ios-dev-loop
description: How to build, run, test, and debug the iOS app WITHOUT opening Xcode — xcodegen, xcodebuild + xcbeautify, simctl, screenshots, logs. Use whenever working on apps/ios — building, running on a simulator, verifying a UI change, or investigating a build failure.
---

# iOS dev loop (no Xcode)

The `.xcodeproj` is generated from `apps/ios/project.yml` and gitignored. Edit `project.yml` for any project change (new files are auto-picked from `Sources/`, but new targets/deps/settings go in the yml), then regenerate.

## The loop

```bash
mise run ios:generate    # project.yml -> Busu.xcodeproj (run after adding files/deps)
mise run ios:build       # compile for the iPhone 17 simulator, xcbeautify output
mise run ios:run         # build + boot sim + install + launch
```

Raw equivalents live in `mise.toml` if a different destination/config is needed.

## Verifying changes on the simulator

```bash
xcrun simctl io booted screenshot /tmp/busu.png        # then Read the png
xcrun simctl spawn booted log stream --level debug \
  --predicate 'subsystem == "com.mihaicrisan.busucluj.dev"'
xcrun simctl launch booted com.mihaicrisan.busucluj.dev   # relaunch after reinstall
```

XcodeBuildMCP is configured in `.mcp.json` — it offers build/run/test, simulator control, and UI automation (tap/swipe/type, accessibility tree) as tools; prefer it for interaction-heavy verification, raw `simctl` for quick screenshots.

## Tests

```bash
xcodebuild test -project Busu.xcodeproj -scheme Busu \
  -destination 'platform=iOS Simulator,name=iPhone 17' | xcbeautify --quieter
```

(No test target yet — add one in `project.yml` when the first tests land.)

## Build failures

- Pipe everything through `xcbeautify --quieter` — raw xcodebuild output is enormous.
- "Cannot find 'X' in scope" after adding a file → regenerate: `mise run ios:generate`.
- SPM resolution issues → `rm -rf apps/ios/.build` and rebuild.

## Data the app consumes

The app renders Tranzy/GTFS transit data served by the Convex backend. Before
debugging missing badges, empty sheets, a Convex decode failure ("data isn't in
the correct format"), or anything about how vehicles/routes/trips/stops relate,
read **`.claude/docs/transit-data-model.md`** — the table relationships, the
enriched `liveVehicles` / `routeBundle` shapes the app subscribes to, and the
gotchas (badge = `routeShortName` not `label`; vehicle accessibility is a string
enum). Note: numbers from Convex queries arrive as tagged values and need
`@ConvexInt` / `@ConvexFloat` wrappers, but plain JSON from **actions** does not —
mixing these up is the usual cause of a decode failure.

**Number encoding also bites on the request side.** A Swift `Int64` argument
encodes as a Convex **int64**, which a `v.number()` (float64) validator rejects
server-side — the call fails with `ArgumentValidationError: ... Validator:
v.float64()` *before* the function runs, so the client just sees a nil result.
Send `Double(...)` for any numeric arg whose validator is `v.number()` (e.g.
`routeId`). Symptom: an action that returns nothing and a feature that silently
never loads (this is exactly what hid the route polylines — see
`.claude/docs/shipped/ios-route-polyline.md`). `print()` goes to stdout, which
`log stream`/`log show` do **not** capture — launch with
`xcrun simctl launch --console-pty booted <bundleId>` to see these errors.

## When Xcode IS the right tool

Instruments profiling, animation fine-tuning, signing/capabilities changes, and Interface debugging. Open it with `xed apps/ios` — and remember any project-structure change made in Xcode's UI will be lost on the next `xcodegen generate`; mirror it into `project.yml`.

## Formatting

`mise run ios:format` (swiftformat + swiftlint --fix) before committing Swift.

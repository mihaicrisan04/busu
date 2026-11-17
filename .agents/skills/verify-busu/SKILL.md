---
name: verify-busu
description: How to prove a Busu change on the running apps — which surface a change needs (iOS simulator, Android emulator, Mihai's phone, Convex dev, landing), how to reach each screen and state, location and debug overrides, evidence for both platforms, and cleanup. Use with the global `verify` skill when a task asks for UI verification, before a PR that changes what users see, or when Mihai asks to test it yourself.
---

# Verify Busu

Rules and report format: global `verify` skill. Build and test commands: `apps/ios/AGENTS.md`, `apps/android/AGENTS.md`. When a build or data goes wrong on iOS: `ios-dev-loop`. Release QA checklist: `release` skill, section 3. This skill is which surface to use and how to drive it.

## Pick the surface

| change | proof |
|---|---|
| Swift or Kotlin with no visible effect, copy, tokens covered by a test | `mise run check` and the platform build. Do not launch anything, and say so |
| UI on one platform | that platform's simulator or emulator, plus the twin screen on the other platform when the change has one |
| shared behaviour (a feature, a fix both apps need) | both platforms. Android parity is part of done, not a follow-up |
| scrolling, animation, frame drops, sheets and detents, keyboard overlap | simulator shows layout only. Performance and gesture feel are `INCONCLUSIVE` until Mihai's phone: offer `mise run ios:device` |
| live data, sync, offline recovery | device is the ground truth (the simulator is not a reliable Convex client). Simulator result is reported as inferred |
| backend (`packages/backend`) | vitest + `tsc -p convex`, then the query from the CLI on dev |
| landing | `bun dev` (astro) and the page in the browser |

`mise run check` first, always.

## Doctor

```bash
git rev-parse --short HEAD                       # the SHA every screenshot is tied to
xcrun simctl list devices | grep -E 'busu-dev|Booted'
~/Library/Android/sdk/platform-tools/adb devices
```

- One `busu-dev` simulator and one `busu` AVD for the whole machine. Something already booted or `DEVICE_IN_USE` means another agent has it: wait or report, never boot a second device or another model.
- `busu-dev` listed as `unavailable` means its runtime went away with an Xcode update: report it, do not fall back to another simulator.
- No two native builds at once on this machine. In a T3 worktree expect a cold build (build dirs are deleted on settle).
- Android map blank: `MAPBOX_ACCESS_TOKEN` is missing from `local.properties` (`mise run worktree:setup`). Config, not code.

## Launch

```bash
mise run ios:run            # creates busu-dev if missing, installs com.mihaicrisan.busucluj.dev
mise run android:emulator   # boots the busu AVD
mise run android:run
```

Debug builds talk to the shared dev backend (`api.dev.busu-cluj.app`). There is no backend per worktree: `bun dev` or `convex dev` from any worktree overwrites dev for everyone. Push backend code to dev only when the change needs it, and say in the report that you did.

Put the device in Cluj before driving, or the map will not centre on the user:

```bash
xcrun simctl location busu-dev set 46.7712,23.6236
~/Library/Android/sdk/platform-tools/adb emu geo fix 23.6236 46.7712     # lon lat
```

## Drive

Taps, typing, screenshots and recordings go through the T3 device tools (`device_list`, `device_open`, then the `agent-device` command it returns). Not `simctl io`, not XcodeBuildMCP. simctl and adb stay for builds, installs, location and logs.

There are no deep links or launch arguments on `main`: reach screens by tapping from the map.

| feature | iOS / Android entry | how to reach it |
|---|---|---|
| live map | `Views/MapScreen.swift` / `feature/map/MapScreen.kt` | start screen |
| line sheet, line detail | `RouteSheet.swift`, `LineDetailView.swift` / `feature/map/sheet/RouteSheet.kt` | tap a bus, or Search → a line |
| station arrivals | `StopArrivalsView.swift` / `sheet/StationSheet.kt` | tap a stop |
| schedules, timetable | `SchedulesView.swift`, `TimetableView.swift` / `schedules/SchedulesScreen.kt` | Schedules tab |
| search, dial pad | `SearchView.swift`, `DialPad.swift` / `search/SearchScreen.kt` | Search tab |
| favourites | `Services/FavoritesManager.swift` / `design/FavoriteStarButton.kt` | star on a line or stop |
| settings | `SettingsView.swift` / `settings/SettingsScreen.kt` | Settings |
| onboarding | `OnboardingView.swift` / `feature/onboarding/` | Developer → Replay onboarding |
| status states, app gate | `AppGateView.swift` / `feature/status/` | Developer → Force live status / Force app gate; `docs/app-status.md` |
| Friday reminder, What's New | `FridayTrigger`, `WhatsNew/` / `notifications/`, `feature/whatsnew/` | Developer → Simulate Friday departure, What's New |

States that are hard to reach live are forced from `Settings → Developer` (debug builds, both apps): loading, offline, night, empty, hold loading, the state gallery.

Every UI change is walked through AGENTS.md's "Hit every surface" list: both apps, RO and EN, each entry point, the reverse state, dark mode. Things agents have missed here before, so check them on purpose: a sheet that scrolls sideways, a list hidden behind the Android keyboard, sheet height at the lowest detent, state after going offline and back.

## Evidence

- Before and after screenshots per platform, named with the SHA, uploaded to the PR and never committed.
- iOS `print` output: `xcrun simctl launch --console-pty busu-dev com.mihaicrisan.busucluj.dev` (the app has no os_log subsystem, so `log stream` shows nothing of ours).
- Android: `adb logcat --pid=$(adb shell pidof com.mihaicrisan.busucluj.dev)`.
- Backend on dev: `cd packages/backend && ./selfhost/env.sh dev bunx convex logs`, `./selfhost/env.sh dev bunx convex data <table>`.
- The PR's verification line says which surfaces were run and which were only built.

## Cleanup

Mihai has had to ask for this: do it every time.

- Developer → Reset all, on each app you changed overrides on.
- `xcrun simctl location busu-dev clear`.
- `device_close` each device session, then shut down what you booted: `xcrun simctl shutdown busu-dev`, `adb emu kill`. Leave a device that was already running as you found it.
- Stop `bun dev` and any local status server (`adb reverse --remove-all`).

## Not verifiable here

Widgets and Live Activities (not on main), push delivery, TestFlight and store builds, real performance. Maestro smoke flows and an offline fixture backend are in PR #176: once merged, `mise run e2e:ios` and `e2e:android` become the first Drive step and this skill should say so.

Last full run: draft, written 2026-11-17 from the repo. Doctor ran and stopped the run there: another session was driving a booted simulator, and `busu-dev` was unavailable. Launch, the location commands, Drive and Cleanup have not been run from this skill yet.

---
name: verify-busu
description: How to prove a Busu change on the running apps — which surface a change needs (iOS simulator, Android emulator, Mihai's phone, Convex dev, landing), how to reach each screen and state, location and debug overrides, evidence for both platforms, and cleanup. Use with the global `verify` skill when a task asks for UI verification, before a PR that changes what users see, or when Mihai asks to test it yourself.
---

# Verify Busu

Rules and report format: global `verify` skill. Build and test commands: `apps/ios/AGENTS.md`, `apps/android/AGENTS.md`. When a build or data goes wrong on iOS: `ios-dev-loop`. Release QA checklist: `release` skill, section 3. This skill is which surface to use and how to drive it.

## Pick the surface

Build to verify by default. A change users can see gets exercised on the real surface before its PR. One simulator and one emulator for the whole machine; shut down the one you booted when the task ends (Cleanup).

| change | proof |
|---|---|
| Swift or Kotlin with no visible effect, copy, tokens covered by a test | `mise run check` and the platform build. Do not launch anything, and say so |
| static layout, text, colours, dark mode, RO/EN on a screen the shots draw | `mise run ios:shots <screen>` and `mise run android:shots <screen>`, before and after, and look at the pictures. No device needed |
| any other UI on one platform | that platform's simulator or emulator, plus the twin screen on the other platform when the change has one |
| shared behaviour (a feature, a fix both apps need) | both platforms, unless the other one has an explicit follow-up (AGENTS.md, "Hit every surface") |
| scrolling, animation, frame drops, sheets and detents, keyboard overlap | simulator shows layout only. Performance and gesture feel are `INCONCLUSIVE` until Mihai's phone: offer `mise run ios:device` |
| live data, sync, offline recovery | device is the ground truth (the simulator is not a reliable Convex client). Simulator result is reported as inferred |
| backend (`packages/backend`) | vitest + `tsc -p convex`, then the query from the CLI on dev |
| landing | `bun dev` (astro) and the page in the browser |

`mise run check` first, always.

Shots (`apps/ios/AGENTS.md`, `apps/android/AGENTS.md`: where they land, how to add a screen) draw the real views from made-up data. They prove nothing about gestures, sheets and detents, the keyboard, animation, the map or live data: those still need the simulator, the emulator or the phone.

## Doctor

```bash
git rev-parse --short HEAD                       # the SHA every screenshot is tied to
xcrun simctl list devices | grep -E 'busu-dev|Booted'
~/Library/Android/sdk/platform-tools/adb devices
```

- One `busu-dev` simulator and one `busu` AVD for the whole machine. Something already booted or `DEVICE_IN_USE` means another agent has it: wait or report, never boot a second device or another model.
- `busu-dev` listed as `unavailable` means its runtime went away with an Xcode update. `ios:run` only looks at available devices and would create a second one with the same name, so `xcrun simctl delete <udid>` the dead one first, then `mise run ios:run`. Never fall back to another simulator.
- No two native builds at once on this machine. In a T3 worktree expect a cold build (build dirs are deleted on settle).
- Android map blank: `MAPBOX_ACCESS_TOKEN` is missing from `local.properties` (`mise run worktree:setup`). Config, not code.

## Launch

```bash
mise run ios:run            # creates busu-dev (iPhone 17) if missing, installs com.mihaicrisan.busucluj.dev
mise run android:emulator   # boots the busu AVD
mise run android:run
```

Debug builds talk to the shared dev backend (`api.dev.busu-cluj.app`), which runs on mihais-box and only answers on the tailnet: the phone needs Tailscale on, simulators and emulators go through the mac's. There is no backend per worktree: `bun dev` or `convex dev` from any worktree overwrites dev for everyone. Push backend code to dev only when the change needs it, and say in the report that you did.

Put the device in Cluj before driving, or the map will not centre on the user:

```bash
xcrun simctl location busu-dev set 46.7712,23.6236
~/Library/Android/sdk/platform-tools/adb emu geo fix 23.6236 46.7712     # lon lat
```

## Drive

Taps, typing, screenshots and recordings go through the T3 device tools (`device_list`, `device_open`, then the `agent-device` command it returns). Not `simctl io`, not XcodeBuildMCP. simctl and adb stay for builds, installs, location and logs.

Reach most screens by tapping from the map. Two deep links are the fast route to a station or the paywall (`busu-dev://` on debug builds, `busu://` on release):

```bash
xcrun simctl openurl busu-dev busu-dev://station/<stopId>                 # iOS only: that station's sheet
xcrun simctl openurl busu-dev 'busu-dev://plus?page=lockscreen'
~/Library/Android/sdk/platform-tools/adb shell am start -a android.intent.action.VIEW -d 'busu-dev://plus?page=lockscreen'
```

`page` is `station`, `widgets`, `lockscreen` or `live` (Android also `icons`). Leave `from` out: `widget` and `live` mark a tap on a locked surface, which counts in analytics and on Android opens nothing while Busu+ is active. Android has no station URL: widgets open a station through an intent extra, so tap it from the map.

- `agent-device open com.mihaicrisan.busucluj.dev` first; snapshots and taps need it.
- A fresh install opens on onboarding: Skip, Continue on Location, then `alert accept` for the location prompt. Turn off "Share anonymous data" on the Usage data page so agent runs stay out of analytics, then Continue and Get started (on the Busu+ gift page while the gift runs, on Usage data after it).
- Pressing a switch row by its ref taps the label and does not toggle it. Tap the switch itself by coordinates (`press <x> <y>` from a screenshot), then read the state back from a snapshot.

| feature | iOS / Android entry | how to reach it |
|---|---|---|
| live map | `Views/MapScreen.swift` / `feature/map/MapScreen.kt` | start screen |
| line sheet | `RouteSheet.swift` / `feature/map/sheet/RouteSheet.kt` | tap a bus, or Search → a line |
| station arrivals | `StopArrivalsView.swift` / `feature/map/sheet/StationSheet.kt` | tap a stop |
| schedules | `SchedulesView.swift` / `feature/schedules/SchedulesScreen.kt` | Schedules tab |
| line timetable (wheels) | `TimetableView.swift` / `feature/map/sheet/TimetableView.kt` | the line sheet, pulled up; Android's classic/wheels switch is Developer → Timetable style |
| search, dial pad | `SearchView.swift`, `DialPad.swift` / `feature/search/SearchScreen.kt` | Search tab |
| favourites | `Services/FavoritesManager.swift` / `design/FavoriteStar.kt` | star on a line or stop |
| settings | `SettingsView.swift` / `feature/settings/SettingsScreen.kt` | Settings |
| onboarding | `OnboardingView.swift` / `feature/onboarding/` | Developer → Replay onboarding |
| status states, app gate | `AppGateView.swift` / `feature/status/` | Developer → Force live status / Force app gate; `docs/app-status.md` |
| Friday reminder, What's New | `FridayTrigger`, `WhatsNew/` / `notifications/`, `feature/whatsnew/` | iOS: Developer → Simulate Friday departure; Android: Developer → Show Vinerea Verde pill. Both: Developer → What's New |
| Busu+ (paywall, gift, locked widgets and lock screen) | `Views/Plus/`, `Shared/Plus/`, `Views/Developer/PlusDevView.swift` / `plus/`, `feature/plus/`, `devtools/PlusDebug.kt` | Developer → Busu+ paywall: paywall presets (no gift, during the gift, purchasing, the thank-you screens), force access, move the gift's end; iOS also shows the paywall cadence and resets its history |

States that are hard to reach live are forced from the bottom of Settings (debug builds, both apps): loading, offline, night, empty, hold loading, the state gallery. On iOS that is two sections, `Debug` (backend, Simulate Friday departure, Replay onboarding) and `Developer` (the rest, ending in Reset all). On Android it is one Developer row that opens a Developer page (`src/debug/.../devtools/DeveloperPage.kt`): `Debug` (backend, Replay onboarding, Reset location permission), then the state gallery, What's New, Busu+ paywall, Timetable style, Show Vinerea Verde pill, the overrides, Force add-widget guide (the steps instead of the launcher's pin prompt) and Reset all.

Every UI change is walked through AGENTS.md's "Hit every surface" list: both apps, RO and EN, each entry point, the reverse state, dark mode. Things agents have missed here before, so check them on purpose: a sheet that scrolls sideways, a list hidden behind the Android keyboard, sheet height at the lowest detent, state after going offline and back.

## Evidence

- Before and after screenshots per platform (shots where they are enough), named with the SHA, uploaded to the PR and never committed.
- iOS `print` output: `xcrun simctl launch --console-pty busu-dev com.mihaicrisan.busucluj.dev` (the app has no os_log subsystem, so `log stream` shows nothing of ours).
- Android: `adb logcat --pid=$(adb shell pidof com.mihaicrisan.busucluj.dev)`.
- Backend on dev: `cd packages/backend && ./selfhost/env.sh dev bunx convex logs`, `./selfhost/env.sh dev bunx convex data <table>`.
- The PR's verification line says which surfaces were run and which were only built.

## Cleanup

Mihai has had to ask for this: do it every time.

- Developer → Reset all, on each app you changed overrides on.
- `xcrun simctl location busu-dev clear`.
- `device_close` each device session, with `shutdown: true` for a device you booted (`adb emu kill` for the emulator). Leave a device that was already running as you found it.
- Stop `bun dev` and any local status server (`adb reverse --remove-all`).

## Not verifiable here

Widgets, Live Activities and the Android lock screen notification over real time (forcing Busu+ access shows their locked and unlocked states, not refresh or push), real purchases (sandbox and Play test purchases need Mihai's phone), push delivery, TestFlight and store builds, real performance.

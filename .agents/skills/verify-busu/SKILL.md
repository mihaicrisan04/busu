---
name: verify-busu
description: Verify Busu changes across iOS, Android, Convex dev and landing. Use alongside global verify.
---

# Verify Busu

Rules and report format: global `verify` skill. Build and test commands: `apps/ios/AGENTS.md`, `apps/android/AGENTS.md`. When a build or data goes wrong on iOS: `ios-dev-loop`. Release QA checklist: `release` skill, section 3. This skill is which surface to use and how to drive it.

## Pick the surface

Build by default. Exercise visible changes before the PR. Share one simulator and one emulator across the machine.

| change | proof |
|---|---|
| Swift or Kotlin with no visible effect, copy, tokens covered by a test | `mise run check` and the platform build. Do not launch anything, and say so |
| Static layout, text, colors, dark mode and translations | Compare `mise run ios:shots <screen>` and `mise run android:shots <screen>` before and after. Synthetic data cannot prove interactions, maps or live behavior. |
| Other UI on one platform | that platform's simulator or emulator, plus the twin screen on the other platform when the change has one |
| shared behaviour (a feature, a fix both apps need) | both platforms, unless the other one has an explicit follow-up (AGENTS.md, "Hit every surface") |
| scrolling, animation, frame drops, sheets and detents, keyboard overlap | simulator shows layout only. Performance and gesture feel are `INCONCLUSIVE` until Mihai's phone: offer `mise run ios:device` |
| live data, sync, offline recovery | device is the ground truth (the simulator is not a reliable Convex client). Simulator result is reported as inferred |
| backend (`packages/backend`) | vitest + `tsc -p convex`, then the query from the CLI on dev |
| landing | `bun run dev` in apps/landing and the page in the browser |

`mise run check` first, always.

## Devices and launch

Record the build SHA. Use `device_list`, `device_open` and its bound agent-device command for launches, deep links, location, interaction and recording. Open `com.mihaicrisan.busucluj.dev` before snapshots. Use busu-dev on iOS and the busu AVD on Android. Wait or report if occupied or unavailable. Never create a duplicate or run concurrent native builds.

Set Cluj location (46.7712, 23.6236) for map checks and record prior settings. Debug builds need the tailnet for api.dev.busu-cluj.app. Enable Tailscale on physical phones. Shared dev pushes overwrite other worktrees, so report any needed for verification.

## Drive

Use `busu-dev://station/<stopId>` on iOS only or `busu-dev://plus?page=lockscreen` on either debug build. Release uses `busu://`.

`page` is `station`, `widgets`, `lockscreen` or `live` (Android also `icons`). Leave `from` out: `widget` and `live` mark a tap on a locked surface, which counts in analytics and on Android opens nothing while Busu+ is active. Android has no station URL: widgets open a station through an intent extra, so tap it from the map.

- A fresh install opens on onboarding: Skip, Continue on Location, then `alert accept` for the location prompt. Turn off "Share anonymous data" on the Usage data page so agent runs stay out of analytics, then Continue and Get started (on the Busu+ gift page while the gift runs, on Usage data after it).
- Pressing a switch row by its ref taps the label and does not toggle it. Tap the switch itself by coordinates (`press <x> <y>` from a screenshot), then read the state back from a snapshot.

Use [screen paths and state overrides](screens.md) for individual features.

Every UI change is walked through the root surface checklist. Check both apps, RO and EN, each entry point, the reverse state, dark mode. Things agents have missed here before, so check them on purpose: a sheet that scrolls sideways, a list hidden behind the Android keyboard, sheet height at the lowest detent, state after going offline and back.

## Evidence

- Before and after screenshots per platform, named with the SHA, uploaded to the PR and never committed.
- iOS uses print, so use a captured console when available. Unified logs miss those messages.
- Android: `adb logcat --pid=$(adb shell pidof com.mihaicrisan.busucluj.dev)`.
- Backend on dev: `cd packages/backend && ./selfhost/env.sh dev bunx convex logs`, `./selfhost/env.sh dev bunx convex data <table>`.
- The PR's verification line says which surfaces were run and which were only built.

## Cleanup

Restore only overrides and locations changed by this run. Use Developer → Reset all only on a clean test profile. Close this run’s device sessions and shut down only devices you booted. Stop servers you started. Remove only your own ADB mappings with `adb reverse --remove <remote>`.

## Not verifiable here

Widgets, Live Activities and the Android lock screen notification over real time (forcing Busu+ access shows their locked and unlocked states, not refresh or push), real purchases (sandbox and Play test purchases need Mihai's phone), push delivery, TestFlight and store builds, real performance.

# Android: catch up with the iOS release build

> **Status:** shipped (#71) · **Archived:** 2026-10-29 (last updated 2026-10-23)

## Goal

iOS v1.0.0 (build 358, `1e9238f`) is about to be submitted. Android last caught up at `952860e` (2026-09-25, `android-flighty-parity.md`). Since then iOS has added: telemetry with a consent step in onboarding, the CTP copyright notice, a setting to hide the ticket section, a line title in the line colour, a pinned close button, a swipe hint on the Schedules carousel, a scrolling onboarding, a "notifications denied" note, and a feedback fallback. This plan ports all of that to Android. It adapts each change to Material 3 wherever copying iOS literally would feel foreign on Android.

Branch `mihai/android-release-parity`, off `develop` at `1e9238f`.

## Found while auditing

- **The Android dev build crashed at launch.** `91f6ada` called `view.attribution` inside `DisposableMapEffect`. The Compose `MapboxMap` never installs the legacy attribution plugin, so that call threw an NPE on every start. It was never run on a device or emulator, because the Mapbox token was missing at the time.
  - Fix: Mapbox telemetry is turned off with `TelemetryUtils.setEventsCollectionState(false)`, and the Compose `attribution` slot filters out the "Mapbox Telemetry" row.
  - `TelemetryFreeAttributionDialog.kt` is deleted.
- **The Mapbox scale bar is on by default in Compose.** It sat under the settings button. iOS has none.
- **The map stops at the status bar.** `Scaffold` pads every tab by the status-bar inset, so the map draws a grey band where iOS goes edge to edge. Schedules then adds `statusBarsPadding()` on top of that, so its title is pushed down twice.

## Copy vs adapt

| iOS change | Android | Why |
|---|---|---|
| Telemetry: PostHog + Sentry behind one opt-out; 13 events; `report(error, context)` once per launch | **copy**: same PostHog project (public key committed, like iOS `project.yml`) and Sentry Android SDK | Same funnel across both platforms, with `platform` coming from PostHog's own `$os` |
| Onboarding usage-data toggle; Skip goes to the last page | **copy**: an M3 `Switch` in a card | Consent must come before any event is sent |
| Onboarding pages scroll on small screens; text never truncates | **copy**: `verticalScroll` plus a beacon sized as `min(200dp, 40% of height)` | |
| Settings: Line page → Buy a ticket toggle | **copy**: `SwitchRow` | |
| Settings: Privacy → usage data | **copy** | |
| CTP/Tranzy copyright footer | **copy verbatim**, `translatable="false"` | Required by the CTP open-data terms |
| Help/Privacy/Terms links in the app's language | **adapt**: a `site_url` string resource, RO root and `/en` otherwise | The resource system already picks the language |
| Feedback fallback alert, "Copy email address" | **adapt**: M3 `AlertDialog` and `ClipboardManager` | Android 13+ shows its own "copied" confirmation |
| App icon under the signature; welcome mark | **copy**: always the light store render, in a rounded rect | iOS dropped the dark variant on purpose (3db0d56) |
| Notifications denied note, "Open Settings" | **adapt**: a note row, `ACTION_APP_NOTIFICATION_SETTINGS`, rechecked on resume | |
| Tapping the Friday notification opens the app | **fix**: `setContentIntent` | It was missing on Android |
| Line title in the line colour | **copy** | |
| Close X pinned to the top corner | **copy** | |
| Re-selecting the same line keeps the sheet height | **copy** | |
| Map favourite keeps the shape id | **copy** | |
| Tapping a stop on the selected line shows its name and time | **adapt**: a small callout over the pin, M3 surface | |
| Schedules: "All lines" label always shown, favourites hint dropped | **copy** | |
| Schedules swipe hint: first visit and every 3rd after, until a row is swiped | **adapt**: `pagerState.animateScrollBy(12%)`, then a spring back | A real pager scroll is the native "peek". Skipped when animations are off (animator scale 0). |
| Schedules top fade under the status bar | **copy**: the existing `topFade` from Search, moved to `design/` | |
| Settings top fade | **skip**: the `LargeTopAppBar` collapse is the Android idiom | Decided in the flighty plan |
| Tab bar selected tab in brand purple | **adapt**: M3 `NavigationBar` indicator plus icon/label in `primary` | No haptic on tab switch; Android bars don't buzz |
| Route sync drops stale lines, ignores an empty feed | **copy** | |
| Search favourites newest first | **copy** | |
| Polish: selected bus 1.2×, bus type in the a11y label, haptic on close and arrival rows, arrivals `animateItem`, parallel line-detail loads | **copy** | |
| Replay onboarding fades in | **copy**: `AnimatedVisibility` fade | |
| Debug: reset location permission | **adapt**: open the app's system settings | |

### Not ported (intentional)

- glass
- the iOS detents
- the leave-home Friday path and the "Location stays on your phone" note
- the settings sheet with an X instead of a back arrow
- the debug A/B for the header badge (waiting on the iOS verdict)
- "Simulate Friday departure"

## Steps (commit-sized)

1. `android: fix launch crash in the map attribution, drop the scale bar, map edge to edge`
2. `android: telemetry — posthog + sentry behind one opt-out, the full event set`
3. `android: onboarding asks for usage data, scrolls on small phones`
4. `android: settings — privacy, ticket toggle, ctp notice, localized links, feedback fallback, icon`
5. `android: friday reminder opens the app, denied-notifications note`
6. `android: line sheet — title in line colour, pinned close, keep height on same line, stop callout, polish`
7. `android: schedules — labels, top fade, carousel swipe hint; brand tab bar`
8. `android: sync drops stale lines, search favourites newest first`

Each step: `mise run android:build` + `android:test`, emulator screenshots in light and dark mode, RO and EN.

## Open questions

- **Sentry Android DSN:** done. The `busu-android` project was created in org `mihais-org-c0` on 2026-10-23, and its DSN is committed in `build.gradle.kts` next to the PostHog key.
- **R8 mapping upload:** release stack traces stay obfuscated until the Sentry Gradle plugin uploads the ProGuard mapping. That needs a `SENTRY_AUTH_TOKEN`; Play Console also keeps the mapping.
- **Play Data safety:** it must declare analytics and crash data, the same way the App Store label changed.
- **Release config is out of scope:** versionCode (still 1; iOS uses the commit count), signing and the listing are not covered here. They're tracked in `review/android-parity-and-release.md` section D.

## Progress log

- **2026-10-23:** steps 1–8 implemented in the working tree, not committed yet.
  - Checks pass: `assembleDebug`, `testDebugUnitTest`, `lintDebug` (0 errors) and `assembleRelease` (R8).
  - Emulator checks (Pixel 8 AVD, API 36):
    - the launch crash is fixed and the map is edge to edge
    - the attribution dialog has no telemetry or geofencing rows
    - the line title is in the line colour, and the stop callout shows over the stop
    - Settings shows Line page, Privacy, the copyright notice and the icon signature
    - the denied-notifications note appears after "Don't allow"
    - onboarding: Skip goes to the consent page and the welcome page is centred
    - the Schedules hint plays (checked on a screen recording)
    - RO and dark mode look right
  - PostHog received `onboarding_completed` and `Application Opened` with `environment=development`. Sentry starts only after the user opts in.
- **Deviations:**
  - The selected bus stays at 1.1×. At 1.2× the detailed pins would clip inside Mapbox's annotation bounds.
  - There's no haptic on tab switches, because Android navigation bars don't do that.
  - Mapbox telemetry is turned off with `MapTelemetryImpl(context)`. `TelemetryUtils` is `@RestrictTo`, so lint fails on it.
- **Not verified:**
  - tapping the Friday notification (it only fires 05–12 on Fridays)
  - the feedback fallback dialog (the emulator has Gmail)
  - a physical device
- **2026-10-23, after Mihai tried it:** changes that make Android differ from iOS on purpose.
  - The line sheet has no fade strip behind Next bus / favourite. The buttons float like FABs, and the list's bottom padding clears them.
  - The direction chevron gets its own slot after the title, which wraps to 2 lines. The chevron is centred with the line number.
  - The sheet follows Material 3 standard bottom-sheet styling:
    - 32dp top corners
    - the M3 drag handle (32×4dp, 40% onSurfaceVariant), overlaid on the header instead of stacked above it
    - the X is a tonal 40dp circle placed 8dp in (counting its 48dp touch box), so its centre sits 32dp from the top and side, concentric with the corner
    - the back button gets the same inset on the leading side
  - Why the sheet stays custom: M3's `BottomSheetScaffold` has only two resting heights. Ours is built on the same `AnchoredDraggable` primitive and adds the half height, like Google Maps does.
- **2026-10-23, second round:**
  - The direction title shrinks to its widest line (`hugLines`), so the chevron sits right after the text.
  - Line pills, search line cards and the onboarding cards get the `litCard` rim.
  - The ticket tiles now draw the rim on top of the brand border. In Compose an earlier modifier draws over a later one, so the brand border had been covering the rim.
  - **Settings uses Material 3 Expressive grouped sections** (Mihai's pick over "plain list + hairlines" and "no lines"), like Android 16's Settings:
    - each row is its own segment of a rounded group, on `cardInterior`
    - outer corners are 20dp, inner corners 4dp, and segments are 2dp apart instead of separated by hairlines
    - the Vinerea Verde page uses the same segments
- **Supersedes** `android-flighty-parity.md` item 3 ("title not in line colour"); iOS reversed that in 2caea0b.

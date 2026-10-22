# Android app — port of the iOS app (Kotlin + Compose + Mapbox)

> **Status:** shipped — merged into develop 2026-09-03 (PR #20) · **Updated:** 2026-09-03

Implemented 2026-08-01 on `mihai/android-app` (worktree `busu-cluj-android`), PR #20 → develop. Emulator-verified: live vehicles glide, sheets, search, settings, onboarding, themes; token set locally. Follow-ups after merge: re-home RollingNumber/BusuIcons into design/, "detailed bus markers" server-synced setting, fling-past-peek sheet close, shared-axis LineDetail transition, predictive-back animations, themed launcher icon, home-inference exploration (no CLVisit on Android).

## Goal

Native Android port of the Busu Cluj iOS app in `apps/android`: same flows, same design language (purple palette, rounded type, flat surfaces), Mapbox instead of Apple Maps. Reuses the Convex backend unchanged. v1 parity target = everything except home-inference (Vinerea Verde ships with the 07:30 Friday fallback notification only).

## Context

Feasibility research (2026-08-01, this repo, `develop` @ b443ed5):

- iOS app is 59 files / ~7.1k lines Swift, 62% UI. Single dependency: convex-swift. Everything network goes through Convex (`queries:liveVehicles` + `queries:stopArrivals` subscriptions; `actions:getAllRoutes/getAllStops/getRouteBundle/getRouteSchedule/getDaySchedules/getStopRoutes`; `userPreferences:get/set`, `activity:heartbeat` every 60s foregrounded — arms backend sync crons). No direct Tranzy access, no URLSession, no push, no background refresh.
- Anonymous auth: device-ID UUID (iOS: `DeviceIdentity.swift`). Clerk is backend-only, deferred (`.claude/plans/backlog/clerk-auth-deferred.md`). Android does the same.
- Map: `apps/ios/Sources/Views/TransitMapView.swift` (1266 lines, MKMapView + custom annotation views), `MapViewModel.swift` (345), `VehicleClusterEngine.swift` (129, pure screen-space clustering — ports line-for-line), `MapScreen.swift` (208).
- Design: `DS` tokens (`DesignSystem.swift`), purple-only `TransitPalette.swift` (GTFS colors deliberately ignored; tram darkest → bus lightest), rounded system font everywhere, flat cards, `contentTransition(.numericText())` on live numbers, no looping animations.
- Persistence: SwiftData — `LocalRoute`, `LocalShape`, `ShapeCacheMetadata`, `LocalSchedule`, `FavoriteRoute`; TTLs: routes 2 min, shapes 30 d, schedules 7 d, stale fallback on failure. UserDefaults for appearance/onboarded/notification toggle/device id.
- Screens: 3 tabs (map / schedules / search-dialpad), route sheet (shared map+schedules, detents 220pt/medium/large, map draggable under it), station arrivals sheet, settings sheet, 4-page onboarding, `LineDetailView` full-screen cover. News tab exists but commented out.
- Localization: EN + RO string catalogs (119 strings) — port to `values/strings.xml` + `values-ro/strings.xml`.

## Toolchain (new laptop, clean setup)

Machine-level (brew, one-time):

- `brew install --cask android-commandlinetools` — `sdkmanager`
- `brew install --cask android-studio` — IDE + emulator UI (optional for CLI loop)
- SDK installed via `sdkmanager --sdk_root=$HOME/Library/Android/sdk` (Android Studio's default path so both share it): `platform-tools`, `platforms;android-36`, `build-tools;36.0.0`, `emulator`, ARM64 system image; licenses accepted.

Repo-level (mise, committed):

- `java = "temurin-21"` in root `mise.toml` [tools] (project-scoped; global mise has JDK 25 which AGP doesn't support)
- `[env] ANDROID_HOME` + `JAVA_HOME` for gradle
- tasks `android:build`, `android:test`, `android:run`, `android:emulator` mirroring the `ios:*` pattern

No package.json in `apps/android` — it's a pure Gradle project, invisible to bun/turbo, orchestrated by mise (same as `apps/ios`). Versions pinned in `apps/android/gradle/libs.versions.toml` (Gradle version catalog — the single source of dependency versions). Gradle itself pinned by the checked-in wrapper (`gradlew`).

## Structure

```
apps/android/
├── settings.gradle.kts          # repos incl. Mapbox maven; single :app module
├── build.gradle.kts             # root plugin declarations
├── gradle.properties
├── gradle/libs.versions.toml    # ALL dependency versions live here
├── gradle/wrapper/  gradlew     # pinned Gradle, committed
├── local.properties             # gitignored: sdk.dir + MAPBOX token
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── res/  (strings EN+RO, icons, themes)
        └── kotlin/com/mihaicrisan/busucluj/
            ├── BusuApplication.kt / MainActivity.kt   # single activity
            ├── design/        # Theme, DS tokens, TransitPalette, Card, LineChip, FlowRow…
            ├── data/
            │   ├── convex/    # ConvexService, DTOs
            │   ├── local/     # Room entities/DAOs/db (mirrors SwiftData models)
            │   └── …          # TransitDataRepository, SyncManager, DeviceIdentity
            ├── map/           # MapboxTransitMap, VehicleClusterEngine, marker rendering
            ├── feature/
            │   ├── map/       # MapScreen, MapViewModel, RouteSheet, StationSheet
            │   ├── schedules/ # SchedulesScreen, ScheduleRouteRow, LineDetail
            │   ├── search/    # SearchScreen, DialPad, RouteMatching
            │   ├── settings/
            │   └── onboarding/
            └── notifications/ # FridayTrigger port, NotificationService (fallback only)
```

Stack: Kotlin 2.2.x, Jetpack Compose (Material 3, BOM), single-activity, plain `ViewModel` + `StateFlow` (no DI framework, no nav library — 3 tabs + sheets, state-driven like iOS), Room + KSP, DataStore preferences, kotlinx-serialization, Mapbox Maps SDK v11, `dev.convex:android-convexmobile` (official Kotlin client, same Rust core as convex-swift). minSdk 26, target/compile 36.

## Design mapping decisions

- **Font**: no SF Rounded on Android → bundled rounded font (Nunito) as the app typeface; captions stay default per iOS convention.
- **Mapbox style**: Mapbox Standard/Light+Dark with muted POIs — net-new; tune to match the flat purple look. Token read from `local.properties` → `BuildConfig`/resources; map renders blank without it (build still passes).
- **Markers**: Mapbox ViewAnnotations for vehicle/stop chips (closest match to iOS live UIKit views, supports selection states + dark mode); revisit as bitmap symbol layers only if perf demands.
- **Gliding**: port the iOS diff-and-animate (persist/absorb/split transitions, 0.3 s) driving ViewAnnotation positions with `ValueAnimator` — positions always animator-driven, never data-bound synchronously (see memory: map-passive-marker-animation).
- **Sheets**: route sheet = custom draggable sheet with 3 anchor heights (220 dp / half / full), map interactive underneath — M3 `ModalBottomSheet` scrims the map, so use `BottomSheetScaffold`-style anchored draggable instead. Only the X dismisses.
- Live numbers roll via `AnimatedContent` slide (numericText equivalent). No looping animations. Flat fills, no gradients (except the existing "lit rim" marker treatment which is part of the map language).

## Implementation phases (subagents in this worktree)

Shared-file discipline: phase 0 pre-creates the full version catalog + gradle files; feature agents only add files inside their own package dir. Integration (MainActivity tabs, wiring) happens after, by the lead.

- **0. scaffold (lead)** — gradle project, wrapper, catalog with all deps, manifest, empty theme, CI-able `mise run android:build` green.
- **1a. design agent** — `design/`: tokens, palette, theme (light/dark), Card, LineChip/LineNumber, FlowRow, DepartureCard, typography; preview screens.
- **1b. data agent** — `data/`: Convex client + DTOs, Room schema + TTL sync manager, repository with reconnecting subscriptions, DeviceIdentity, heartbeat.
- **1c. logic agent** — pure ports + unit tests: `VehicleClusterEngine`, `RouteMatching` fuzzy matcher, `FridayTrigger` schedule math (tests mirror `Tests/` on iOS).
- **2a. map agent** — `map/` + `feature/map/`: Mapbox composable, camera, polyline layers (traveled/upcoming split + arrowheads via line-placed symbols), vehicle/stop/station ViewAnnotations with gliding + cluster pop animations, location puck + permission flow.
- **2b. screens agent** — `feature/schedules|search`: schedules list with direction paging, LineDetail, dial-pad search.
- **2c. sheets agent** — RouteSheet (both presentations), StopsTimeline, TimetableView, NextDepartures, StationSheet with pendingArrival hand-off.
- **3. integration (lead)** — MainActivity tabs, sheet choreography, onboarding, settings, notifications fallback, strings EN/RO, final build + lint + unit tests.

## Risks / open questions

- **Convex Kotlin client maturity** — official but younger than swift client; verify subscription/action/mutation parity + reconnect behavior early (data agent spikes it first). Float64 quirk applies (`Double` args, not `Int64`).
- **Mapbox account/token needed from Mihai** — map is blank until `MAPBOX_ACCESS_TOKEN` lands in `local.properties`. v11 needs no secret download token (public maven) — verify at first dependency resolution.
- **AGP/Gradle/Kotlin version drift** — pin what resolves today, verified by green build, all in the catalog.
- **ViewAnnotation perf** at full-city vehicle counts — validate with live data; fallback plan is bitmap symbol layers.
- Home inference deliberately out of scope (no CLVisit on Android; background-location needs Play policy review) — backlog item.
- Play Store release process (signing, listing) — separate plan, not this one.

## Testing

- `mise run android:build` (assembleDebug) green at every phase boundary.
- Unit tests for cluster engine / route matching / friday trigger (`mise run android:test`).
- Manual: emulator (ARM64 AVD) — live vehicles glide, route sheet detents, dial-pad search, RO locale switch. Mihai runs the emulator himself (dev-loop convention).

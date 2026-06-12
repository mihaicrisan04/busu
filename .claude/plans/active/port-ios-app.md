# Port the SwiftUI app from the uni project

> **Status:** in-progress · **Updated:** 2026-06-12

## Goal

Port the working transit-tracking SwiftUI app from the uni project into `apps/ios/Sources/`, talking to the freshly ported `@busu/backend` (shipped in PR #1), keeping the architecture and the hard-won MapKit work, adopting the XcodeGen layout (no committed `.xcodeproj`).

Linear: ticket TBD (workspace integration pending); branch `mihai/bus-port-ios-app` until then.

## Context

**Source** — `/Users/mihai/dev/UBB/Semester5/ma/crud-project-mihaicrisan04`, branch `origin/native` (working tree matches it exactly), dir `native/Busu/Busu/`. ~1,540 lines of Swift. Reference docs at the repo root: `SWIFTDATA_PLAN.md` (589 lines — data-tiering rationale) and `ARCHITECTURE_DEEP_DIVE.md` (817 lines — reactive pipeline, perf numbers).

Architecture (validated by a full source survey 2026-06-12):

- **Three data tiers**: vehicles live via Convex subscription (in-memory only — deliberately NOT mirrored to SwiftData; 400 vehicles × 20s would be 1,200 writes/min); routes in SwiftData with a 2-min background sync; shapes/stops lazy-loaded on demand and cached forever (~110k shape points ≈ 4.4 MB on disk, `ShapeCacheMetadata` tracks what's downloaded).
- **Services**: `ConvexService` (client singleton + unused deviceId), `TransitDataRepository` (main-thread observable: vehicles subscription + SwiftData routes + lazy fetches), `SyncManager` (actor; routes sync + shape downloads, with a `DownloadProgress` observable bridging actor→main thread), `FavoritesManager` (**local-only** SwiftData CRUD — never talks to the backend).
- **ViewModels**: `MapViewModel` (selection + concurrent shape/stops loading with proper task cancellation), `RoutesViewModel` (filter/search).
- **Views**: `TransitMapView` (399-line MKMapView wrapper — differential annotation updates via set subtraction, custom cluster bubble layout, colored polylines; the hard-won part), `RouteSheet`, `RoutesListView`, `FavoritesSheet`, `ContentView` (sheet detents + navigation).

**Convex API the app calls** — all exist verbatim in the shipped backend: subscription `queries:vehicles`; actions `actions:getAllRoutes`, `actions:getTripsForRoute` (`{routeId}`), `actions:getStopsForTrip` (`{tripId}`), `actions:getShapeForTrip` (`{shapeId}`). No renames needed.

**Target** — `apps/ios/`: XcodeGen `project.yml` (bundle `com.mihaicrisan.busucluj`, iOS 17.0 target, SWIFT_VERSION 5.0, ConvexMobile SPM `from: 0.4.0`), `Sources/` has scaffold `BusuApp.swift`, `Config.swift`, `ContentView.swift`. Dev loop per the `ios-dev-loop` skill (`mise run ios:generate|build|run`, never open Xcode).

**Versions**: uni app pins ConvexMobile 0.7.0; latest is 0.8.1 (2026-02-20) and still has **no one-shot query** (subscribe/mutation/action only — verified), so the backend's `actions.ts` wrappers stay. The subscribe API surface changed across 0.x (Publisher → async stream variants); expect small fixes in `TransitDataRepository`/`SyncManager` when bumping.

## Approach

File-by-file port, building after each chunk (`mise run ios:build`), preserving the architecture — it's well-designed and documented. Adaptations:

- **NEW — heartbeat wiring** (the one real behavioral change): the backend's realtime crons are gated on `activity:heartbeat` (PR #1). Without it the map shows stale vehicles. Add a small heartbeat hook to the app lifecycle: fire the mutation immediately on `scenePhase == .active`, repeat every 60s while active (idle threshold server-side is 5min), stop on background. Lives in `ConvexService` (it owns the client); called from `BusuApp`. First vehicles appear within ≤20–40s of a cold open (heartbeat arms crons → first 20s tick).
- **Favorites stay local-only** (match source behavior): `FavoritesManager` + `FavoriteRoute` port as-is; the backend's deviceId `favorites` API stays dormant. Server-synced favorites belong to the clerk-auth plan (accounts make them meaningful). The unused deviceId generator in `ConvexService` is dropped.
- **Drop dead code** (repo style — no remnants): `Models/Route.swift` (real-time route model; UI exclusively uses `LocalRoute`) and `Models/Persistence/LocalStop.swift` (never populated — stops render from action DTOs). Their schema entries go too; no migration concerns pre-release.
- **ConvexMobile → 0.8.1**: bump `project.yml` to `from: "0.8.1"`, fix any subscribe-API drift during the Services chunk. Porting against 0.7.0 idioms first and bumping later would just churn the same files twice.
- **Keep MKMapView wrapper** (backlog open question resolved): clustering + differential updates + bubble math are the hard-won 399 lines; SwiftUI `Map` still can't do custom clustering well. Port verbatim, don't refactor.
- **Stay on Swift 5** for the port (backlog open question, recommendation): Swift 6 strict concurrency on actor-bridging code (`SyncManager`/`DownloadProgress`) is a migration of its own; do it as a follow-up once the port is stable.
- `Config.swift` reads the deployment URL — see prerequisite below.

**Deployment**: busu-cluj adopted the uni project's dev deployment `dev:doting-goat-970` (decided 2026-06-12) — `https://doting-goat-970.convex.cloud`, the exact URL the uni app already hardcodes in `Config.swift`. TRANZY env vars and all GTFS data (incl. ~110k shape points) are already on it. `Config.swift` here uses that URL; a local anonymous deployment (`CONVEX_AGENT_MODE=anonymous bunx convex dev`) remains an option for offline dev.

Alternatives considered: rewriting data layer around `@Observable`/Swift 6 — rejected, port-then-modernize; SwiftUI Map — rejected above; syncing favorites via deviceId now — rejected, clerk-auth makes it obsolete.

## Implementation steps (commit-sized)

1. **Project config** — bump ConvexMobile to `from: "0.8.1"` in `project.yml`; `mise run ios:generate` + build the empty scaffold.
2. **Models** — port `Models/{Vehicle,Trip,Stop,Shape}.swift` and `Models/Persistence/{LocalRoute,LocalShape,ShapeCacheMetadata,FavoriteRoute}.swift` (skip `Route.swift`, `LocalStop.swift`); SwiftData schema in `BusuApp.swift`. Build.
3. **Services** — port `ConvexService` (minus deviceId, plus heartbeat: scenePhase hook + 60s timer), `SyncManager`, `FavoritesManager`, `TransitDataRepository`; fix ConvexMobile 0.8.x API drift here. `Config.swift` gets the deployment URL. Build.
4. **ViewModels** — `MapViewModel` (preserve task cancellation), `RoutesViewModel`. Build.
5. **Views** — `TransitMapView` verbatim (differential updates, clustering, polylines), `RouteSheet`, `RoutesListView`, `FavoritesSheet`, `ContentView` (detents + navigation). Build + `mise run ios:run`.
6. **End-to-end verification + polish** — against the local deployment with live Tranzy data (testing plan below); fix what falls out; screenshot for the PR.

## Risks / edge cases

- **ConvexMobile 0.7.0 → 0.8.1 drift** is the main unknown — contained in `TransitDataRepository.start()` and `SyncManager` fetch helpers. If 0.8.1 breaks badly, fall back to pinning 0.7.0 (`exactVersion`) and file the bump as follow-up.
- **iOS 17.0 target vs source built at 26.0**: the app uses nothing newer than SwiftData (17) + presentationDetents (16.4), so 17.0 should hold; if a stray newer API sneaks in, prefer replacing it over raising the floor.
- **Cold-open UX with gating**: subscription connects before crons arm → map may be empty/stale for up to ~40s on the very first open after idle. Acceptable for now; if it feels bad, options later: backend keeps last positions (already does — table persists), client shows "updating…" state based on vehicle `timestamp` staleness.
- **Simulator → localhost** works; on-device testing against the local deployment needs the Mac's LAN IP in `Config.swift` (or just wait for the cloud deployment).
- `@ConvexInt`/`@ConvexFloat` property wrappers must still exist in 0.8.1 (numeric decoding); if renamed, models need a mechanical update.

## Decisions (review, 2026-06-12)

1. Dead code dropped in the port: `Route.swift`, `LocalStop.swift`, and the deviceId generator.
2. Heartbeat lives in `ConvexService`.
3. ConvexMobile bumped to 0.8.1 during the port; API drift fixed once in the Services chunk.

## Testing plan

- `mise run ios:build` green after each chunk; biome doesn't apply (Swift) — `mise run ios:format` before commits.
- Backend side: the `dev:doting-goat-970` deployment runs the shipped backend (crons execute server-side; no local `convex dev` needed for app testing).
- `mise run ios:run`: within ~40s of launch the map shows live vehicles (heartbeat → crons → subscription). Convex logs show `activity:heartbeat` every ~60s while foregrounded, and the realtime crons disarming ~5min after the app is backgrounded.
- Tap a vehicle → route sheet: badge/long name, shape polyline downloads with progress pill on first view (instant on second — cache hit), stops list with times.
- Routes list: filter chips (bus/tram/trolley) + search; favorite a route → appears in FavoritesSheet, survives app relaunch; tapping it filters the map.
- Clustering: zoom out over the city center → 2/3/4+ bubble clusters render; zoom in → smooth declustering, no annotation flicker (differential updates working).
- Screenshot via `ios-dev-loop` for the PR.

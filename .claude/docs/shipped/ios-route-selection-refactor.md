# Refactor: make route selection just work (backend-enriched vehicles + stable map)

> **Status:** shipped (PR #3, merged to main 2026-06-13) · **Updated:** 2026-06-13
>
> Core refactor shipped. Follow-ups split into their own plans in `.claude/plans/review/`:
> `ios-route-polyline.md` (now both-directions), `ios-shape-cache-ttl.md`,
> `ios-bus-dot-theming.md`; sheet redesign in `backlog/ios-route-sheet-redesign.md`.

## Goal

Tap a bus badge → the map immediately hides everything except that route's vehicles, draws the route polyline, and the sheet shows route details — no stuck loading, no crashes. Move the relational lifting (vehicle → route → trip → shape → stops) into the Convex backend so the app consumes ready-made data instead of stitching joins client-side.

Linear: ticket TBD; branch `mihai/bus-route-selection-refactor` on top of the port branch (port shipped as PR #2). Open questions resolved 2026-06-12: PR slicing = separate PRs (this branch); seed dev = approved; staleness filter = skip for now, decide during step 8; direction toggle = deferred.

## Context — what's actually broken (measured on dev `doting-goat-970`, 2026-06-12)

Live-data audit of the `vehicles` table (431 rows):

| problem | count | user-visible effect |
|---|---|---|
| `routeId == null` (parked / not in service) | 190 | meaningless fleet-number bubbles ("849") clutter the map; tapping one → sheet stuck on "Loading route details…" **forever** (`MapViewModel.selectVehicle` guard returns early, `selectedRoute` stays nil, `RouteSheet` has no timeout/fallback) |
| `routeId` not present in `routes` (142, 143) | 2 | same stuck-loading trap |
| no coordinates | 22 | filtered client-side today, but wasted payload |
| no `tripId` | ~297 | trip fallback needed (Tranzy marks `trip_id` optional) |

Other defects found during port verification:

- **Crash**: MapKit clustering KVO race — `Collection <NSConcreteHashTable> was mutated while being enumerated` in `MKAnnotationManager.observeValueForKeyPath`. Triggered by `TransitMapView.updateAnnotations` doing removes + adds + animated `coordinate` mutations in one synchronous pass over ~430 clustered annotations every 20s tick. Reproduced on sim 2026-06-12 22:09 (crash report `~/Library/Logs/DiagnosticReports/Busu-2026-06-12-*.ips`).
- **Stale badges**: annotations are created with `routeShortName` captured at add-time; the update pass writes `annotation.routeShortName` but the visible `VehicleAnnotationView` label is only set in `configure()` (called on dequeue) → badges show fleet labels until the annotation is removed/re-added.
- **Subscription death**: `TransitDataRepository.startVehicleSubscription` uses `.replaceError(with: [])` — first transient error *completes* the publisher; vehicles silently freeze until app relaunch.
- **Dead accessibility pill**: `RouteSheet` checks `wheelchairAccessible == "1"`; real values are string enums (`WHEELCHAIR_ACCESSIBLE` | `WHEELCHAIR_INACCESSIBLE` | `UNKNOWN` | `NO_VALUE`; bike: `BIKE_ACCESSIBLE` | `BIKE_INACCESSIBLE` | `UNKNOWN`) per the Tranzy OpenAPI spec (`https://api.tranzy.ai/v1/opendata/openapi.json`) and confirmed in live data.
- **Empty schedule tables**: `stops`, `stopTimes`, `agencies` have 0 rows on dev. The hourly/daily STATIC_CRONS for them ARE registered (verified via `cronManager:listAllCrons`) — `@convex-dev/crons` interval crons first fire one full interval after registration. Until seeded, every stops timeline renders empty.
- **Unused models**: `Trip.swift`, `Stop.swift`, `Shape.swift` (property-wrapper variants) are dead — the app only uses the Plain DTOs for action decoding. `ConvexService` deviceId was already dropped in the port.

Key joins (verified):

```
vehicles.routeId  → routes.routeId    (badge = routes.routeShortName — NEVER vehicle.label)
vehicles.tripId   → trips.tripId      ("{routeId}_{directionId}", 2 per route, directions 0/1)
trips.shapeId     → shapes.shapeId    (order by shapePtSequence = polyline)
trips.tripId      → stopTimes.tripId  (order by stopSequence) → stops.stopId (timeline)
```

Relevant files:

- backend: `packages/backend/convex/{queries,actions,schema,cronManager,activity}.ts`, `convex/tranzy/*`
- iOS: `apps/ios/Sources/Services/{TransitDataRepository,SyncManager,ConvexService}.swift`, `ViewModels/MapViewModel.swift`, `Views/{TransitMapView,RouteSheet,ContentView,FavoritesSheet,RoutesListView}.swift`, `Models/*`

## Approach

**Backend does the joins; the app renders.** Two new API surfaces replace the client-side stitching:

1. **`queries:liveVehicles`** (subscription) — replaces `queries:vehicles` for the map. Server-side: filter to displayable vehicles (`routeId` present *and* resolvable in `routes`, coordinates present) and **enrich** each with `routeShortName`, `routeColor`, `routeType` joined from `routes` (one in-memory map per evaluation; 169 routes — cheap). Effects:
   - the badge is always the route short number, available the instant a vehicle appears — no client `routeMap`, no fleet-label fallback, no stale badges;
   - parked/orphan vehicles never reach the app — kills the stuck-loading trap *and* roughly halves annotation count (431 → ~240), shrinking the clustering-crash surface;
   - vehicle taps always have route identity → the sheet header renders synchronously.

2. **`actions:getRouteBundle({ routeId, tripId?, includeShape? })`** — one round-trip for the whole sheet: `{ route, trips, activeTrip, shape?, stops }`. `activeTrip` = the matching `tripId` if the tapped vehicle has one, else direction 0. `includeShape: false` lets the client skip the heavy polyline payload on SwiftData cache hits. Replaces the 3 sequential actions (`getTripsForRoute` → `getShapeForTrip` ∥ `getStopsForTrip`); those wrappers (and other unused action wrappers) get deleted — no remnants.

3. **Seed schedule data** — one-shot `convex run` of `tranzy/stops:fetchStops`, `tranzy/stopTimes:fetchStopTimes`, `tranzy/agencies:fetchAgencies` on dev (data-mutating: needs explicit user approval), or just wait for the hourly crons. Either way the app must render an explicit "schedule unavailable" empty state, not a spinner.

**iOS selection model.** `MapViewModel` gets a real selection state: selecting a vehicle (or a favorite) selects its **route**:

- map shows only `vehicles.filter { $0.routeId == selected }` (client-side filter of the already-live list — instant, no resubscribe latency) + the polyline;
- sheet header renders immediately from the enriched vehicle; only shape/stops load async via `getRouteBundle` (task-cancellation pattern preserved);
- favorites tap selects the route even when no vehicle is live (bundle is keyed by routeId, not by a vehicle);
- clearing selection restores the full map.

**Map stability** (`TransitMapView.updateAnnotations`):

- skip no-op coordinate writes (compare lat/lon before mutating — most vehicles don't move between ticks);
- split the pass: removes + adds first, then animated coordinate mutations deferred one runloop turn (`DispatchQueue.main.async`) so MapKit's cluster recompute never overlaps the KVO cascade — this targets the `NSConcreteHashTable` crash directly;
- refresh visible annotation views' labels in the update pass (fixes stale badges as defense-in-depth; enrichment mostly removes the cause);
- selection mode renders ~2–10 annotations, further shrinking the race window.

**Subscription resilience**: wrap the subscribe in a retry loop (`for try await … catch → sleep(2s) → resubscribe`) instead of `.replaceError(with: [])`.

**What stays**: SwiftData `LocalRoute` sync (routes list/search + favorites metadata), shape cache (`LocalShape`/`ShapeCacheMetadata` — ~110k pts, 4.4 MB), local-only favorites, heartbeat wiring, the persistent bottom-sheet UX, the MKMapView wrapper + cluster bubble views.

**Alternatives rejected**: `queries:vehiclesByRoute` subscription swap on selection (resubscribe latency + more moving parts; client filter of ≤300 rows is free); SwiftUI `Map` rewrite (still no custom clustering); staleness filter server-side cut at N minutes (needs live observation first — see open question 3).

## Implementation steps (commit-sized)

1. **Backend — `liveVehicles`**: new enriched+filtered query in `queries.ts`; delete `queries:vehicles` (and `vehiclesByRoute` if nothing else uses it). Validator/DTO shape: `{ _id, label, latitude, longitude, speed, timestamp, routeId, tripId, routeShortName, routeColor, routeType, wheelchairAccessible, bikeAccessible }`. Verify via dashboard/`convex run`.
2. **Backend — `getRouteBundle`**: `queries:routeBundle` (route + trips + activeTrip resolution + shape via `by_shape_sequence` + stops via existing `stopsForTrip` logic) + thin action wrapper in `actions.ts`; delete `getTripsForRoute`, `getShapeForTrip`, `getStopsForTrip`, `getRouteById`, `getRouteByShortName` wrappers (keep `getAllRoutes` for `SyncManager`). `bun run typecheck`.
3. **Seed schedule data** (user approval required): one-shot runs of `fetchStops`, `fetchStopTimes`, `fetchAgencies` on dev; verify counts > 0.
4. **iOS — models/DTOs**: `Vehicle` gains enriched route fields; add `RouteBundle` DTOs; delete unused `Trip.swift`, `Stop.swift`, `Shape.swift`; wheelchair/bike string-enum helpers on `Vehicle`. Build.
5. **iOS — repository**: subscribe to `liveVehicles` with retry loop; `fetchRouteBundle(routeId:tripId:includeShape:)` replacing the 3 fetches; drop `routeMap` from the map path (keep `routes` for the list). Build.
6. **iOS — selection flow**: `MapViewModel` route-selection state (filtered vehicles, bundle load with cancellation, shape-cache fast path); `ContentView`/`FavoritesSheet` select routes (favorites work with 0 live vehicles); `RouteSheet` instant header, async stops section with explicit "schedule unavailable" empty state, enum-correct accessibility pills. Build.
7. **iOS — map stability**: no-op coordinate skip, two-phase annotation updates, visible-label refresh, selection-mode filtering in `TransitMapView`. Build + `mise run ios:run`.
8. **End-to-end verification + screenshots** (testing plan below); fix fallout; update plans + PR.

## Risks / edge cases

- **Selected route with 0 live vehicles** (favorites path): polyline + stops render, vehicle layer empty — must not look broken; show route header from bundle.
- **Vehicle disappears mid-selection** (goes out of service between ticks): keep selection on the *route*; the tapped vehicle annotation may vanish — sheet stays.
- **`liveVehicles` payload**: ~240 × ~15 fields every 20s — fine; revisit if Tranzy fleet grows.
- **MapKit race not fully killed**: the two-phase + no-op-skip + smaller fleet shrinks the window drastically but the bug is Apple's; if it still reproduces, fallback is remove/re-add instead of coordinate mutation (loses the slide animation) — decide only on evidence.
- **stopTimes payload size**: Tranzy `stop_times` for all trips may be large for the hourly cron (action runtime limits) — if the one-shot fails, page it; that's backend follow-up work, not this plan.
- **ConvexMobile decode of enriched DTO**: Int fields still need `@ConvexInt`/`@OptionalConvexInt` wrappers (numbers arrive as float64).

## Open questions (answer before/at implementation)

1. **PR slicing** — recommendation: ship the finished port branch as PR now (faithful port + dyld crash fix, builds green, verified live), then this refactor as its own PR on top. Alternative: fold everything into one bigger PR.
2. **Seeding dev**: approve the three one-shot `convex run`s on `doting-goat-970`? (Otherwise stops stay empty until the hourly cron fires.)
3. **Staleness filter**: hide vehicles whose `timestamp` is older than ~10 min from `liveVehicles`? Needs a look at live in-service data first (at audit time the crons were disarmed, so all 431 read stale — not representative). Default: skip for now, decide during step 8.
4. **Direction toggle** in the route sheet (data is ready: 2 trips per route): recommend deferring to a follow-up UX pass.

## Testing plan

- `bun run typecheck` + `bun run lint` (backend); `mise run ios:build` per chunk; `mise run ios:format` before commits.
- Dashboard: `liveVehicles` returns only enriched in-service vehicles (no null-route rows, no 142/143); `getRouteBundle` for route 82 returns route M43 + 2 trips + sorted shape + stops (post-seed).
- Simulator (`mise run ios:run`):
  - cold open → badges are route short numbers from the first paint (no fleet labels, ever);
  - tap a bus → **instant** sheet header (badge/long name), map collapses to that route's vehicles + polyline; stops timeline appears (or explicit empty state pre-seed);
  - close sheet → full map restores;
  - favorite a route with no live vehicles → tap favorite → polyline + header render;
  - soak ≥10 min with live ticks + zoom/pan over the center (clustering churn) → no crash, no frozen vehicles after toggling network (subscription retry);
  - heartbeat behavior unchanged (logs: `activity:heartbeat` ~60s, crons disarm ~5 min after background).
- Screenshots for the PR via `ios-dev-loop`.

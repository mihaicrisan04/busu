# Stop arrivals + map stations

> **Status:** in-progress (built + green; pending simulator verification) · **Updated:** 2026-06-14

## Decisions taken (were open questions)

- **ETA: distance-based** — forced by the data (no scheduled stop times; see the
  finding below). `AVG_SPEED_KMH = 18`, tune later.
- **No scheduled fallback** — CTP schedules are line-level, not per-stop, so an
  empty arrivals list just shows "no buses approaching".
- **Stations: only when no route is selected** (a selection draws its own
  coloured stops); zoom-gated (`region.span.latitudeDelta < 0.02`) + viewport-culled.
- **Stop view: arrivals only** — dropped the "lines here" chips / placeholder.
- **Reactive subscription** (confirmed convex-swift `subscribe(with:)` takes args),
  no polling fallback needed.

## What shipped (commits on `develop`)

1. backend `stopArrivals` + `allStops` queries (+ action wrappers), validated on dev.
2. ios `StopArrival` model, `StopArrivalsModel` subscription, `StopArrivalsView`
   cards; replaced the `StopDetailView` placeholder in the route sheet; tap an
   arrival → `selectVehicle` (map) / drill into the line (schedules tab).
3. `PlainStop` + `repository.allStops`; map `StationAnnotation` layer (zoom-gated,
   culled) + `StationArrivalsSheet`; tap a station → arrivals → tap a bus → select.

Remaining: simulator pass (both entry points, light/dark, ETA sanity, map perf,
station zoom threshold tuning).

## Goal

Two related features that both center on a **stop**:

1. **Stop arrivals** — when viewing a stop, show a **live, ETA-ordered list of the
   buses approaching it** ("line N · destination · 4 min"). Tapping one **moves the
   view to that actual bus** (selects it). Design: **minimalist, like the search-tab
   cards** (`LineCard`) — that's the foundation for the view.
2. **Map stations** — show **station dots on the map when zoomed in** past a
   threshold; **hide them when zoomed out**. Tapping a station opens the same stop
   arrivals view.

They integrate: a map station tap and the in-sheet stop tap both land on the
arrivals view. Ticket: BUS-? (create in Linear). Branch off `develop`.

## Context (files)

- **Backend:** `packages/backend/convex/queries.ts` (add `stopArrivals`, `allStops`),
  `actions.ts` (one-shot wrappers), `schema.ts`. Joins per
  `.claude/docs/transit-data-model.md`: `stopTimes.by_stop`, `stopTimes.by_trip_sequence`,
  `trips.by_trip_id`/`by_route`, `routes.by_route_id`, `vehicles.by_trip`,
  `stops.by_stop_id`. The realtime `vehicles` table refreshes ~20s while clients
  are active (heartbeat-gated).
- **iOS realtime:** `TransitDataRepository.startVehicleSubscription` is the
  subscribe pattern (`convex.subscribe(to:"queries:liveVehicles", yielding:)`);
  `ConvexService`. Actions are used for one-shots (`getRouteBundle`, etc.).
- **Stop view:** `apps/ios/Sources/Views/StopsView.swift` — `StopDetailView` is the
  current **placeholder to replace**; `StopsTimeline`/`StopTimelineRow` tap →
  `RouteSheet.selectStop` shows `StopDetailView` **in place** (back chevron returns).
- **Map:** `apps/ios/Sources/Views/TransitMapView.swift` — `StopAnnotation` /
  `StopAnnotationView` already exist (route-stop dots, `collisionMode = .circle`,
  `displayPriority = .defaultLow`); `updateStops` draws the **selected route's**
  stops; `recompute` computes `zoomScale = mapWidth / visibleMapRect.width`;
  `didSelect` handles taps (stops currently just keep their callout);
  `regionDidChangeAnimated` fires on camera idle. `MapScreen`, `MapViewModel`.
- **Card design:** `LineComponents.swift` (`LineCard`, `LineNumber`),
  `DesignSystem.swift` (`litCard`). `Color.forRouteType` for chip/number colour.
- **Selecting a bus:** `MapViewModel.selectVehicle(_:)` (what "move to that bus" calls).

## Part 1 — Stop arrivals

### Backend: `stopArrivals(stopId)` — reactive query

Returns the buses approaching the stop, sorted by ETA. Reads `vehicles`, so as a
Convex query it **re-runs on every realtime sync** → subscribers get live updates.

**IMPORTANT FINDING (validated on dev):** the Cluj GTFS `stopTimes` carry **no
scheduled times** — `arrivalTime`, `departureTime`, and `shapeDistTraveled` are
all empty across every one of the ~4083 rows. So the originally-planned
schedule-relative ETA is **impossible**. The only per-stop data is `stopSequence`
+ stop coordinates. Vehicle `speed` is unusable as a basis too (~76% report 0,
i.e. stopped at sample time). **ETA is therefore distance-based** against a fixed
average transit speed (`AVG_SPEED_KMH = 18`), which is stable and counts down as
the bus advances. Validated against P-ța Mărăști (stopId 169): ETAs ascending,
~2 min/stop, passed buses excluded.

Algorithm:
1. `stopTimes.by_stop(stopId)` → serving entries; build `targetSeq: tripId → stopSequence`.
2. `vehicles.collect()` → keep those whose `tripId` is in `targetSeq`, with `routeId`
   and coordinates present.
3. Group those vehicles by `tripId`. For each such trip, load its ordered stops
   once: `stopTimes.by_trip_sequence(tripId)` joined to `stops.by_stop_id` for coords.
4. Per vehicle: find its **nearest stop on the trip** by haversine to position →
   `nearestIdx`. If `nearestIdx <= targetIdx` (not yet passed),
   `distKm = haversine(bus→nearest) + Σ along-route segments nearest→target`,
   `etaMinutes = round(distKm / AVG_SPEED_KMH × 60)`, `stopsAway = targetIdx − nearestIdx`;
   otherwise drop it (already passed).
5. Enrich: `routes.by_route_id` → `routeShortName`, `routeType`, `routeColor`;
   `trips` → `tripHeadsign`.
6. Sort by `etaMinutes` asc (tiebreak `stopsAway`).

Return: `[{ vehicleId, label?, routeId, routeShortName, routeType, routeColor?,
tripId, headsign, etaMinutes, stopsAway }]`.

**ETA caveat:** distance/speed estimate, not a prediction (no schedule data, no
routing engine). Surface it as an estimate in the UI; tune `AVG_SPEED_KMH` later.

**No scheduled fallback possible:** the CTP `schedules` table is line-level (two
terminal departure lists), not per-stop, so we can't synthesize a per-stop
scheduled arrival for stops with no live bus. Empty state = "no buses approaching".

### Client: subscription + view

- Model `StopArrival: Decodable` mirroring the return.
- Repository `subscribeStopArrivals(stopId:)` →
  `convex.subscribe(to:"queries:stopArrivals", with:["stopId": Double(stopId)], yielding:[StopArrival].self)`.
  **Risk:** confirm convex-swift `subscribe(with:)` accepts args (the action calls
  already pass `with:`); **fallback** = action `getStopArrivals` polled every ~20s.
- `StopArrivalsView` — a `LineCard`-style list:
  - each row: colored `LineNumber` + headsign (destination) + **ETA** trailing
    ("4 min" / "now"), on a `litCard` surface, full-width tappable.
  - `TimelineView(.everyMinute)` to count the ETA down between server pushes.
  - empty state: "No buses approaching right now".
- Replace `StopDetailView`'s placeholder body with `StopArrivalsView` (keep the
  nav-bar stop name + back chevron the sheet already provides). Decide whether to
  keep the "lines here" chips — **default: arrivals only** (cleaner).
- Tap an arrival → `onSelectArrival(vehicleId)`. Host resolves the live `Vehicle`
  (`repository.vehicles.first { $0.id == vehicleId }`) and calls
  `mapVM.selectVehicle(_:)` → the sheet swaps to that bus's route sheet (the map
  path already swaps in place). If the vehicle is gone (out of service), disable
  the row.

## Part 2 — Map stations

### All stops data

- Backend `allStops()` query → all `stops` (~913 rows); action `getAllStops`.
- Client caches like `routes` (SwiftData via `SyncManager`, or a `@Published
  allStops` fetched once on launch + periodic refresh). Static reference data.

### Map layer (zoom-gated)

- `TransitMapView` gains `stations: [PlainStop]` + `onStationTap: (PlainStop) -> Void`.
- A **separate annotation subclass** (e.g. `StationAnnotation`) so it never clashes
  with the selected-route `StopAnnotation` layer (`currentStops`).
- Show stations **only above a zoom threshold** (derive from `zoomScale` /
  `region.span`; pick a cutoff by testing), and **cull to the visible map rect** so
  only on-screen ones are added. Recompute on `regionDidChangeAnimated` (already the
  camera-idle hook). Remove all when zoomed out below the threshold.
- Reuse `StopAnnotationView` styling (neutral colour for generic stations). Rely on
  `collisionMode = .circle` + `displayPriority` to thin crowding.
- `didSelect` for a `StationAnnotation` → `onStationTap(stop)`.
- **Open:** show stations **only when no route is selected** (avoid clutter on a
  selection that already draws route stops) vs **always when zoomed in**. Default:
  **only when no active selection**.

### Presenting arrivals from a station tap

- `MapScreen`: `@State selectedStation: PlainStop?` → `.sheet(item:)` presenting
  `StopArrivalsView`. Tapping an arrival → dismiss + `mapVM.selectVehicle(_:)` →
  the bus route sheet opens. (Reuses the same arrivals view as the in-sheet path.)

## Steps (commit-sized)

1. **Backend arrivals** — `stopArrivals` query (+ `getStopArrivals` action
   fallback). Deploy to **dev** (`convex dev --once`), validate with
   `runOneoffQuery` against a known busy stop (e.g. Primăverii).
2. **Arrivals view** — `StopArrival` model, repository subscription, `StopArrivalsView`
   cards, replace `StopDetailView` placeholder, wire tap → `selectVehicle`. Build.
3. **All stops** — `allStops` query + action + client cache. Build.
4. **Map stations** — `StationAnnotation` layer, zoom gate + viewport cull, tap →
   arrivals sheet in `MapScreen`. Build.
5. **Verify** — both entry points; light/dark; ETA sanity; map perf with many dots.

## Edge cases / risks

- **convex-swift `subscribe(with:)` args** — verify; else action + ~20s poll.
- **ETA accuracy** — schedule-relative, no live prediction; label as an estimate.
- **Vehicle vanishes** between list render and tap — handle (disable/skip).
- **Map perf** — never add all 913 dots; zoom-gate + viewport cull + collision.
- **Layer clash** — keep global stations separate from route-stop annotations.
- **No-service stops / overnight** — empty arrivals state; (optional scheduled fallback).
- **Heartbeat** — arrivals only meaningful while realtime sync is armed (a client is active); fine since the user is in-app.

## Testing

- Dev deploy + `runOneoffQuery` for a busy stop: arrivals present, ETAs ascending,
  passed buses excluded.
- Simulator: in-sheet stop tap → arrivals list, ETAs count down, tap → that bus
  selected and centered. Map: zoom in → stations appear, zoom out → gone, tap a
  station → arrivals, tap an arrival → bus route sheet.

## Open questions

- Live-only arrivals vs merge the next **scheduled** departure as a fallback row.
- Global stations **always when zoomed** vs **only when no selection**.
- Keep "lines here" chips in the stop view, or arrivals only (default: arrivals only).
- Subscription vs polled action for the arrivals stream.

## Links

`.claude/docs/transit-data-model.md`, `.claude/docs/design-system.md`,
[[design-inspiration-transit]], `ios-transit-redesign.md` (the StopDetailView this fills in).

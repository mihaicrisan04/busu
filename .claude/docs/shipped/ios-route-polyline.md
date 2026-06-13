# Show the route polyline(s) when a bus is tapped

> **Status:** shipped · **Updated:** 2026-06-13

## Goal

Tap a bus → draw the route's line on the map. Show **both directions**: the
direction the bus is travelling at full opacity, the opposite direction dimmed.
Get the points from the GTFS relations, render them in sequence order,
clear/swap cleanly on selection change.

Part of the active refactor (`.claude/plans/active/ios-route-selection-refactor.md`).
The single-direction version is already implemented uncommitted on
`mihai/bus-route-selection-refactor`; **both-directions is new work** (backend
bundle + client render change).

## Context — the data path

Per `.claude/docs/transit-data-model.md`:

```
vehicle (tapped) ──tripId──▶ trips ──shapeId──▶ shapes   (order by shapePtSequence)
                  └─routeId─▶ routes            (polyline color = routeColor)
```

A route has **2 trips** (directions 0 and 1), each with its own `shapeId`. Cluj
convention: `tripId == "{routeId}_{directionId}"` and `shapeId == tripId`, so a
route has shapes `{routeId}_0` and `{routeId}_1`. Verified on dev: route 82 →
trips `82_0`/`82_1`, ~322 points each, sequence-ordered.

Relevant files: `packages/backend/convex/queries.ts` (`routeBundle`),
`apps/ios/Sources/Models/RouteBundle.swift` (DTO),
`apps/ios/Sources/ViewModels/MapViewModel.swift` (`loadDetails`),
`apps/ios/Sources/Views/TransitMapView.swift` (`updateOverlay`, `ColoredPolyline`),
`apps/ios/Sources/Services/{TransitDataRepository,SyncManager}.swift`.

## Approach

- **Backend** — extend `queries:routeBundle` to return **both directions'**
  shapes instead of just the active one. Iterate the route's `trips`, fetch each
  trip's shape (ordered by `shapePtSequence`), return:
  ```
  { route, trips, activeTrip, shapes: [{ tripId, directionId, shapeId, points }], stops }
  ```
  `activeTrip` still identifies the full-opacity line (tapped vehicle's `tripId`,
  else direction 0). `stops` stays the active trip's timeline only — the sheet is
  about the bus you tapped; only the *map* shows both lines. Rename the
  `includeShape` arg to `includeShapes` (still skips the heavy points payload when
  the client has them cached).
- **Client** — `MapViewModel` holds an ordered list of route shapes plus which is
  active. Cache each shape in SwiftData keyed by its own `shapeId` (already works;
  now 2 rows of metadata per route). Publish `[(coords, isActive)]`.
- **Render** (`TransitMapView`) — draw **2 `ColoredPolyline`s**:
  - inactive direction first (drawn underneath), route color at **~0.35 opacity**;
  - active direction on top, full opacity.
  Add an `alpha`/`isActive` flag to `ColoredPolyline` and apply
  `strokeColor.withAlphaComponent(...)` in `rendererFor`. Remove/replace **both**
  overlays on selection change.

## Decisions

1. **Both directions, inactive dimmed** — active = full opacity on top; opposite
   direction = same route color at ~0.35 opacity underneath. (Optional polish:
   slightly thinner inactive line — decide visually.)
2. **Keep shapes bundled in `routeBundle`** — one round-trip for the whole sheet;
   no dedicated `shapeForRoute` query.
3. **Safe-case for missing shapes** — every route has shapes in practice, but if a
   trip has no shape rows, draw the one(s) that exist; if none, no polyline and
   the sheet still renders. Route with only one trip → draw just that direction.

## Implementation steps (commit-sized)

1. **Backend**: `routeBundle` returns `shapes: [{tripId, directionId, shapeId,
   points}]` for all trips; `includeShape` → `includeShapes`. `bun run typecheck`;
   verify on dev (`convex run`).
2. **iOS DTO**: `RouteBundle.shape` → `shapes: [TripShape]?` (each `{tripId,
   directionId, shapeId, points:[PlainShapePoint]}`). Build.
3. **iOS state/render**: `MapViewModel` publishes both shapes + active flag;
   cache both; `TransitMapView` draws 2 opacity-layered polylines; `ColoredPolyline`
   gains an alpha/active flag. Build.
4. Manual verify.

## Risks / edge cases

- **~2× shape payload** per route on a cold tap — mitigated by the SwiftData cache
  + TTL (`ios-shape-cache-ttl.md`); the `includeShapes:false` path skips it once
  both are cached+fresh.
- **Cache probe**: skip the payload only when **both** directions are cached/fresh;
  otherwise fetch with shapes and re-cache.
- **Z-order**: add inactive overlay before active so the active line sits on top
  (or use `MKOverlayLevel`).
- Polyline(s) must clear on close and swap cleanly when switching routes without
  closing.
- Route with one trip/direction → draw only that line, no crash.

## Testing plan (manual — user runs the simulator)

- Tap a bus → **two** lines in the route color; the bus's direction is solid, the
  opposite is faint; both follow the streets; stops timeline matches the active
  direction.
- Tap a bus on another route → both old lines clear, new pair draws.
- Re-tap the same route → served from `LocalShape` cache, no heavy refetch.
- Backend: `bunx convex run queries:routeBundle '{"routeId":82}'` → `shapes` has 2
  entries (dir 0/1), each sequence-ordered (~322 pts), and `activeTrip` set.

## Outcome (implemented 2026-06-13)

Both-directions render works: active solid + inactive dimmed (~0.35α), drawn in
z-order, served from the SwiftData cache on re-tap. Verified on the simulator
(routes 22, 3) and on dev for routes 48/82.

**Bug found + fixed along the way — the polyline never actually worked before.**
`TransitDataRepository.fetchRouteBundle` sent `routeId` as `Int64(routeId)`, which
ConvexMobile encodes as a Convex **int64**. The `routeBundle` arg validator is
`v.number()` (float64), so **every** fetch was rejected server-side with
`ArgumentValidationError: ... Validator: v.float64()` before the function ran —
the client got a nil bundle, so there was no polyline *and* always "Schedule
unavailable" (stops never loaded either). The single-direction version had the
same latent bug; it was just never noticed because it failed silently. Fix: send
`Double(routeId)`. Caught via `simctl launch --console-pty` (the `print()` errors
don't show in `log show`). Durable note added to the `ios-dev-loop` skill.

Follow-up ideas captured in backlog: `ios-polyline-trace-animation.md` (animate
the active line drawing on in sequence order) and `ios-route-stops-on-map.md`
(render the active trip's stops as map markers — data already in the bundle).

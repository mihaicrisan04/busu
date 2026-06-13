# Show the route polyline when a bus is tapped

> **Status:** in-review · **Updated:** 2026-06-13

## Goal

Tap a bus → draw the line it rides on as a colored polyline on the map. Get the
points from the GTFS relations, render them in order, clear/swap cleanly on
selection change.

Part of the active refactor (`.claude/plans/active/ios-route-selection-refactor.md`);
carved out as a focused, reviewable plan. **Most of this already exists,
uncommitted, on `mihai/bus-route-selection-refactor`** — this doc is the design
record + the decisions + the manual verification checklist.

## Context — the data path

Per `.claude/docs/transit-data-model.md`:

```
vehicle (tapped) ──tripId──▶ trips ──shapeId──▶ shapes   (order by shapePtSequence)
                  └─routeId─▶ routes            (polyline color = routeColor)
```

Cluj convention: `tripId == "{routeId}_{directionId}"` and `shapeId == tripId`,
so a bus on `82_0` rides shape `82_0`. Verified on dev: route 82 → 322 points,
sequence-ordered.

Relevant files: `packages/backend/convex/queries.ts` (`routeBundle`),
`apps/ios/Sources/ViewModels/MapViewModel.swift` (`loadDetails`),
`apps/ios/Sources/Views/TransitMapView.swift` (`updateOverlay`, `ColoredPolyline`),
`apps/ios/Sources/Services/{TransitDataRepository,SyncManager}.swift`.

## Approach

- **Backend**: `queries:routeBundle` already returns `{ route, trips, activeTrip,
  shape, stops }` in one read. `activeTrip` resolves to the tapped vehicle's
  `tripId`, else direction 0. `shape` = the active trip's points ordered by
  `shapePtSequence`. `includeShape:false` skips the heavy payload on cache hits.
- **Client** (`MapViewModel.loadDetails`): cache-probe → fetch bundle → cache
  points into SwiftData (`LocalShape`) → publish `routeShape`.
- **Render** (`TransitMapView.updateOverlay`): one `ColoredPolyline` tinted with
  the route color, drawn `aboveRoads`; removed and replaced on selection change.

## Decisions (per "go with your recommendation")

1. **One direction, not both** — draw the *active trip's* shape (the direction
   the bus is travelling). "The line it rides on." Both-directions is the
   deferred direction-toggle (refactor open question 4).
2. **Keep the shape bundled in `routeBundle`** — one round-trip for the whole
   sheet; no dedicated `shapeForRoute` query. The header already paints instantly
   from the enriched vehicle, so shape + stops arriving together is fine.
3. **Safe-case for missing shapes** — in practice every route has shapes, but if
   `activeTrip` is nil or `shape` is empty: no polyline, sheet still renders, no
   crash. (Guarded already: `guard let trip = bundle.activeTrip else { return }`
   and `guard !shape.isEmpty` in `updateOverlay`.)

## Implementation status

Already implemented on the branch (uncommitted). Remaining = review + verify, no
new code expected unless verification turns something up. Caching strategy
(permanent vs TTL refresh) is split into its own plan — see
`ios-shape-cache-ttl.md`.

## Risks / edge cases

- Cache probe guesses `"{routeId}_0"` when the vehicle has no `tripId`; if
  `activeTrip.shapeId` differs, a one-time refetch-with-shape covers it.
- Polyline must clear on close and swap when switching routes without closing.
- Route with trips but no shape rows → no polyline, sheet still renders.

## Testing plan (manual — user runs the simulator)

- Tap a bus → its line draws in the route color, following the streets; the stops
  timeline matches the line.
- Tap a bus on another route → old line clears, new one draws.
- Re-tap the same route → served from `LocalShape` cache, no heavy refetch.
- Backend: `bunx convex run queries:routeBundle '{"routeId":82}'` → sequence-
  ordered `shape` of ~322 points.

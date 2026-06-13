# Show the selected route's stops as markers on the map

> **Status:** shipped (functional v1; UI overhaul pending) · **Updated:** 2026-06-13

## Goal

When a bus/route is selected, draw its **stations on the map** (not just as the
sheet timeline) using each stop's real coordinates, so the rider sees where the
line stops along its path. The stops are the active trip's, in `stopSequence`
order, from the `trip → stopTimes → stops` join.

## Context — data is already in hand

`queries:routeBundle` already returns `stops: [PlainStopWithTime]` for the active
trip — `stopId`, `stopName`, `stopLat`, `stopLon`, `arrivalTime`, `sequence`
(join: `stopTimes.by_trip_sequence` for the active `tripId` → `stops.by_stop_id`,
see `.claude/docs/transit-data-model.md`). `MapViewModel` already publishes
`routeStops: [PlainStopWithTime]`, and `RouteSheet` already renders them as a
timeline. **So this is a pure client-side map-render addition — no backend or
fetch change.** It pairs with the shipped route polyline.

Relevant files: `apps/ios/Sources/ViewModels/MapViewModel.swift` (`routeStops`),
`apps/ios/Sources/Views/TransitMapView.swift` (annotations + overlays +
`updateUIView`), `apps/ios/Sources/ContentView.swift` (wires VM → map).

## Approach (sketch — to be shaped)

- Pass `routeStops` into `TransitMapView` and render each stop as a **lightweight
  marker** (small ring/dot in the route color), managed with the same add/remove
  diffing as the polyline overlays — clear on close, swap on route change.
- Keep them visually subordinate to the vehicle pins (smaller, no label by
  default; tap → callout with `stopName` + `arrivalTime`).
- Stops should sit **above** the polyline in z-order.

## Open questions / decisions to make

- **Marker style**: hollow ring vs filled dot vs small pin; size at the zoom we
  center to. Decide visually.
- **Zoom behavior**: show at all zooms or only when zoomed in past a threshold?
  ~20–40 stops citywide can clutter when zoomed out — possibly fade/hide far out,
  or cluster. (Vehicle pins already cluster; stops probably shouldn't merge with
  them — separate clustering identifier or no clustering.)
- **Tap target**: do stops compete with vehicle taps? May need to keep stop
  annotations non-selectable or route taps carefully so tapping near a bus still
  selects the bus.
- **Both directions or active only?** The bundle's `stops` are the active trip
  only. Showing both directions' stops would need the backend to return stops per
  trip (today it returns only the active trip's). Start with active-only.

## Edge cases / risks

- Overlap/visual clash with vehicle annotations and the polyline.
- Clearing reliably on deselect and on route swap (mirror the polyline lifecycle).
- Performance with both polylines + ~40 stop annotations updating on selection.

## Testing (manual)

Tap a bus → its stops appear as markers along the line, in the route color;
tapping a stop shows its name + arrival; switching routes swaps them; closing
clears them.

## Outcome (implemented 2026-06-13)

Functional v1 shipped and verified on the simulator (route 45). `TransitMapView`
gains `StopAnnotation` / `StopAnnotationView` (small route-colored dot, white
border) rendered from `MapViewModel.routeStops` — no backend/fetch change, the
data was already in the bundle. `updateStops` diffs by `stopId` so vehicle ticks
don't rebuild them; stops use `displayPriority = .defaultLow` + `collisionMode =
.circle` so they yield to vehicle pins and thin out when zoomed out; `didSelect`
ignores stop taps so the name+arrival callout stays up without hijacking route
selection.

**UI overhaul still pending** (user wants functionality first): marker styling,
callout design, denser/zoom-aware behavior, and the open questions above
(active-only vs both directions, tap-target tuning) are deferred to that pass.

# iOS — smooth animation when switching between buses

> **Status:** needs-shaping · **Updated:** 2026-06-13

## Bug

With a bus already selected, tapping **another bus of the same line** switches the
selection abruptly — no smooth transition on the map move, and the sheet content
swaps instantly.

## Want

- **Map:** animate the camera gliding to the newly selected bus (not a hard jump).
- **Sheet content:** a quick, simple transition when the content updates to the new
  bus — **fade + opacity + slight blur**, kept fast and subtle.

## Where / notes

- Selection flows through `MapViewModel.selectVehicle` → `center(on:)` sets `region`
  + `shouldCenterOnSelection`; `TransitMapView` does `setRegion(animated: true)` when
  `shouldCenter` flips. Check it actually re-centres + animates when switching to a
  same-line bus (the region may barely change, or `shouldCenter` may not re-trigger).
- Sheet: `RouteSheet` is keyed `.id(selection.routeId)`. Switching buses on the
  **same route** keeps the same `routeId`, so the view isn't recreated and the
  vehicle-dependent content (pills, etc.) updates in place with no transition.
  - Likely fix: key the vehicle-dependent content by `tappedVehicleId` and give it a
    quick `.transition` — opacity + a small blur (custom `AnyTransition` via a blur
    modifier) — driven by `withAnimation(.snappy)` (or a short `.easeInOut`).

## Refs

- `MapViewModel.selectVehicle` / `center(on:)`; `TransitMapView` `shouldCenter` /
  `setRegion`; `RouteSheet`.
- `swiftui-expert-skill` `references/animation-transitions.md` (custom transitions,
  blur).

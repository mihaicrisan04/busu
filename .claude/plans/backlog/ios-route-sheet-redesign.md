# Route sheet redesign — what & how it shows

> **Status:** needs-shaping · **Updated:** 2026-06-13

## Goal

Rethink what's displayed in the bottom sheet and the flow inside it. The current
flow doesn't feel right and there are several ideas for what should happen there.
**This plan needs a brain-dump from the user before it can be drafted.**

## Context — current sheet (so we know what we're changing)

`apps/ios/Sources/Views/RouteSheet.swift`, driven by `ContentView.sheetContent`
+ `MapViewModel`. Persistent bottom sheet with detents `.fraction(0.15) / .medium
/ .large`.

- **No selection** → `FavoritesSheet`: favorites carousel + "All Routes" → full
  `RoutesListView` (filter chips by type, search, grid of route cards).
- **Vehicle/route selected** → `RouteSheet`:
  - header: route badge (short name, route color) + long name + type label +
    favorite star + close;
  - `vehicleInfo` pills: speed, vehicle label, wheelchair, bike;
  - stops timeline (`StopRow` list) with arrival times, or "Loading stops…" /
    "Schedule unavailable" empty state.

## Ideas to capture (TO FILL IN with the user)

- _What should the sheet show on tap, and in what order / hierarchy?_
- _How should the favorites ↔ selected ↔ all-routes flow work?_
- _What's wrong with the current flow specifically?_
- _Live ETA / next-arrival per stop? direction toggle? nearest-stop highlight?_
- _Detent behavior, peek content, transitions?_

## Related / out of scope here

- Map dot theming + SF Rounded font → `ios-bus-dot-theming.md` (separate).
- Direction toggle (data is ready, 2 trips/route) → refactor open question 4;
  may fold into this redesign.

## Next step

User to share their ideas; then draft approach + steps and move to `review/`.

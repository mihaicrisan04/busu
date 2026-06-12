# Port the SwiftUI app from the uni project

> **Status:** needs-shaping · **Updated:** 2026-06-12

## Goal

Port `native/Busu/Busu/` from `/Users/mihai/dev/UBB/Semester5/ma/crud-project-mihaicrisan04` (branch `origin/native`) into `apps/ios/Sources/`, keeping the architecture but adopting the XcodeGen layout (no committed `.xcodeproj`).

## What to port (source paths under native/Busu/Busu/)

- `Models/` — Vehicle, Route, Stop, Trip, Shape + `Models/Persistence/` SwiftData models (LocalRoute, LocalStop, LocalShape, FavoriteRoute, ShapeCacheMetadata)
- `Services/` — ConvexService (client singleton), TransitDataRepository (facade: subscriptions for real-time, lazy-load for static), SyncManager, FavoritesManager
- `ViewModels/` — MapViewModel (real-time vehicle subscription), RoutesViewModel
- `Views/` — TransitMapView (MKMapView wrapper: clustering, custom annotations, differential updates, polylines), RouteSheet, RoutesListView, FavoritesSheet
- read `SWIFTDATA_PLAN.md` + `ARCHITECTURE_DEEP_DIVE.md` in the source repo root first

## Changes vs source

- bundle id `com.mihaicrisan.busucluj`, app target `Busu` (already in project.yml)
- `Config.swift` here reads the new Convex deployment URL
- ConvexMobile SPM dep already declared in project.yml
- iOS 17 minimum (SwiftData)
- **new vs source**: call the backend's `activity.heartbeat` mutation on app-foreground and every ~60s while active — the realtime sync crons are gated on it (see the transit-backend plan); without it the map shows stale vehicles
- check whether current convex-swift supports one-shot queries — if yes, drop the backend's `actions.ts` wrappers and call queries directly
- file-by-file port, building after each chunk via `mise run ios:build` (see ios-dev-loop skill)

## Open questions

- adopt Swift 6 language mode now or stay on 5 until the port settles?
- keep MKMapView wrapper or try the SwiftUI Map API for clustering (probably keep — clustering + differential updates are the hard-won part)

## Verify

`mise run ios:run` shows live vehicles on the map against the ported backend.

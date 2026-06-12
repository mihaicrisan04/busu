# Port the Convex transit backend from the uni project

> **Status:** needs-shaping · **Updated:** 2026-06-12

## Goal

Bring the working GTFS/Tranzy sync backend from `/Users/mihai/dev/UBB/Semester5/ma/crud-project-mihaicrisan04` (branch `origin/native`, dir `server/convex/`) into `packages/backend/convex/`, adapted to bun and this monorepo.

## What to port

- `tranzy/` — `lib.ts` (`tranzyFetch`) + per-entity fetch actions (vehicles, routes, trips, stops, stopTimes, shapes, agencies, initShapes)
- root entity files — upsert mutations with `{ inserted, updated }` stats, API-null → DB-undefined transforms
- `validators/` — type-safe API response validators
- `queries.ts` — public read API (vehicles, vehiclesByRoute, routes, stops, trips, shapeForTrip, stopTimesForTrip, stopsForTrip…)
- `favorites.ts` — deviceId-based favorites CRUD (Clerk migration is a separate plan)
- `cronManager.ts` + `crons.ts` + `convex.config.ts` — needs `@convex-dev/crons`; sync intervals: 20s vehicles/trips, 2min routes, 1h stops/stopTimes, daily shapes/agencies
- skip: `todos.ts` (course artifact), `actions.ts` if redundant

## Changes vs source

- `schema.ts` already scaffolded here (minus todos)
- bun not pnpm; package name `@busu/backend`
- consider pausing/slowing crons while there are no users (Convex function-call budget)
- env: `TRANZY_API_BASE_URL`, `TRANZY_API_KEY`, `TRANZY_AGENCY_ID` (agency 2 = CTP Cluj) via `bunx convex env set`

## Open questions

- keep the 20s vehicle cron always-on, or gate on "any client subscribed recently"? (source repo discusses this in `ARCHITECTURE_DEEP_DIVE.md`)
- typecheck/lint gates in CI before this grows

## Verify

`bunx convex dev` runs clean; dashboard shows tables filling; `vehicles` query returns live positions.

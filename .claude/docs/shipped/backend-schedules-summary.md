# Schedules tab: one-shot day schedules (replaces 169 lazy fetches)

> **Status:** shipped (PR #15 — verified on
> dev: 104 rows / 88 KB for "lv" vs ~106 per-line calls, device-tested).
> Deviation from draft: no SwiftData write-through for the bulk
> rows (would pollute the per-line cache's freshness); offline falls back to the
> retained lazy per-line path, same as today. Known cosmetic quirk: around
> midnight a countdown can read ~300 min (time to first morning departure) —
> accepted, reads fine during the day · **Updated:** 2026-07-31

## Goal / problem

The Schedules tab builds its list by lazily firing `fetchRouteSchedule` per line
as rows scroll in (~169 calls worst case, each returning all 3 service days).
Rows pop in as placeholders resolve, nothing can be sorted by "next departure",
and no-service lines can't be deprioritized until their row happens to load.
Replace with **one query returning today's schedule rows for every line**, so the
tab renders complete and sortable in a single round-trip.

## Context

- Backend: `schedules` table (`packages/backend/convex/schema.ts:94`) — one row
  per (routeShortName, serviceDay `"lv"|"s"|"d"`), departures as two `"HH:MM"`
  string arrays (per terminal). Indexes: `by_short_name`,
  `by_short_name_service`. Existing per-line query: `queries.ts:66`
  (`routeSchedule`), exposed via `actions:getRouteSchedule`.
- iOS: `SchedulesViewModel.load(route:)` — per-line lazy fetch, cache-first via
  `SyncManager` (weekly TTL per line). `RouteScheduleSummary` computes
  next-departure client-side from `Departure.minutesOfDay`.
  `SchedulesView` sections favourites/rest; `ScheduleRouteRow` pages directions.
- Timezone: departures are Cluj-local wall-clock strings; the device is assumed
  in Cluj — client-side "next" math already works this way everywhere else.

## Approach (decided lean)

**Ship the data, not the answer.** The server returns today's raw rows for all
lines in one shot; the client keeps computing "next departure" locally (it
already does, tz-safe, and the live countdown needs local recompute anyway).
No server-side "next" computation, no cron materialization — the table is small
(~170 rows/day, ~100 KB with full departure lists) and already synced weekly.

1. **Backend**: add index `by_service_day` on `["serviceDay"]`; new query
   `daySchedules(serviceDay)` = collect on that index; expose as action
   `getDaySchedules` (mirrors the existing pairs).
2. **iOS repository**: `fetchDaySchedules(serviceDay:)` → `[PlainSchedule]`;
   feed rows into the existing per-line `SyncManager` schedule cache so the
   line-detail timetable (which wants all 3 days) still benefits.
3. **`SchedulesViewModel`**: replace per-row `load(route:)` with one
   `loadAll()` at tab appear — bulk-decode, build `summaries` keyed by routeId
   via the existing `RouteMatching` shortName join, mark everything loaded.
   Cache-first: serve cached rows instantly, refresh in background.
4. **`SchedulesView` polish (enabled, same PR)**: sort each section by soonest
   next departure; lines with no service today sink to the bottom (kept, dimmed
   — the "keep" decision from the schedules-tab plan stands).

### Alternatives rejected

- **Server-computed nextDeparture** — tz handling on the server, breaks the
  live countdown (client recomputes per minute anyway), and saves ~nothing.
- **Cron-materialized summary doc** — extra moving part for a table that
  changes weekly; the raw-rows query is already one index scan.
- **Trimmed payload (only future departures)** — complicates caching (rows
  become time-dependent) for ~50 KB saved. Full rows stay cache-friendly.

## Implementation steps (commit-sized)

1. Backend: `by_service_day` index + `daySchedules` query + `getDaySchedules`
   action (+ codegen). Deploy to dev via `bunx convex dev`.
2. iOS: `fetchDaySchedules` in `TransitDataRepository` (+ SyncManager bulk
   cache write-through).
3. `SchedulesViewModel.loadAll()` + delete the per-row lazy path
   (`load(route:)`, `isLoaded` stays but reads from the bulk load).
4. `SchedulesView`: sort-by-soonest within sections, no-service rows sink.
5. Build + device verify.

## Edge cases / risks

- **shortName mismatches** (CTP line codes vs Tranzy `routeShortName`) — the
  same `RouteMatching` join the lazy path uses; unmatched rows are simply
  unused, unmatched routes show "no timetable" as today.
- **Midnight rollover / service-day boundary** — `ServiceDay.current` picks the
  column; after last departure the row shows none left (existing behavior).
  Sorting must put "no more departures today" with the no-service sink.
- **Payload size** — ~100 KB once per tab visit (then cached); fine on LTE.
- **Stale cache day-switch** — cache key must include serviceDay so Saturday
  doesn't serve Friday's rows.

## Testing plan

- Dev deployment: `daySchedules("lv")` returns ~all lines (compare count to
  distinct routeShortName in table).
- Device: schedules tab renders fully populated in one paint, sorted by
  soonest; airplane mode → cached rows still render; line detail timetable
  still shows all 3 day tabs.

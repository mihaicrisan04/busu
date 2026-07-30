# Backend `schedulesSummary` query

> **Status:** needs-shaping · **Updated:** 2026-07-30

Lifted from `docs/shipped/ios-schedules-tab.md` follow-ups when that plan was
archived.

## Problem

The schedules tab lazily fires ~169 `fetchRouteSchedule` calls (one per line) to
build its list. A single backend `schedulesSummary` query should return, per
route: today's next departure per direction + whether the line runs today.
Enables instant load, sort-by-soonest, and hiding no-service lines.

## Context

- Client: `SchedulesViewModel.swift`, `ScheduleRouteRow.swift`.
- Backend: `packages/backend/convex/queries.ts` (`routeSchedule` exists per
  line), `schedules` table in `schema.ts`, scraped ctpcj.ro CSVs (timetables are
  NOT in Tranzy — see `transit-data-model.md`).

## Open questions

- Query vs cached/cron-materialized document (169 routes × 3 service days).
- Where "next departure" is computed — server (needs tz care) or client from a
  compact per-route today-column payload.

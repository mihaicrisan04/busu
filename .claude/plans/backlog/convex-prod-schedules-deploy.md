# Convex prod deploy of the schedules scrape

> **Status:** ready-ish, blocked-on-user-approval (prod actions) · **Updated:** 2026-07-30

Lifted from `docs/shipped/ios-route-sheet-redesign.md` (Track B) when that plan
was archived — nothing else tracks it.

## Task

The schedules data layer (ctp scrape + crons) runs on the dev deployment only.
To go live on prod (`pleasant-bobcat-422`):

1. `bunx convex deploy` (prod push of current functions)
2. run `ctp/schedules:fetchSchedules` against prod (initial scrape)
3. nothing to register: `convex/crons.ts` ships `sync-schedules` with the deploy

Both are prod-mutating — **explicit user approval required** (see safety
rules). Also note `apps/ios/Sources/Config.swift` hardcodes the dev URL
(`doting-goat-970`); shipping a prod build needs a dev/prod switch there —
pairs with the app-store release checklist plan in `plans/review/`.

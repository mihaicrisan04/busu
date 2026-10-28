# Convex database bloat and the 10-28 outage

> **Status:** shipped (PRs #85, #86, #87, #88) · **Updated:** 2026-10-28

## Problem

Prod's Convex DB was 1.5 GB for ~5 MB of data, the backend held 7+ GiB (mostly swap), and a cold start took ~15 min. On 2026-10-28 the box thrashed, the library that re-queues the vehicle cron lost its job, and live buses stayed empty for hours with no alert.

## Cause

- Vehicle rows are rewritten every tick and Convex keeps every revision for the history window (default 14 days): 2.6 M revisions, 89% of them vehicles.
- The pinned backend's SQLite persistence loads every revision at boot, twice. That is the 15 min and the 7 GiB, and it grows with history.
- Prod ran older code than dev. Only dev had the realtime monitors and native crons, so nothing watched prod's cron chain.

## Decisions

- Document history 6 h on prod, 1 h on dev; scheduled jobs follow the same window (`infra/convex/docker-compose.yml`).
- Reclaim by export, fresh volume, import. VACUUM saved 6% and left the revision count.
- Every sync job is a native cron with a health table, a `realtime-health` check and a Better Stack heartbeat.
- Deploys: dev on merge to `main`, prod by a manual workflow (`infra/README.md`).
- Rejected for now: Postgres (no benchmark, more RAM on a full box), a Convex upgrade (still has the eager scan), moving dev to mihais-box (not needed after the shrink).

## Outcome

| | before | after |
|---|---|---|
| prod DB | 1.8 GB | 155 MB |
| prod memory | 7.8 GiB (6.6 swap) | 0.7 GiB, swap 250 MB |
| prod restart | ~15 min | seconds |
| dev restart | ~15 min | 5 s |
| cutover | n/a | ~4 min downtime, table counts matched the export |

Details and the incident timeline: [`convex-db-bloat-investigation.md`](convex-db-bloat-investigation.md).

## Left for later

- Nightly backups with a restore drill: [`prod-backups`](../../plans/backlog/prod-backups.md).
- Renovate PRs for Convex image bumps, dev first.
- Host memory/swap alert from mihais-box; autoheal only after a few quiet weeks.
- Upstream fix for the eager `max_ts` scan in the SQLite persistence.

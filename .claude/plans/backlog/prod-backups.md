# Prod backend backups

> **Status:** needs-shaping · **Updated:** 2026-09-25

## Goal

Nightly off-box backups of the self-hosted prod Convex deployment. The "Operations" section of `self-hosted-convex-migration.md` planned a nightly `convex export`, but it was never set up. Deferred on purpose (2026-09-25 audit).

## Why it matters (and why it can wait)

- Almost all prod data can be re-fetched from Tranzy and ctpcj.ro: stops, routes, trips, shapes, stop times, schedules, vehicles.
- The `waitlist` table (emails) can't be re-fetched. It's the only data we'd actually lose.
- There are no user accounts in v1, so there's no other user data on the server.

## Sketch

- Host cron on the Hetzner box:
  - `selfhost/env.sh prod bunx convex export --path ~/busu-backups/prod-$(date +%F).zip`
  - keep N days
- Copy each backup off the box (Hetzner Storage Box, B2 or similar). A backup that only lives on the same disk doesn't count.
- Take a manual snapshot/export before every backend image bump.
- Test a restore once into dev: `convex import`.
- Same pass, related:
  - an uptime ping on `/version`
  - a disk usage alert (the box has ~12 GB free)
  - a `selfhost/README.md`

## Open questions

- Off-box target and retention.
- Whether a Hetzner volume snapshot is enough instead of `convex export`, or wanted on top of it.

## Context

- `packages/backend/selfhost/` (compose files, `env.sh`)
- `.claude/plans/active/self-hosted-convex-migration.md` → Operations
- Audit: `.claude/scratch/audit-2026-09-25/05-backend.md` finding #5
- Any command against prod needs explicit user approval (AGENTS.md safety)

## Design (2026-10-28)

The ranked design, with the Better Stack heartbeat and the monthly restore drill into dev, is section 8 of [`convex-db-bloat-investigation.md`](../../docs/shipped/convex-db-bloat-investigation.md). Short version: nightly `convex export` of prod pulled by mihais-box over the tailnet, validated with `infra/convex/export-manifest.py`, encrypted with restic to Cloudflare R2, heartbeat after both copies succeed. Waitlist is 7 rows today. Prod's old volume is gone, so the export is the only copy of that data besides the live DB.


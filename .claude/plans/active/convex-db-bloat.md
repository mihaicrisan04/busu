# Convex database and cold-start recovery

> **Status:** in-progress (prod API/live buses recovered; dev paused) · **Updated:** 2026-10-28

## Goal and context

Reduce the self-hosted backend's history-amplified SQLite size and startup memory without losing current data. The October 27 backup has 2.59 million revisions; the pinned SQLite implementation eagerly loads all of them twice during startup. Production has no swap headroom.

The canonical investigation, evidence, alternatives and complete implementation plan are in [`infra/INVESTIGATION.md`](../../../infra/INVESTIGATION.md). Read it before implementation, especially cron-component restore and rollback hazards.

## Selected approach

Keep dev on the VPS initially. Rehearse a fresh compatible dev restore there with the selected one-hour document history (`DOCUMENT_RETENTION_DELAY=3600`) and proposed shorter completed-job retention, then perform one approved prod export/import cutover with 6-hour document history (`DOCUMENT_RETENTION_DELAY=21600`). Stop the old dev backend before starting its replacement; do not run two dev copies alongside prod. Measure combined capacity and move dev to mihais-box only if headroom remains inadequate. If a safe dev restore cannot fit at the initial capacity check, pause rollout and seek approval for that fallback. Keep the current backend commit for recovery; handle upgrades and the upstream `max_ts` fix separately.

## Implementation chunks

1. Backup/rollback artifact verification and capacity check for keeping dev on the VPS; no relocation initially.
2. Retention/health configuration and sequential dev restore on the VPS; repair imported cron definitions, verify both apps, soak, measure restart/peak memory and native cleanup.
3. Separately approved production maintenance, final write-fenced snapshot, new-volume restore, validation, cutover and old-volume rollback retention.
4. Nightly backup/drill automation, git-based deployment, environment-specific Renovate digest promotion, then image upgrades.

## Open decisions and risks

Mihai selected **one hour of internal document history for dev** (`DOCUMENT_RETENTION_DELAY=3600`) and **6 hours for prod** (`DOCUMENT_RETENTION_DELAY=21600`) on 2026-10-28. Each setting applies deployment-wide, including system tables. Dev stays on the VPS initially; relocation is a fallback after measurement. Implementation was authorized on 2026-10-28. Local configuration and recovery tooling are prepared. Mihai confirmed dev is clear and approved dev recovery on 2026-10-28; preflight is in progress, and prod stays running. Completed-job retention remains a separate policy decision. Prod remains gated on successful dev recovery and an agreed maintenance window. Moving dev would require separate approval if capacity gates fail. Do not execute remote changes or retrieve secrets under the investigation's read-only authorization. Imported crons reference absent internal jobs; registration counts alone are insufficient. Image rollback needs the pre-upgrade data volume. A new image/version is not a confirmed fix for eager SQLite scans.

## Validation gates

Use the report's detailed dev matrix: current data/IDs and waitlist preservation; configuration/code recovery; functioning component/root schedules; websocket/foreground/idle behavior on iOS and Android; landing endpoint; native retention progress; startup ≤60 seconds with adequate memory headroom after representative traffic. Check combined host memory, swap and restart headroom after dev and prod recovery. Dev’s one-hour results do not certify prod’s 6-hour memory/startup behavior; separately rehearse a 6-hour fixture offline and budget host capacity accordingly. Any temporary 6-hour dev rehearsal requires separate approval. Move dev only if those capacity gates remain unsatisfied. Roll back dev to its preserved original state if its restore fails; account for the old bloated backend's startup cost before attempting that rollback. Actual prod maintenance duration is set only after the restore rehearsal.

## Implementation progress

- Prepared canonical and legacy Compose: dev 3600-second document retention, prod 21600 seconds, four-minute index retention, 30-minute health grace and dashboard `service_started` startup.
- Kept existing backend/dashboard commits and changed to the working registry namespace; added explicit external-volume recovery override. No completed-job or memory-limit change.
- Added `infra/convex/export-manifest.py` and `infra/convex/RECOVERY.md`; canonical/legacy render equivalence and fail-closed settings checks pass.
- Local network-isolated import/cron repair rehearsal passed: 128,571 documents imported, all root IDs preserved, six static jobs repaired, and a natural vehicle rescheduler turn observed. Sanitized data and dummy credentials only; current evidence and remaining remote gates live in the runbook.
- Server actions are limited to the approved incident operations below; no commit, push or PR.

## Incident steering

Mihai reported prod live buses missing during preflight. The deployed dev app is newer than this checkout (native crons, shape catalog, sync health); preserve its source/config and do not restore the old fixture into it. Dev was stopped cleanly in its approved maintenance window to release swap. At Mihai’s explicit request, prod alone was restarted at 12:17:59.959904 UTC on 2026-10-28; its listener recovered after 15m34s. Read-only inspection confirmed vehicle/trip reschedulers had failed before these actions. Mihai approved re-arming only those two definitions; the existing deregister/register functions succeeded at approximately 12:45:32 UTC and fresh live buses returned. Three fresh websocket updates passed a 75-second observation; routes and a route timetable also responded. Resume migration work only after preserving the deployed native-cron dev source and recovery artifacts. No data/config/image migration has happened.

## Decisions 2026-10-28 (afternoon)

- Retention: prod `DOCUMENT_RETENTION_DELAY=21600` (6h), dev `3600`; `SCHEDULED_JOB_RETENTION` follows the same value (compose + selfhost ymls updated, not deployed).
- Fresh volumes + export/import for dev first (fresh dev volume, then seed), then prod. Old volumes stay untouched for rollback.
- Dev's deployed code is branch `mihai/sync-incidents` (native crons, syncHealth, realtime-health; never merged, prod never got it). Prod runs the legacy `@convex-dev/crons` chain whose rescheduler died at 11:25. Deploy the hardening code to the fresh dev, soak, then to fresh prod (native crons also remove the post-import cron repair).
- Deploy flow (t3code-style): merge to `main` auto-deploys Convex functions to dev; prod deploys the exact commit dev last ran, via a manually dispatched, approval-gated workflow (or a `vX.Y.Z` tag for hotfixes); additive schema/API changes only; a PR check flags breaking API diffs against prod. Container/image changes via Dokploy git path + Renovate, dev first.
- Admin keys are requested from Mihai at the step that needs them.

## Dev recovered on a fresh volume — 2026-10-28 ~16:30 local

- Dokploy app `convex-dev` (composeId `UmMG774pz_B3UrjklNMzp`, docker project `busu-convex-dev-ha4lxh`) now deploys from git: GitHub app `dokploy-mihais-vps`, branch `mihai/convex-db-recovery`, `infra/convex/docker-compose.yml`, autoDeploy on `infra/convex/**`. Old app renamed `convex-dev-old` (stopped, volume `busu-convex-dev-2mwuia_data` kept for rollback).
- Retention 3600 / `SCHEDULED_JOB_RETENTION` 3600 confirmed in the container. Backend healthy after 41 s, RSS 362 MiB, 0 swap.
- Code: `mihai/sync-incidents` (2f00d6c5) deployed; the six env vars were copied from the old dev DB; all eight sync jobs ran: `accepted` except `sync-schedules` (`degraded`, 66 timetables unparsable). `sync-incidents` predates main's `914a3f29` (csv header quotes) — rebase it.
- Full shapes sync (120,191 points) took 45 s on the fresh deployment; 146 MB volume with all data (old dev: 802 MB).
- Prod is unchanged and still 7.8 GiB RSS+swap, swap 6.9/8.2 GiB and rising — prod cutover is the next gate.

## Prod cut over to a fresh volume — 2026-10-28 14:23–14:27 UTC (17:23 local)

- Final export `~/Backups/mihais-vps/busu-convex-prod/export-final-20261028T1421.zip` (valid manifest; waitlist 7 = live count just before stop). Old prod stopped cleanly (exit 0) at 14:23:07; new backend healthy 28 s later; data imported (`--replace-all`, 128,579 docs, 30 s); live buses (316) fresh within ~4 min of the stop.
- Dokploy: old app renamed `convex-prod-old` (stopped, volume `busu-convex-prod-ixptzf_data` 1.8 GB kept for rollback, image `ghcr.io/get-convex/...:155deb4b` is cached only on the vps — do not prune); new app `convex-prod` (composeId `VOnpPMq10OMuRByzQTzB2`, docker project `busu-convex-prod-8nf4ph`), github `mihai/convex-db-recovery`, autoDeploy off.
- Code on prod: `mihai/sync-incidents` @ 2f00d6c5 (native crons, syncHealth, realtime-health); `SENTRY_ENVIRONMENT=production` set; retention 21600 s for documents and scheduled jobs.
- Result: prod DB 155 MB (was 1.8 GB), swap 262 MB used (was 6.9 GiB), backend 0.7 GiB RSS.
- Still open: merge `sync-incidents` into main, CI deploy workflows, Better Stack heartbeat on vehicle writes, backups, delete the old volumes after the rollback period.

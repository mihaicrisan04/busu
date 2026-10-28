# Convex recovery runbook

> **Status:** prod API/live buses recovered; retention rollout paused; dev paused · **Updated:** 2026-10-28
>
> Mihai approved dev recovery, then one prod-backend restart and a scoped realtime-job repair during the live-bus incident. Dev is paused with its original container/volume retained. Prod's API is healthy again; re-arming vehicle/trip polling restored fresh buses. No remote configuration, image or data migration has occurred. Prod retention recovery remains separately gated on dev results and an agreed window.

## Selected configuration

| Setting | Dev | Prod |
|---|---|---|
| Location | Existing VPS initially | Existing VPS |
| `DOCUMENT_RETENTION_DELAY` | `3600` (one hour) | `21600` (six hours) |
| `INDEX_RETENTION_DELAY` | `240` | `240` |
| `SCHEDULED_JOB_RETENTION` | `3600` | `21600` |
| Backend image | `ghcr.io/convex/convex-backend:155deb4b74a7eb091a3999027a1554bd42589137` | Same commit |
| Dashboard image | `ghcr.io/convex/convex-dashboard:0dda4d6a68612c6ba49c755e410feca46f56f7ce` | Same commit |
| Health startup grace | 30 minutes; 10-second probes, 5-second timeout, six retries | Same |
| Dashboard dependency | Backend `service_started` | Same |
| Completed-job retention | Existing default; separate policy still pending | Existing default |
| Memory limits | Existing settings; choose limits only after peak/soak measurements | Same |

The registry namespace changes; the image commits do not. Both dashboard architectures are available in the new namespace, and the pinned backend was pulled and run locally. Verify the existing server image IDs/digests against the intended images before any recreate. There is no version upgrade, polling change, app schema change, autoheal or automatic prod deploy in this phase.

History settings belong to the backend container environment. `convex env set DOCUMENT_RETENTION_DELAY ...` would change the wrong environment and would not configure retention. Retention is deployment-wide and does not delete current documents by age.

The unused `ACTIONS_USER_TIMEOUT_SECS` was removed from repo Compose files; no recognized action timeout was changed. New process settings require recreation. Lowering retention does not compact the file or avoid the first bloated startup, so do not apply the config to the old volume and assume recovery is complete.

## Prepared files and safe validation

- `docker-compose.yml`: canonical Dokploy configuration; requires explicit document retention.
- `dev.env.example` / `prod.env.example`: non-secret setting templates, including the selected retention values.
- `packages/backend/selfhost/convex-{dev,prod}.yml`: older entry points kept equivalent to canonical renders.
- `recovery-volume.yml`: optional override selecting one exact **existing external volume**. Missing volume selection fails before deployment; a missing Docker volume fails rather than silently creating an empty one.

From the repo root, using only dummy values and explicitly disabling environment-file loading:

```bash
INSTANCE_NAME=busu-dev BASE_DOMAIN=dev.busu-cluj.app \
  INSTANCE_SECRET=local-render-only DOCUMENT_RETENTION_DELAY=3600 \
  docker compose --env-file /dev/null --project-name busu-config-validation \
    -f infra/convex/docker-compose.yml config --quiet

INSTANCE_NAME=busu-prod BASE_DOMAIN=busu-cluj.app \
  INSTANCE_SECRET=local-render-only DOCUMENT_RETENTION_DELAY=21600 \
  docker compose --env-file /dev/null --project-name busu-config-validation \
    -f infra/convex/docker-compose.yml config --quiet
```

For a recovery-volume render, add `CONVEX_DATA_VOLUME=local-render-only-volume` and `-f infra/convex/recovery-volume.yml`. These commands validate configuration only; they do not create volumes or containers. Never paste a dummy-interpolated render into Dokploy.

Validate each export on the Mac before stopping its source backend:

```bash
umask 077
python3 infra/convex/export-manifest.py /path/to/export.zip > /path/to/private/manifest.json
```

The helper checks ZIP integrity, table-catalog completeness, document IDs and duplicates. It emits the archive SHA-256, per-table counts and sorted-ID SHA-256 values, including component tables. It never prints document payloads. It does not certify schema compatibility or replace the restore rehearsal. The CLI export command shape for the agreed maintenance window is `bunx convex export --include-file-storage --path <new-snapshot.zip>`; file storage is optional by default, so include it explicitly. Snapshot creation consumes backend resources even though the CLI runs elsewhere.

Both apps still use Dokploy **raw Compose**. Git changes alone do not affect them. For recovery, review the final raw Compose with the matching environment settings, including the equivalent of the volume override below. Keep its existing Dokploy project identity and Traefik routes. Do not switch source providers or enable auto-deploy in the same window.

```yaml
volumes:
  data:
    name: ${CONVEX_DATA_VOLUME:?Set the exact approved recovery or rollback volume name}
    external: true
```

The ordinary configuration keeps the project-managed `data` volume. The override is only for the deliberate fresh-volume cutover or rollback. Record the exact selected volume in Dokploy and the maintenance ledger so a later ordinary deploy cannot accidentally reattach a different database.

## Gate 1: traffic, recovery artifacts and capacity

Before touching dev, record:

- Mihai's traffic readout and the agreed dev interruption window. Low external traffic does not stop crons; keep prod live throughout dev work.
- Read-only host RAM/swap/disk and selected container status. Inspect only non-secret fields; never dump Docker configuration/environment values.
- Exact project names: dev `busu-convex-dev-2mwuia`, prod `busu-convex-prod-ixptzf`. Current volumes are `<project>_data`. Record actual volume/image mappings before any change.
- Current deployed application revision, generated code/component version and source package availability. Deploy that compatible revision during restore; do not blindly deploy unrelated worktree changes.
- A current data export, SHA-256, ZIP integrity check, per-table counts and `_id` digest manifest. Preserve waitlist, favorites and preferences even if older snapshots showed them empty. Keep the raw archive private and unmodified.
- Protected recovery of backend application configuration, instance name/secret and administrative access. Exports omit these and deployed code/system jobs. Request credentials through the private secret mechanism; never read existing key/env files or 1Password values. Never paste keys into commands, chat, git or logs.
- An intact rollback image and an offline full-volume backup once the target backend has stopped. Treat opaque volume backups as sensitive: they contain credentials/configuration. Do not open credential files.
- Disk room for both old/new volumes and backup, plus measured memory headroom. No second dev backend alongside the old dev process. No heavy SQL, compaction or compression job beside live prod on this VPS.

If these cannot be obtained safely in the window, stop before recreation. Move dev only as a separately approved fallback if capacity remains inadequate.

## Gate 2: sequential dev restore on the VPS

1. Review the complete dev Compose/environment diff before execution. Pre-pull the exact forward and rollback image artifacts. Create a deliberately named fresh external dev volume; preserve `busu-convex-dev-2mwuia_data` untouched.
2. Establish a dev maintenance barrier so clients cannot heartbeat/re-arm crons or mutate data during the final snapshot. Stop/disable scheduled writers through the approved procedure, wait for active work to settle, and take the final validated export. This is backend work and is not covered by the investigation's earlier read-only permission.
3. Stop **only dev**. Confirm it has exited and take/verify the offline rollback backup. Preserve the old volume. Do not restart or stop prod, Dokploy, Traefik, Docker or `aws-saa`.
4. Start dev on its explicitly selected fresh volume, with the same instance identity/origins and `DOCUMENT_RETENTION_DELAY=3600`. Keep public dev traffic gated. Restore approved application settings without printing them and deploy the exact compatible code/component definitions.
5. Import the unmodified final export. For a new compatible deployment, the locally exercised command shape is:

   ```bash
   bunx convex import --replace --yes <validated-export.zip>
   ```

   Before any command, bind `CONVEX_SELF_HOSTED_URL` and an approved admin credential to **dev**, clear cloud deployment selectors, and verify the target explicitly. A `--prod` flag is not a substitute for selecting the correct self-hosted URL. Never use the existing key-file wrapper under the secret restrictions. The credential must come from the approved private delivery, not a file discovered on disk.

6. Repair cron definitions immediately using the supported sequence below. Count and observe root and component jobs; a successful import is not sufficient.
7. Compare all table counts and `_id` digests against the final export; inspect deterministic query results and confirm configuration availability. Waitlist count and IDs must match. Fresh vehicle data will differ after a legitimate sync; document that expected change instead of expecting a byte-identical live table.
8. Test fresh websocket connections and foreground → idle → heartbeat re-arm. Validate map, search, favorites, route/arrival/schedule entry points on iOS and Android, plus the applicable landing endpoint. No user-facing strings, permissions, data collection or DTOs change in this phase.
9. Reopen dev only after data, cron and client gates pass. Observe naturally scheduled work and a 24–48-hour representative soak; measure a clean dev restart, process RSS/swap and cgroup peak, plus retention/GC progress. The target is API readiness within 60 seconds without sustained swap thrash or crowding prod. Do not force a small memory limit just to make the metric look acceptable.

### Supported cron repair

The imported component has application `crons` documents but no corresponding internal scheduled jobs. Registration checks names and skips existing definitions. Imported function handles can also belong to the old deployment. After code/config/data restoration, with dev still gated, the exercised sequence is:

```bash
bunx convex data crons --component crons --format json --limit 100
bunx convex data _scheduled_functions --component crons --format json --limit 100
bunx convex run cronManager:deleteAllSyncCrons '{}'
bunx convex run cronManager:registerStaticDataCrons '{}'
bunx convex data crons --component crons --format json --limit 100
bunx convex data _scheduled_functions --component crons --format json --limit 100
```

Verify six static definitions and their six pending scheduled-job references. Then deliberately exercise foreground activation:

```bash
bunx convex run activity:heartbeat '{}'
```

Verify eight definitions, the new realtime job references and a naturally advancing `sync-vehicles` scheduler job. A successful upstream sync with fresh positions requires the restored real configuration; the network-isolated rehearsal can only prove the scheduling/restore mechanism. Check root `_scheduled_functions` separately; it can be empty while the component contains work. Ordinary registration alone must never be the acceptance check.

Do not use this delete/re-register sequence casually on the active source deployment; it is for the gated restored target. It is data-mutating and must run only inside the agreed restore window.

## Gate 3: prod readiness and cutover

Dev's one-hour memory footprint does not validate prod's 6-hour footprint. Use the offline 6-hour fixture results and a conservative combined host budget; any temporary 6-hour policy rehearsal on dev needs its own agreement. If memory headroom is inadequate, pause prod recovery and reconsider moving dev.

After dev passes and a prod window is agreed:

1. Freeze/drain external writes for API websockets, HTTP actions and the landing waitlist; prevent heartbeats from re-arming work. Quiesce cron writers, take a final validated export/configuration recovery record, stop prod once and verify its offline rollback backup. Do not use a stale snapshot while users can still write.
2. Repeat the rehearsed fresh-volume restore using the exact prod project/routes/identity, **`DOCUMENT_RETENTION_DELAY=21600`** and the compatible application revision. Import, repair crons and run the data/subscription/freshness checks with traffic still gated.
3. Reopen traffic only after all gates pass. Watch combined dev+prod RAM/swap and both retention windows. Keep the original prod volume offline until the agreed rollback period ends.

Reserve a 10–20-minute planning window until rehearsal supplies actual host timings, with at least 30 minutes contingency. The old-volume fallback can itself take 15 minutes or more to start. There is no promise that a local import/startup time equals the VPS outage duration.

## Rollback

Before reopening writes, stop the candidate and reattach the preserved original volume with the original configuration and exact old image. Keep only one writer per volume and one backend per public route. Verify the selected project and `CONVEX_DATA_VOLUME` rather than relying on a folder-derived default. Never run `down -v`, delete the original volume, or copy only a live SQLite main file.

After reopening writes, freeze again and reconcile new waitlist/preferences/favorites data before rolling back; otherwise rollback loses those writes. A backend image rollback after a storage migration requires the matching pre-upgrade volume, which is why this recovery keeps the existing backend commit.

## Evidence ledger

Local configuration validation completed:

- Canonical and legacy dev/prod renders match exactly with their selected settings.
- Missing instance secret or canonical document retention fails closed.
- The recovery override requires an explicit external volume; canonical and legacy recovery renders also match.
- Image commits, project volume derivation, network/Traefik routing and exposed-only ports are preserved; no direct host ports were added.
- No completed-job retention, cache/memory budget or recognized action-timeout change.

The manifest helper passed the sanitized production export and rejected duplicate document IDs, missing catalog/table data, duplicate archive members, invalid JSON and missing IDs. A separate assertion checked that document payloads are absent from its output.

Local restore rehearsal passed with the pinned backend, Convex CLI 1.41.0 and crons component 0.1.9:

- Fresh container, two-CPU quota, 2 GiB memory budget, `--network none`, no host ports and dummy credentials. The copied application source had no environment or credential files. Waitlist addresses were replaced with fixture addresses and activity reset while preserving float64 encoding and every document ID.
- The sanitized export imported **128,571 application/component documents in 26.418 seconds**. The original and sanitized exports have identical per-table ID hashes; all current root application IDs survived the restore, including the six waitlist IDs and 122,232 shape-point IDs.
- Import produced **eight cron definitions and zero internal component jobs**. Ordinary registration returned no new registrations. Supported delete/re-register repaired six static definitions and six valid scheduled-job references.
- A deliberate heartbeat armed both realtime jobs. A natural 20-second vehicle rescheduler turn advanced its scheduler job ID. Upstream sync success was not tested: the fixture has no real configuration or network access.
- Cgroup peak during this complete local restore/rehearsal was **805,453,824 bytes**, including file cache. This is a fresh fixture, not a one-hour soak or VPS capacity guarantee.
- The local container was removed. Original archives and remote stacks were unchanged. Aggregate results, manifests, probe code and logs are in the private scratch directory `/tmp/busu-convex-recovery.QwzuC8`.

The rehearsal's ID check resolves the latest active `_tables` revision: import swaps table generations, so reading every historical metadata row can select an obsolete empty table. Do not mistake that verifier error for document loss. Keep operational comparisons on supported current-state queries or correct latest-version joins.

Remote traffic, backups, dev rollout, actual clients/upstream sync, soak and prod maintenance remain outstanding. See [the investigation](../INVESTIGATION.md) for the measured history/startup mechanism and earlier memory models.

## Live incident and recovery pause — 2026-10-28

- Before any server mutation, prod and dev API/version/routes probes succeeded, but logs showed queued-request expiry, long-held concurrency permits and prod heartbeat OCC retries. Prod returned zero fresh vehicles while dev returned 318.
- The read-only live dev preflight found 49 functions, native crons, `shapeCatalog` and `syncHealth`; this checkout and the older rehearsal use the legacy crons component. Do not deploy this checkout into dev. Resolve the deployed source/bundle before resuming any restore. The legacy cron repair above is historical rehearsal evidence, not a command sequence to run on current dev.
- At approximately **12:09:57 UTC**, the already-approved dev backend was stopped cleanly (exit 0). Its container/volume/config remain intact. Swap use dropped from 8.0 GiB to 5.7 GiB, leaving 2.3 GiB free. No dev restore/import/config change has occurred.
- Mihai then explicitly approved a single prod-backend restart to recover the live-bus incident. Only `busu-convex-prod-ixptzf-backend-1` was restarted; its new start time is **12:17:59.959904 UTC**. Existing image, configuration and volume were retained. Prod startup is being observed; dev stays paused.
- SSH over the Mac kernel route was intermittent; the same tailnet host is reachable through `ProxyCommand=tailscale nc %h %p`. No server networking change was made.

Startup observation: at **12:24:58.761961 UTC** prod advanced to `Bootstrapping indexes` and at **12:24:58.814472 UTC** to `Bootstrapping table metadata`. The initial all-history timestamp scan took about seven minutes. Process remained running with no OOM; Docker’s unchanged 20-second start grace reports unhealthy while the listener is not ready.

Prod loaded indexes at **12:33:33.451230 UTC** and listened on port 3210 at **12:33:33.811592 UTC**: **15 minutes 34 seconds** after process start. Subsequent `/version` returned HTTP 200 and routes returned 170 rows, but liveVehicles remained empty.

Authenticated read-only inspection found the legacy component's two realtime definitions still referencing **failed** `public.js:rescheduler` jobs, each with `Function execution timed out (maximum duration: 1s)`. Vehicles failed at **11:25:41.484700 UTC**, trips at **11:51:54.396123 UTC**, both before our dev stop/prod restart. Other recent static schedules had successful executions and pending next jobs. `activity:isClientActive` returned true. The heartbeat only checks for an existing definition, so it does not repair these failed scheduler references. The component source explicitly documents that a failed rescheduler can lose the cron. A backend restart preserves those rows and cannot re-arm them.

Mihai explicitly approved the scoped repair. After re-reading and confirming both failed job states, the existing `cronManager:deregisterRealtimeCrons` followed by `cronManager:registerRealtimeCrons` succeeded at approximately **12:45:32 UTC**. Each returned exactly `sync-vehicles` and `sync-trips`. All six static definition rows were byte-for-byte equivalent before/after inspection. No second restart, deployment, import or static-schedule reset occurred. A real websocket subscription received **317 fresh live vehicles** at 12:45:53 UTC; the newest fix advanced from 12:45:33 to 12:46:02 on the next natural update. Verification passed over a 75-second websocket observation: three nonempty updates, 317 live buses, newest-fix age 11–21 seconds and advancing fix timestamps. Routes returned 170 rows; route 24B timetable returned three rows. Prod remained healthy on the same process. At 12:45:55 UTC the host had 2.8 GiB free swap (5.2 GiB used) and about 354 MiB available RAM: capacity is still tight. Dev stays paused. Trip polling is registered with a pending first five-minute turn; that natural turn was not yet observed in this short vehicle verification. Physical iOS/Android UI confirmation and a longer soak remain outstanding.

Deployment checks: current prod container was created at **01:01:23 UTC** on October 28 and still uses the original pinned `155deb4b…` image; restarting it did not recreate it. The on-disk raw Compose files have October 27 14:01 timestamps. These facts rule out a new container/image rollout during this incident, but do not by themselves establish application-function deployment history. Prod still exposes the legacy cron API; dev exposes the newer native-cron/sync-health API.

GitHub verification during the incident: main advanced from `bdb978ac` to `ac85ffa8` through five mobile/documentation PRs (#79–83), merged 11:44–11:50 UTC. The GitHub compare returned **no changed files under `packages/backend/`, `infra/`, or `.github/`**. Vehicle polling had already failed at 11:25 UTC, before these merges. There is no evidence that these pushes caused the backend failure.

# Sentry hardening: sync jobs, alerting, client resilience

> **Status:** PRs 1–4 shipped (#85); iOS resilience (PR 5) is BUSU-21, the Android audit (PR 6) BUSU-22 · **Archived:** 2026-10-29 (last updated 2026-10-26)

## Goal

The first Sentry triage after v1.0.0 (2026-10-26) found 8 open issues. They come down to three real defects and two kinds of noise. The goal is to fix the defects at their root and make every Sentry alert in prod **and dev** mean something real. Mihai actively tests on dev, so dev alerts stay and become correct; they are not muted.

`sentry-hardening-research/` holds:

- `shapes-prune.md`, `sync-and-alerting.md`, `ios-resilience.md`: round-0 investigations (Codex Sol)
- `review-r1.md`, `review-r2.md`: review findings and how each draft answers them

Raw probe output stays in the investigators' disposable worktrees under `/Users/mihai/.t3/worktrees/busu-cluj/`.

## Issue → cause map

| Sentry | What it is | Root cause (confidence) | Fix |
|---|---|---|---|
| BUSU-BACKEND-3 + -2 | `sync-shapes` fails nightly in prod since 10-23 ("too many system operations") | **High.** `pruneShapes` finds stored shape IDs with open-ended `.first()` seeks and restarts each call. The pinned self-hosted SQLite backend runs index scans without `LIMIT`: it groups every retained version in the range, then JSON-parses each live doc (verified: `convex-backend@155deb4…/crates/sqlite/src/lib.rs:127-222`). Every seek therefore costs the whole remaining table. A read-only replay of discovery alone on dev hit the 15 s `DATABASE_UDF_SYSTEM_TIMEOUT_SECONDS` at 16.1 s. The 500-point cap (4c0e699) **is deployed** (prod `lastPushEvent` 2026-10-25 15:59 UTC) and doesn't touch that cost. | PR 2 |
| BUSU-BACKEND-1 | `sync-routes` dev "missed" every hour (150+ events) | **High.** Dev currently has **no static crons**: only the two realtime registrations exist, while prod has all 8 (verified on both). All 8 were registered on both on 2026-09-11 (`active/self-hosted-convex-migration.md:45`), so dev's static registrations were deleted later; the caller is unknown. The defect is that scheduling is a manual runtime step. A manual run on 10-20 created the dev monitor environment. | PR 1 |
| BUSU-BACKEND-6 | `sync-routes` batch rejected: `agency_id: "2"` vs `v.float64()` | **High.** Tranzy flipped a numeric ID to a string (12:07 UTC); nothing normalizes before mutation args. iOS/Android decode `agencyId` as `Int`. Stored IDs/enums on both deployments fit Int32 (verified in round 2). | PR 3 |
| BUSU-BACKEND-4 | `vehicles` Tranzy 500 after retries | **Medium.** One captured exhausted run (12:05 UTC). The in-memory throttle hides any later ones. Today every exhausted run is an error issue. | PR 4 |
| BUSU-IOS-4 | `InternalError("channel closed")` in `stops.fetchAll`, 1 s after launch | **Medium.** A Rust core oneshot is dropped when an action races the websocket connect/reconnect. This is a demonstrated *sufficient* cause, reproduced with ConvexMobile 0.8.1 + a delayed fake server, after which the same client recovered. It is not proven to be IOS-4's exact path. `loadAllStops()` never retries. | PR 5 |
| BUSU-IOS-2 + -3 | "Fatal App Hang Fully Blocked", dev + TestFlight 358 on one iPhone, 192 ms apart | **Likely detector/lifecycle artifact:** Mihai was force-quitting and rebooting while testing the final build. Both apps had an idle main run loop and no app frames, after a shared low-memory warning. Sentry deprecated the legacy detector in Cocoa 9.29 and recommends MetricKit. | PR 5 |

**Impact today:** low. The shapes update phase completes before prune fails, so geometry is current. 6 trip-unreferenced shapes (2,048 points) linger; whether they are still in the Tranzy feed is unverified. Dev's static tables are stale for an unknown time.

## Design principles

1. **On self-hosted SQLite a range read costs the whole range, including retained versions and tombstones.** `.first()`, `.take(n)` and `.paginate()` bound results, not work. Every query must be equality-bounded on a range that is small even after churn. Respect the per-transaction limits: 32k docs read, 16k written. As of 2026-10-26, `pruneShapes` is the only broad-range read. Capture this as `.claude/rules/convex-selfhost.md`.
2. **Normalize at the boundary, keep internal contracts strict.** Upstream data is coerced in the fetch action into today's mutation-arg contract. Schema, validators and the iOS/Android DTOs keep their types.
3. **A destructive change is applied only when two consecutive runs propose the *identical* change**, compared by fingerprint, not by count. "Destructive" means removing a shape, shrinking a shape sharply, or deleting more than 20% of a static table's rows. A different or healthy observation in between resets it. A one-off truncated feed changes nothing; a real timetable change lands one cycle later, automatically.
4. **Every producer reports a truthful outcome:** `accepted | degraded | idle | failed` (a throw means failed). An empty or held feed is degraded and never refreshes `lastAcceptedAt`.
5. **One notifying owner per failure.**
   - Static jobs: the Sentry cron monitor owns availability.
   - Realtime jobs: the durable job incident owns "running but failing", and the `realtime-health` monitor owns "not running / stale without failures".
   - Every other event is diagnostic, tagged `notify: "false"` (string value); the alert rules ignore that tag. Verify that a diagnostic event followed by a notifying event in the same issue still notifies.
6. **Telemetry never blocks or masks the work.** Outcome and health are persisted first; Sentry sends are best-effort with a 3 s deadline; the original error is always rethrown.
7. **Retry only what is safe to repeat.** All iOS actions are read-only `runQuery` wrappers; mutations are never retried blindly.

## PR 1: native scheduling, health table, truthful outcomes (foundation; effort M, risk medium)

### All eight jobs become native crons; `@convex-dev/crons` is removed

The component exists so idle realtime crons don't burn function calls, which mattered on the Convex Cloud free plan and doesn't on self-hosted. Its overlap guard is also dead: `executionJobId` is never written (`@convex-dev/crons@0.1.9 src/component/public.ts:285-303`). Its scheduler state isn't reachable from app code, and the dynamic register/deregister path has races and can lose crons silently.

- **`convex/crons.ts`:**
  - the six static jobs on the cronspecs from `syncSchedules.ts`;
  - `sync-vehicles` every 20 s and `sync-trips` every 5 min, all passing `{ scheduled: true }` (native cron args are serialized as given: `convex/src/server/cron.ts:258-265`).
  - Native crons never overlap themselves.
- **Activity gate moves into the realtime actions:** first step `isClientActive` (singleton read); if no client is active, return `idle` with no Tranzy call. Idle cost: ~4.6k trivial executions/day on our own VPS.
- **Delete:**
  - `cronManager.ts`;
  - the heartbeat's registration side effects;
  - the `deregisterRealtimeCrons` calls in the fetch actions;
  - the crons component from `convex.config.ts`.
- **Update the runbooks** that mention manual registration: `active/self-hosted-convex-migration.md:290` and `backlog/convex-prod-schedules-deploy.md`.
- **`scheduled` stays optional (default false)**, so a manual `convex run` or a leftover `{}` invocation never checks in to a monitor.

### `syncHealth` table (minimal now; incident fields in PR 4)

- One row per job, index `by_job`: `lastAttemptStartedAt`, `lastAcceptedAt`, `lastOutcome`, `consecutiveFailures`, `failureSince`, `pendingDestructive?: { fingerprint, observedAt }`.
- Every run writes it once, before telemetry. A completion whose `startedAt` is older than the stored `lastAttemptStartedAt` is ignored.
- `clientActivity` gains `activatedAt`, for PR 4's grace logic. It is set when a heartbeat arrives and the *previous* `lastSeenAt` is older than the 5-min activity window. Bootstrap: if the existing singleton has no `activatedAt`, treat it as `lastSeenAt`.

### Outcomes and telemetry in `syncJob`

- `accepted` → ok check-in.
- `degraded` → error check-in plus a diagnostic event (`notify:false`); the monitor owns notification.
- `idle` → realtime only; no Sentry traffic.
- `failed` → error check-in for static jobs plus a diagnostic event. Realtime incident handling lands in PR 4; until then, keep today's behaviour behind the durable record.
- **Empty feeds:** every Tranzy producer returns degraded on an empty array, and data is untouched (`mirrorRows` already returns early). The exception is vehicles outside 03:00–20:00 UTC service hours, which is accepted.
- **CTP schedules:**
  - `fetchSchedule` returns a tagged result `ok | notFound | failed` instead of `null`;
  - every request is bounded by `AbortSignal.timeout(15 s)` (headers + body);
  - baseline = the route/service-day pairs stored in `schedules`, **read before any upsert**;
  - the run is degraded when any baseline pair comes back `failed` **or** `notFound` (a known timetable vanishing must not stay served under a healthy check-in), or when total `ok` is zero;
  - `notFound` is expected only for pairs outside the baseline;
  - bootstrap (empty baseline, e.g. a fresh deployment): accepted only if `ok > 0` and `failed == 0`, otherwise degraded.
- **Telemetry sends:** a 3 s `AbortSignal.timeout`, failures logged without the DSN, run after the health write.
- **`environment()` returns null when `SENTRY_ENVIRONMENT` is unset**, which disables sending. Ordering: set `SENTRY_ENVIRONMENT=production` on prod (approval) before deploy.

### Cutover (per deployment; two deploys from two commits in this PR)

1. **Deploy A** (commit 1): add `syncHealth` and the outcome model, remove the heartbeat's registration path, and add the internal mutation `deleteAllComponentCrons` (via the component's `delete`). It adds no native crons yet.
   - Run `deleteAllComponentCrons` (approval).
   - Verify drain, read-only, in the **component's** namespace: component-launched actions are scheduled there, not in the root table (verified on dev in round 3).
     ```sh
     ./selfhost/env.sh <env> bunx convex data --component crons crons                               # must be empty
     ./selfhost/env.sh <env> bunx convex data --component crons _scheduled_functions --format json  # no pending/inProgress
     ```
   - The window must not cross a static slot: :07/:17/:27/:37/:47, 03:37 shapes, 03:47 agencies, Monday 04:00 schedules.
2. **Deploy B** (commit 2): add `crons.ts`, remove the component from `convex.config.ts` (it unmounts; its data is kept and inert), delete `cronManager.ts`. Read back the native crons in the dashboard or the `_cron_jobs` system table.
- Dev has no static registrations, so on dev step 1 only clears the two realtime entries.
- **Rollback (reverse cutover):** a prepared rollback branch = commit 1's state with the component mounted and a `registerAllSyncCrons` that passes **`{ scheduled: true }`** (today's helper passes `{}`, which would silence check-ins once `scheduled` defaults to false).
  1. Deploy the rollback branch; this removes the native crons.
  2. Confirm no native sync run is in progress (root `_scheduled_functions` + logs).
  3. Run `registerAllSyncCrons` (approval).
  - The exact commands go in the PR description.

## PR 2: shapes sync (fixes BACKEND-3/-2; effort M, risk medium)

### Design

- **`shapeCatalog` table:** one tiny doc per stored shape: `shapeId`, `syncedAt`, `pending?: { kind: "remove" | "shrink", fingerprint, observedAt }`, index `by_shape_id`. It is the only way prune learns which shapes exist; reading ~330 small docs per run is cheap.
- **One complete shape per mutation:** `syncShape({ shapeId, points, runStartedAt })` and `removeShape({ shapeId, runStartedAt })`.
  - Each reads that shape's existing points (`eq(shapeId)`, ≤ `MAX_SHAPE_POINTS`) plus its catalog row, decides, writes points and catalog together, and returns.
  - The worst case is 5,000 existing + 5,000 written, inside 32k read / 16k write.
  - About 330 small mutations per run; today's per-2,000-point batches measured p95 487 ms, so the run fits easily in the action budget.
- **No catalog-derived decision trusts stored metadata.** Shrink and removal compare against the points actually read in the same mutation, so a catalog that went stale (for example after a rollback) can't mislead it.
- **Bounds and validation before any write:**
  - non-empty feed;
  - every shape has ≤ `MAX_SHAPE_POINTS = 5000` points (largest today: 1,284);
  - finite, in-range lat/lon;
  - integer sequences, unique per shape;
  - non-empty `shape_id`.
  - A violation → degraded, nothing written. Trip coverage (against `trips`, which is now refreshed every 5 min only while clients are active) is a logged warning, not a gate.
- **Two-observation rule (principle 3), per shape:**
  - **Removal:** a catalog shape absent from the feed gets `pending = { kind: "remove", fingerprint: "absent" }`. If it is still absent on the next run, `removeShape` deletes all its points and its catalog row in one mutation. If it reappears, pending is cleared.
  - **Sharp shrink:** a shape whose incoming point count is < 70% of its stored points is held, with `pending = { kind: "shrink", fingerprint }`. The fingerprint is a hash over the points sorted by sequence, each canonicalized as `sequence|lat|lon|dist` (null → empty). It is applied only if the next run brings the **identical** geometry hash; a different one replaces the pending candidate.
  - **Mass event:** more than 25% of catalog shapes changing destructively in one run → a diagnostic warning. No extra gate: the per-shape rule already needs two identical observations, so a single truncated feed can't remove anything, and a repeated identical one is accepted the same way a real seasonal change would be.
  - **Residual risk:** a feed that truncates the same way two nights in a row is accepted, and so is a slow shrink under 30% per night. That is the price of no manual gate.
- **Fencing:** `removeShape` is a no-op if `catalog.syncedAt >= runStartedAt` (a newer run touched it). Native crons don't overlap; manual runs need approval.
- **Remove `pruneShapes`** and its scan.

### Bootstrap (no seed step)

- The first run creates catalog rows for every feed shape.
- Legacy points-only shapes without a catalog row are invisible to prune and harmless.
- **One-off cleanup** (approval), after two full runs: enumerate stored IDs with the investigator's read-only 4-ID sliced walk, then call `removeLegacyShape` for each stored ID with no catalog row. On prod that should be at most the 6 known IDs.

### Rollout and rollback

- **Before the prod deploy:** `convex export` of prod (approval; starts `backlog/prod-backups.md`).
- **Dev first:** dev's first run after PR 1 is full-churn against stale data, which is the load test. Acceptance: the whole action completes; every shapes mutation is < 5 s; total duration is recorded; final counts match the feed. The ~330-mutation timing in this plan is an estimate from read-only batches.
- **Prod:** deploy outside 03:37 UTC and observe two nightly runs. The second exercises pending → apply.
- **Rollback artifact (prepared in the PR):** the previous commit with the `pruneShapes` call removed from `fetchShapes`, so rollback can't run the destructive old prune. Old `updateShapes` writing points without the catalog is fine: on roll-forward, decisions read actual points, and `syncShape` re-establishes catalog rows for feed shapes on the first run.
- **Restoring geometry** (if ever needed; approval): the pre-deploy export predates `shapeCatalog`, and `convex import --replace` only replaces tables present in the backup.
  1. Pause sync: deploy with the `sync-shapes` cron removed.
  2. Import only `shapes` from the export (`--table shapes --replace`).
  3. Clear `shapeCatalog` with an internal mutation (~330 rows, small `_id` batches).
  4. Redeploy the cron.
  - The next run rebuilds the catalog from the feed. Decisions read actual points, so an empty catalog is safe.

## PR 3: Tranzy contract normalization + table snapshot safety (fixes BACKEND-6; effort M, risk medium)

- **Coercion helpers next to `pick`** in `tranzy/lib.ts`, applied in each endpoint's existing mapping step. No parser framework.
  - `int(v, path)`: a number or strict integer string; a safe integer within Int32; rejects blank, fractional or non-finite values with `TranzyContractError(endpoint, path)`.
  - `str(v, path)`: exact text; a number becomes its decimal string only where the field is textual (`stop_code`, labels).
  - **Missing and null both become `null`** for today's required-nullable args (all vehicle fields, `block_id`, `stop_code`). Validators stay the same, and the vehicles `label === null` filter keeps working.
  - Enums (`direction_id`, `location_type`, `route_type`) are range-checked.
- **Duplicate business keys** → contract error, nothing written.
- **Table snapshot safety (principle 3)** for routes, stops, stopTimes, trips and agencies, but not vehicles, which are legitimately volatile, nor CTP schedules, which only upsert and are covered by PR 1's coverage check.
  - If a run would delete more than 20% of stored rows, the **whole table** is held: no inserts, updates or deletes. It is degraded, with `syncHealth.pendingDestructive = { fingerprint: hash(sorted deleted keys + incoming row count) }`.
  - The next run with the identical fingerprint applies; a different one replaces it.
  - Holding the whole table avoids mixing two timetables (stopTimes keys are `tripId:stopSequence`).
  - For trips (5-min cadence while active), a hold lasts one cycle.
- Agencies: normalize `agency_id` with `int`. All stored agency IDs are already numeric (verified in round 2). Narrowing the schema union is a follow-up.

## PR 4: incident policy and realtime robustness (fixes BACKEND-4 noise; effort M, risk low-medium)

- **Incident fields on `syncHealth`:** `incidentOpen`, `incidentClass`, `incidentFingerprint`, `lastNotifiedAt`.
- **Realtime jobs own their "running but failing" incidents (principle 5):**
  - `TranzyUpstreamError` (5xx/429/network/timeout after retries): the incident opens at ≥ 3 consecutive failures **and** ≥ 60 s (vehicles), or ≥ 2 failures (trips). Warning level.
  - `TranzyContractError`, validation errors and our bugs: open on the first failure. Error level, fingerprint `['sync-contract', endpoint, fieldPath]`.
  - Config errors (401/403/missing key): open immediately.
  - Notifying events only on open, every 6 h while open, and on recovery (1 accepted run). Everything else is diagnostic.
- **Static jobs:**
  - The monitor owns notification: `failure_issue_threshold: 2`, `recovery_threshold: 1` for hourly jobs; `1/1` for daily/weekly.
  - `in_progress` + terminal check-ins share the same `check_in_id`; `monitor_config` goes on `in_progress` only; `max_runtime` per job comes from measured durations.
  - Contract errors on static jobs are diagnostic events. The monitor's error check-in notifies, and the event carries the field path for debugging.
- **`realtime-health` native cron (every 5 min) with its own monitor:**
  - It always checks in ok, **including while idle**, so Sentry's missed-check-in still detects a dead checker.
  - It checks in error only for "not running": clients active, no job incident with a failed attempt in the last 10 min (an old open incident can't keep it green after its producer stops), and `max(lastAcceptedAt, activatedAt)` older than 3 min (vehicles) or 15 min (trips). Failing jobs are already owned by their incident, so nothing is duplicated.
  - **Content freshness:** vehicles count as `accepted` only when they include at least 1 fresh *displayable* vehicle (routed and positioned) during service hours. This replaces the current any-raw-vehicle check.
- **`tranzyFetch`:**
  - **Total deadlines:** vehicles 12 s with at most one retry; trips 60 s; static jobs 120 s.
  - **Quota:** dev and prod use separate Tranzy keys, 5,000 requests/day each. Prod active all day spends ~4,680 (vehicles 4,320 + trips 288 + static ~74), so retries have ~300/day of headroom. A 429 is tagged as a quota error so it reads differently from an outage.
  - **Each attempt:** a timeout covering the body read; retry on network errors; jitter; `Retry-After` capped to the remaining budget; no retry on 401/403/404.
- **Vehicles ordering fence:** `updateVehicles` ignores a snapshot whose fetch started before the last applied one. Native crons already prevent overlap, so this is defence in depth.
- **Sentry alert rules** (approval):
  - production: notify on issues without `notify:false`, plus all monitor issues;
  - development: the same filters, non-paging delivery.
  - Resolve BUSU-BACKEND-1/-4/-6 after verification.

## PR 5: iOS resilience + Sentry signal (fixes IOS-4; trims IOS-2/-3; effort M, risk medium)

- **Read helper:**
  - `ConvexService.read(name, args)` makes 3 attempts with 0.5 s / 2 s backoff plus jitter.
  - It retries **only** `ClientError.InternalError(msg: "channel closed")`. Rust transport failures surface as `InternalError` strings, so there is no URL-code branch.
  - All six read-only actions go through it.
  - Subscriptions keep their loops, with capped increasing backoff.
- **Recovery, kept concrete:**
  - **Two retained resource tasks** (stops, routes) plus an explicit load state each (`idle / loading / loaded / failed`). A caller or recovery awaits the existing task; a reconnect never starts a second call while one is pending, because Rust replays it.
  - **One `recoveryToken`** (an integer on the repository), bumped by recovery. Visible screens with a **failed** load (`LineDetailView`, `SchedulesView`, stop routes) use `.task(id: recoveryToken)` and rerun only when their own state is failed.
  - **Triggers:** initial start, scenePhase `.active`, and the websocket becoming `connected`. Subscribe to `watchWebSocketState()` early. It doesn't replay, so start and foreground never depend on seeing `connected`.
  - **After every await:** check `Task.isCancelled` and the current selection before touching cache, UI or reporting. FFI calls in 0.8.1 can't be cancelled.
  - Publish cached routes **before** the network sync.
  - Fix `LineDetailView`'s pre-fetch `didLoad` and `SchedulesViewModel` marking failed routes as loaded.
- **`Telemetry.report`:** report only after the helper is exhausted and the task isn't cancelled. Check `SentrySDK.isEnabled` before consuming the once-per-launch slot. Keep separate slots per category (transport / decode / server / storage).
- **Sentry options:**
  - `enableAppHangTracking = false` and `enableMetricKit = true` in both environments; crash and watchdog tracking stay. Coverage differs, so validate on a device.
  - Add a non-secret `git_sha` tag and verify dSYM upload.
  - `tracesSampleRate` stays 1.0 (Q4).

## PR 6: Android parity (audit first)

Same Rust core (`convex` 0.8.0), with its own `telemetry/Telemetry.kt` and `data/TransitDataRepository.kt`. Do a read-only audit, then mirror PR 5's read helper, recovery and reporting changes where the gaps are confirmed.

## Testing

- **Backend unit tests (convex-test/vitest, `bun run test`):**
  - **Mapping tables per endpoint:** numeric strings, missing/null → null, Int32 overflow, fractional, enum range, extra keys, duplicate keys.
  - **Shapes:**
    - unchanged feed → **zero point writes**;
    - a changed shape is mirrored with its catalog row atomically;
    - removal only on the 2nd consecutive absence, and a reappearance clears pending;
    - a shrink held, then applied only on an identical hash, with a different hash replacing the candidate;
    - an oversized shape rejected;
    - `removeShape` is a no-op after a newer `syncShape`;
    - an empty feed is degraded and untouched;
    - a stale catalog (simulated rollback) doesn't cause a wrong shrink or removal.
  - **Tables:** a >20% drop is held whole, applied on an identical fingerprint and replaced on a different one; stopTimes is never partially applied.
  - **`syncJob`/health:**
    - outcome → check-in/event mapping;
    - no check-in when `scheduled` is false;
    - out-of-order completion ignored;
    - incident open/re-notify/recover across fresh module instances;
    - a slow or failing Sentry `fetch` doesn't delay persistence or mask the error;
    - `SENTRY_ENVIRONMENT` unset → nothing sent.
  - **Realtime:** idle → no Tranzy call; activation grace uses `activatedAt`; `realtime-health` checks in ok while idle, error when running-but-stale, and stays quiet while a job incident is open.
  - **`tranzyFetch`/CTP fake-fetch:**
    - 5xx then success, exhaustion, a body-read timeout;
    - `Retry-After` numeric, date and huge;
    - 401 with no retry;
    - total deadline respected;
    - CTP `ok/notFound/failed` tagging and route/day coverage degradation.
- **Not provable locally:** SQLite cost (dev logs after deploy; acceptance is every shapes mutation < 5 s, including dev's full-churn first run), the raw Tranzy contract (stored rows only prove what passed), and MetricKit/device behaviour.
- **Dev verification (after approved deploys):**
  - 8 native crons and the component gone;
  - two consecutive scheduled hourly dev check-ins for routes/stops/stop-times;
  - `sync-shapes` ok on two nights;
  - `realtime-health` ok while idle and while the dev app is open;
  - BUSU-BACKEND-1 stops producing events.
- **iOS:**
  - `BusuTests` over a fake *pending, non-cancellable* operation:
    - channel-closed then success → one result, no capture;
    - exhaustion → one capture;
    - cancellation followed by a late success → no write;
    - launch + `.active` + reconnect coalesce into one load;
    - a selection change during recovery publishes nothing stale;
    - a failed visible load reruns on a token bump.
  - `mise run ios:build`.
  - Simulator matrix (Mihai runs it): offline launch → restore without relaunch → stops, routes and the open line detail recover.
  - Device (iPhone 13, iOS 27): Low Power Mode, Wi-Fi ↔ cellular, long background, MetricKit delivery.
- `mise run check` before ending any backend PR.

## Implementation status (2026-10-26)

Worktree `/Users/mihai/.t3/worktrees/busu-cluj/mihai-sentry-hardening`. The stack is local only, not pushed:

| Branch | Commit | Content |
|---|---|---|
| `mihai/sync-native-crons` | 95d429c | PR 1 deploy A: outcomes, `syncHealth`, `deleteAllComponentCrons` |
| | 31f3842 | PR 1 deploy B: `crons.ts`, component unmounted |
| `mihai/shapes-catalog` | 6a86514 | PR 2 |
| `mihai/tranzy-contract` | 421031a | PR 3 |
| `mihai/sync-incidents` | a37ef60 | PR 4 |
| | 3ff17e0 | PR 4: run ordering (`syncHealth.begin`, superseded writes, back-to-back confirmation) |
| `mihai/sync-native-crons-rollback` | bf17856 | deploy A + `registerAllSyncCrons({ scheduled: true })` |
| `mihai/shapes-catalog-rollback` | 4f7a726 | PR 1 minus the prune call |
| `mihai/ios-convex-resilience` | 1c071f6 | PR 5 (worktree `t3-e432e659`) |

Both rollback schemas declare every table and field the full stack writes, so a rollback deploys over existing rows.

Deviations from the plan text, decided while implementing:

- **Idle runs aren't recorded at all.** Writing `syncHealth` every 20 s while idle bought nothing.
- **Manual runs skip the activity gate.** `scheduled: false` means a person asked for the run, so a manual `fetchTrips` works on a fresh deployment.
- **Legacy cleanup is its own mutation.** `removeLegacyShape({ shapeId })` deletes a shape stored before the catalog existed and refuses any shape the catalog tracks.
- **Runs are ordered by a start marker.** Every non-idle run first calls `syncHealth.begin`, which is mandatory: it sets `lastAttemptStartedAt` and keeps the one before as `previousAttemptStartedAt`.
  - Every sync write calls `currentRun` and aborts (`superseded`) if a newer run of its job has started; the run then ends idle.
  - A pending change (shape or table) is confirmed only if `pending.observedAt === previousAttemptStartedAt`, i.e. the run right before proposed it. Empty, failed and crashed runs all break the sequence.
  - This replaces the vehicles-only snapshot fence and the shape `syncedAt` fences.
  - Idle realtime ticks don't begin, so they don't count as runs.
  - `lastOutcomeAt` is the start of the run `lastOutcome` belongs to. `realtime-health` uses it to judge "recently failing", because `begin` moves `lastAttemptStartedAt` ahead before a run has an outcome.
  - A superseded scheduled run checks in as error: the manual run that replaced it never checks in, so the slot can't claim a success it didn't see.
- **One incident per realtime job.** While it's open, a failure with different details doesn't open a new incident; it re-notifies only after 6 h, under the original fingerprint.
- **Vehicles are judged by what the map shows.** The fresh-position check uses `isLive` plus a known route (the same rules as `liveVehicles`), counted by `updateVehicles`.
- **Contract errors are failures, not degraded runs.** A shape with a fractional sequence now fails the run as a contract error.
- **Two separate fingerprints:**
  - the shape fingerprint is SHA-256 over the canonical points;
  - the table snapshot fingerprint is cyrb53, computed synchronously inside the mutation.
- **Monitor config ships with the deploy.** The `in_progress` check-in carries `monitor_config`, so the first scheduled run after a deploy updates the Sentry monitor settings. **Dev and prod share them**, so the dev deploy changes prod's thresholds and `max_runtime` too.

### Dev rollout: done 2026-10-26 (approved as "go dev")

- **Deploy A (95d429c):** the component had no crons and nothing pending (realtime had idle-deregistered). `deleteAllComponentCrons` returned `[]`, and the drain check found nothing pending or in progress.
- **Top of stack (`mihai/sync-incidents`):** deployed at 20:16 UTC; the component was unmounted. The native crons started right away: the realtime jobs went idle, `realtime-health` ran, and `sync-stops` fired at 20:17 (2 inserted, 1 updated, 2 deleted, accepted). Its Sentry `development` check-in arrived ok, and the monitor now shows `max_runtime` 5.
- **Manual `fetchShapes`, the full-churn load test:** accepted in 38 s. It covered 320 shapes and 120,184 points (4,472 inserted, 34,485 updated, 377 deleted, 0 held). All 320 `syncShape` mutations stayed under 423 ms (average 81 ms), against the < 5 s acceptance bar.
- **Surprise:** the local `convex codegen` runs had staged a `shapeCatalog.by_shape_id` index on dev. Deploy A removed it and the final deploy re-added it. Codegen against a self-hosted deployment pushes the schema for analysis, so don't point it at prod.
- **Still to watch on dev:**
  - two hourly check-ins each for routes, stops and stop-times;
  - `sync-shapes` at 03:37 UTC;
  - `realtime-health` and the vehicles/trips `syncHealth` rows while the dev app is open;
  - BUSU-BACKEND-1 going quiet.

### Dev rollout steps (as run)

All commands run from `packages/backend`.

1. Deploy A, from a checkout at 95d429c:
   ```sh
   ./selfhost/env.sh dev bunx convex deploy
   ```
2. Clear the component's crons:
   ```sh
   ./selfhost/env.sh dev bunx convex run cronManager:deleteAllComponentCrons
   ```
3. Verify the drain:
   ```sh
   ./selfhost/env.sh dev bunx convex data --component crons crons
   ./selfhost/env.sh dev bunx convex data --component crons _scheduled_functions --format json
   ```
   Expect no crons, and no `pending` or `inProgress` jobs.
4. Deploy the top of the stack (`mihai/sync-incidents`), which covers deploy B and PR 2–4 at once on dev:
   ```sh
   ./selfhost/env.sh dev bunx convex deploy
   ```
5. Optionally exercise shapes now instead of waiting for 03:37 UTC (data-mutating on dev):
   ```sh
   ./selfhost/env.sh dev bunx convex run tranzy/shapes:fetchShapes
   ```
6. Watch:
   - `./selfhost/env.sh dev bunx convex logs`;
   - `bunx convex data syncHealth` and `bunx convex data shapeCatalog --limit 5`;
   - the Sentry dev monitors.

   Acceptance is the "Dev verification" list under Testing.

## Approvals this plan will need (plan approved 2026-10-26; each action below still needs its own go-ahead)

- **Per PR:** dev deploy, then prod deploy (PR 1 is two deploys per deployment)
- **Before PR 1:** `SENTRY_ENVIRONMENT=production` on prod
- **PR 1:** the `deleteAllComponentCrons` runs; the rollback re-registration if needed
- **PR 2:** a prod `convex export` before deploying, plus a restore if ever needed; the one-off legacy shape cleanup by explicit IDs
- **Sentry:** alert rules, monitor creation/config for `realtime-health`, and issue resolves
- **Optional:** a Tranzy key via secret card, to check whether the 6 legacy shapes are still in the live feed

## Open questions for Mihai

1. ~~Do dev and prod share one Tranzy key?~~ **Answered:** separate keys, 5,000/day each. See the quota note in PR 4.
2. ~~Destructive-change thresholds~~ **Answered:** 70% shape shrink, 20% table deletes, one identical repeat.
3. ~~Compact shape storage~~ **Answered:** follow-up only if `sync-shapes` is still slow on dev after PR 2.
4. ~~iOS prod `tracesSampleRate`~~ **Answered:** stays 1.0; lower it if Sentry quota warns.
5. ~~Anything special about 2026-10-23 21:33 UTC on the iPhone?~~ **Answered:** force-quits and reboots while testing the final build. This supports the false-positive reading of BUSU-IOS-2/-3.

## Follow-ups (out of scope)

- Measure `liveVehicles`/`stopArrivals` cost against `vehicles` churn on SQLite.
- `liveVehicles` results don't expire on a frozen feed (no writes, no rerun); clients could expire markers locally.
- Client shape caches are keyed by `shapeId` for 30 days, so changed geometry under the same ID never reaches them; the catalog could carry a version.
- Backend release tagging with the git SHA via a `backend:deploy` task.
- Upgrading the self-hosted image or moving to Postgres: a separate infra plan.

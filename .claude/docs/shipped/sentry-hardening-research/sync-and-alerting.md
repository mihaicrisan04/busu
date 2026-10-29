# Tranzy sync resilience and Sentry signal — research

> **Status:** in-review · **Updated:** 2026-10-26
> Research handoff, not an approved implementation plan. Source pin: `e00676ec1ac43d1c6fa2e7f2dee6ae43b6a1b86b` (develop worktree). All timestamps below are UTC.

The immediate dev problem is missing static cron registrations. The route failure is a real ingestion-contract bug: Tranzy sent `agency_id: "2"` where both our mutation validator and routes schema require a number. A single exhausted vehicle 500 currently produces an error issue regardless of whether users lose fresh data. The recommended design keeps strict internal/mobile contracts, normalizes upstream data before mutation, records durable sync health, and separates debugging exceptions from availability/freshness incidents. Dev keeps monitoring and alerts.

## Scope and evidence limits

- Read `CLAUDE.md`, `.claude/docs/transit-data-model.md`, `.claude/plans/active/self-hosted-convex-migration.md`, all seven Tranzy actions/validators, schema, sync/mutations, cron manager, activity gating, Sentry wrapper, server queries and mobile ID consumers.
- Used the authorized `selfhost/env.sh` wrapper for `env list` (names only), `data`, `function-spec`, and bounded log history. Never directly opened `.env*`, key files, or environment values. No deployment actions/mutations, environment writes, Sentry mutations, commits, pushes, or PRs. No main-checkout edits.
- Used Sentry read tools for BUSU-BACKEND-1/-4/-6 and cron monitors. Shapes failure investigation is excluded; shapes field contracts are included in the endpoint audit.
- No direct fresh Tranzy fetch: there was no authorized key value available to the investigator, and retrieving deployment values is forbidden. The fallback is deployed data plus logs and Sentry's captured failing field. Stored data has already passed validators and null-to-undefined mapping; it cannot reveal rejected upstream rows, unknown keys stripped by `pick`, or whether an absent stored optional began as null versus missing. **This is not a certification of today's complete raw upstream contract.**
- Observations are snapshots, not a frozen deployment. During research dev changed from no registered crons to two realtime registrations created at `2026-10-26T16:22:24.559Z`; the investigator performed no operation that could register them. Both snapshots had zero static registrations.

## Q1. Why dev does not check in

### Confirmed cause: no static jobs are registered on dev

Read-only commands, run from `packages/backend`:

```sh
./selfhost/env.sh dev bunx convex env list | cut -d= -f1
./selfhost/env.sh prod bunx convex env list | cut -d= -f1
./selfhost/env.sh dev bunx convex data --component crons crons --format json --limit 100
./selfhost/env.sh prod bunx convex data --component crons crons --format json --limit 100
./selfhost/env.sh dev bunx convex function-spec
```

| Observation | Dev | Prod |
|---|---|---|
| Sentry variable names | `SENTRY_DSN`, `SENTRY_ENVIRONMENT` present | `SENTRY_DSN` present; `SENTRY_ENVIRONMENT` absent |
| Other deployment variable names | `CLERK_JWT_ISSUER_DOMAIN`, `TRANZY_AGENCY_ID`, `TRANZY_API_BASE_URL`, `TRANZY_API_KEY` | Same |
| First crons component read | `There are no documents in this table.` | All six static jobs and both realtime jobs |
| Repeat dev read | Only `sync-vehicles` interval 20,000 ms and `sync-trips` interval 300,000 ms | Static jobs already matched source |
| Static registrations | **None in either dev snapshot** | routes `7 * * * *`; stops `17 * * * *`; stop-times `27 * * * *`; agencies `47 3 * * *`; schedules `0 4 * * 1`; shapes `37 3 * * *` |

Variable-name presence disproves the hypothesis that the names are missing on dev. It does not prove their values are nonempty/correct or that current dev telemetry ingestion works. Prod's missing environment variable is consistent with its observed `production` events because `sentry.ts:13` defaults to production. Make both environments explicit in the future.

`activity.ts:9–19` only registers `REALTIME_CRONS`. Static registration is a separate internal mutation (`cronManager.ts:116–120`); no automatic deploy-time call exists in this checkout. `registerCrons` only checks whether a name exists (`cronManager.ts:76–87`), so it cannot reconcile a stale schedule/target. That is a real future hazard, **but old static interval schedules are not the current dev cause: the static records are missing altogether.**

Realtime runs do not produce Sentry monitor check-ins: `sentry.ts:83–84` returns for jobs absent from `STATIC_CRONSPECS`; vehicles/trips are excluded (`syncSchedules.ts:6–19`). Therefore visible vehicle sync logs never proved static cron monitoring was healthy.

### Retained log evidence and the October 20 hypothesis

Bounded `convex logs --history 10000 --success --jsonl` yielded only 1,001 retained records covering `2026-10-25T09:32:39.125Z` to `2026-10-25T15:56:10.800Z`. Counts: 191 vehicle action records, 13 trip action records, 56 heartbeat records, 203 component rescheduler records, **zero static sync action records**. Some records include progress and completion; these counts are not all distinct successful runs.

Representative retained records, shortened to relevant fields:

```text
2026-10-25T10:35:58.812Z  tranzy/vehicles:fetchVehicles caller=Scheduler
2026-10-25T10:35:58.815Z  "no active clients; disarming realtime crons"
2026-10-25T10:35:58.869Z  cronManager:deregisterRealtimeCrons caller=Action
  "Deleting cron j5729b98t9zr6vjw2ry75b5mkn8gx5kd"
  "Deleting cron j5771m0n1xrc7ht3c1nrhafx1d8gxrva"
```

Sentry live read:

- [sync-routes monitor](https://mihais-org-c0.sentry.io/crons/busu-backend/sync-routes/): development last-check-in metadata `2026-10-20T11:04:13Z`, environment status error; production check-ins continued through `2026-10-26T16:07Z`.
- [BUSU-BACKEND-1](https://mihais-org-c0.sentry.io/issues/BUSU-BACKEND-1): 150 occurrences at inspection, latest `2026-10-26T16:12Z`, failure reason missed check-in, environment development. Thresholds in issue context were null.
- `find_monitors(environment=development)` returned only sync-routes.
- A narrowed `get_monitor_details` for October 20 returned a historical row at `11:04:22.543Z` labelled **ok**, then missed at `11:12:14.181Z`. This conflicts with the supplied description of the one check-in as error and with the current environment's error status. Current environment status may describe the later incident, but the tool output is insufficient to settle the original row. Do not turn that discrepancy into a proven initial action failure.

An isolated off-slot check-in is consistent with a manual invocation. The wrapper checks in on every invocation and has no scheduled/manual distinction (`sentry.ts:102–119`); a manual call can establish an hourly monitor without establishing an hourly job. **The original caller and the historical removal/non-registration of static crons cannot be proved from retained logs.** October 20 is outside their window. Missing current static jobs is proved; attribution to a specific manual operation is not.

### Recommended design

**Medium effort / low-to-medium risk:** reconcile desired static crons after each approved deploy on both environments, comparing name, schedule (including explicit UTC timezone), target and arguments. Register missing, replace changed, leave identical records untouched. Make this an explicit deploy step with a read-back assertion. Heartbeats continue to own realtime jobs. Do not arm realtime jobs as a side effect of static repair.

Add registry health to the freshness checker, so a missing job is detected even if its Sentry monitor environment has never been created. A deployment verification must wait for real scheduled dev check-ins; a manual fetch is not sufficient proof.

**Alternative, medium effort / medium risk:** move the six always-on jobs into native `convex/crons.ts` so deployment owns their lifecycle, retaining the component for heartbeat-gated jobs. It reduces runtime registration drift but needs an approved one-time component cleanup to avoid double execution. Do not combine that migration with an unreviewed repair.

The immediate command that would need explicit approval, **not executed**, is:

```sh
cd packages/backend
./selfhost/env.sh dev bunx convex run cronManager:registerStaticDataCrons
```

This registers all six static jobs, including shapes. If the separate shapes investigation requires keeping it stopped, approve a narrower implementation/registration path first; there is no current CLI argument selecting a subset. The command fixes missing records only, not stale existing schedules.

## Q2. Schema drift audit and normalization

### Evidence: deployed dev data, not raw Tranzy responses

Read every stored dev row in agencies/routes/trips/stops/stopTimes/vehicles using `data --format json --limit 10000`; sampled the newest 2,000 shape points. Counts/types were computed in memory and only summaries and transit examples printed.

| Table | Rows inspected | Stored field types and absences |
|---|---:|---|
| agencies | 6, complete | `agencyId` number in all 6; name/lang/timezone strings; URL string in 5, absent in 1 |
| routes | 169, complete | routeId/agencyId/routeType numbers; short/long name/color/description strings in all |
| trips | 320, complete | routeId/directionId/blockId numbers; tripId/shapeId/headsign strings; accessibility and bikes fields absent throughout |
| stops | 915, complete | stopId/lat/lon/locationType numbers; name string; code string in 590, absent in 325; description absent throughout |
| stopTimes | 4,237, complete | Only tripId string, stopId number, stopSequence number; all optional fields absent throughout |
| vehicles | 416, complete | id/type numbers; label/timestamp/accessibility strings in all; coordinates absent in 10; speed absent in 17; routeId absent in 37; tripId absent in 260 |
| shapes | 2,000, sample | shapeId string; coordinates/sequence numbers; distance absent throughout sample |

Sanitized **stored** examples (camelCase is our database representation):

```json
{"routeId":211,"agencyId":2,"routeShortName":"M51U","routeType":3,"routeColor":"#000"}
{"routeId":212,"tripId":"212_1","shapeId":"212_1","directionId":1,"blockId":212,"tripHeadsign":"Disp. Grigorescu"}
{"tripId":"211_1","stopId":46,"stopSequence":20}
{"vehicleId":694,"label":"13BEO","timestamp":"2026-10-12T01:00:48.000Z","vehicleType":3,"bikeAccessible":"BIKE_ACCESSIBLE","wheelchairAccessible":"WHEELCHAIR_ACCESSIBLE"}
```

The vehicle example has no coordinates or route/trip references. That is legitimate dirty realtime data, not evidence of a failing sync. Static values may be old because the jobs are absent. No inference of current upstream completeness is warranted from this census.

### Every synced Tranzy endpoint

`tranzyFetch<T>` is an unchecked JSON assertion (`tranzy/lib.ts:50–83`), not runtime parsing. `pick` only removes unknown keys (`tranzy/lib.ts:8–18`); it neither coerces nor fills defaults. Each mutation then applies the corresponding validator and maps snake_case into schema fields, generally using `?? undefined` for optional fields.

In the table: required means missing/null currently fails; nullable-required means null is allowed but missing fails; optional-nullable accepts either absence or null. Numeric-string risks other than the confirmed agency incident are **coverage gaps to test**, not observed new incidents.

| Endpoint | TypeScript and mutation boundary | Stored schema | Concrete risk / proposed handling |
|---|---|---|---|
| `agency` | `agency_id` number|string; name required string; url/timezone/lang optional-nullable string. `tranzy/agencies.ts:9–17`, `validators/agency.ts:4–9` | agencyId number|string, name required, metadata optional (`schema.ts:110–116`) | Already accepts type flips but preserves different key types. `2` and `"2"` are different mirror/index identities. Normalize agency identity consistently with routes. Missing identity/name remains a contract failure. |
| `routes` | All seven fields required; route_id/agency_id/type number, remaining fields string (`tranzy/routes.ts:9–19`, `validators/route.ts:5–13`) | Numeric routeId/agencyId/type; names required; color/desc optional (`schema.ts:24–36`) | **Observed** agency_id `"2"` rejects whole batch: [BUSU-BACKEND-6](https://mihais-org-c0.sentry.io/issues/BUSU-BACKEND-6), `2026-10-26T12:07:00.169Z`, `.routes[0].agency_id`, validator float64. Next prod monitor slots 13:07/14:07 were ok. Color/desc null/missing would also fail despite optional schema. Normalize numeric IDs/type and optional color/desc; explicitly decide safe display fallback for missing long name. Preserve required badge/name identity. |
| `trips` | Numeric route_id; string trip_id/headsign/shape_id; direction literal 0|1; block_id nullable-required number; wheelchair/bikes optional-nullable number (`tranzy/trips.ts:16–27`, `validators/trip.ts:4–13`) | Same canonical types; block/accessibility/bikes optional; direction schema merely number (`schema.ts:38–50`) | Numeric strings currently fail numeric fields; numeric trip/shape IDs fail string fields; missing block_id fails though schema permits omission. Normalize refs consistently, optional metadata absent/null to omitted. Missing headsign may use an explicit display fallback; invalid direction or lost required refs must not silently become 0/empty identity. |
| `stops` | Required numeric stop_id/lat/lon, string name; desc optional-nullable; location optional-nullable literal 0–4; code nullable-required string (`tranzy/stops.ts:9–19`, `validators/stop.ts:4–21`) | Required ID/name/coordinates; desc/location/code optional (`schema.ts:62–72`) | Missing stop_code rejects batch; numeric code rejects string validator; string coordinate/ID/location rejects. Normalize numeric columns, textual code without erasing leading zeros, and optional metadata. Missing/bad coordinates or identity rejects snapshot; do not use 0,0. |
| `stop_times` | Required string trip_id; numeric stop_id/sequence; arrival/departure/headsign optional-nullable string; pickup/dropoff/distance/timepoint optional-nullable number (`tranzy/stopTimes.ts:9–22`, `validators/stopTime.ts:4–15`) | Same canonical types, optional metadata (`schema.ts:74–88`) | Validate key `(tripId,stopSequence)` and numeric stop refs/sequence; optional times genuinely absent in stored dev data. Preserve GTFS times beyond 24:00; do not parse them as ordinary civil-day dates. Invalid optional values may be omitted with a durable quality diagnostic; invalid keys must block destructive mirroring. |
| `vehicles` | All 11 fields nullable-required: numeric id/lat/lon/speed/route_id/type; string label/timestamp/trip_id/bike/wheelchair (`tranzy/vehicles.ts:23–37`, `validators/vehicle.ts:5–17`) | All columns optional (`schema.ts:7–22`); only rows with a non-null label are retained (`vehicles.ts:24–49`) | **Every omitted field currently rejects the batch**, despite nullable input and optional persistence. Accept missing optional feed properties; label must be usable before keying. Normalize numeric values and refs, validate finite/ranged coordinates and parseable timestamp; omit invalid optional fields with quality counters. Keep raw known/unknown accessibility text; do not convert realtime strings into GTFS trip numbers. |
| `shapes` | String shape_id; required numeric lat/lon/sequence; optional-nullable numeric distance (`tranzy/shapes.ts:9–15`, `validators/shape.ts:4–10`) | Same required/optional split (`schema.ts:52–60`) | Numeric-string coordinates/sequence currently fail; null/missing required points fail. Normalize identity/points before any mutation; validate whole snapshot first. Existing batching may commit partial progress; only mark full success after all batches/prune complete. The separate shapes runtime failure is outside this investigation. |

`sync-schedules` is a CTP CSV scraper, not an eighth Tranzy endpoint (`ctp/schedules.ts:20–29`). Its health still belongs in the common wrapper: an empty routes list produces zero tasks and a fulfilled scrape; no success-data invariant is checked (`ctp/schedules.ts:30–78`). Expected missing CSVs are not failures, so track coverage against the last accepted scrape rather than treating every 404 as an outage.

### Recommended normalization strategy

**Medium effort / medium risk:** replace unchecked generic feed assertions plus `pick` with explicit endpoint parsers over `unknown`, at the action boundary, before calling mutations. Use shared primitive helpers, but keep field requirements and defaults visible in each endpoint adapter. Continue ignoring additional upstream keys. Mutations/schema validate canonical internal values, not all possible upstream representations.

1. Validate top-level array and row objects; bound payload/row counts. Reject objects, null rows, malformed JSON, wrong envelopes and duplicate conflicting business keys with a typed contract error. Validate before a destructive write or the first batch.
2. Preserve current numeric routeId/stopId/agencyId and current string tripId/shapeId contracts. For numeric IDs/sequences/enums, accept an actual finite integer or a deliberately restricted integer string; reject null/blank/boolean/fractional/nonfinite/unsafe/out-of-range values. Check mobile Int32 range for IDs used by Kotlin `Int`. Do not let `Number(null)` or `Number("")` produce identity zero. Numeric agency/route strings such as `"2"` become `2`.
3. String business IDs preserve their exact nonempty lexical form. An actual safe integer can become its decimal string where that endpoint's contract allows it. Do not run composite IDs such as `"82_0"` through numeric coercion. Specify leading-zero policy per identifier: if distinct route identities appear that collapse after numeric coercion, reject with an actionable contract error and plan a real ID migration. Do not silently merge them.
4. Optional upstream absence/null both map to the canonical omitted field. Invalid optional metadata may be dropped, with a per-field quality count and bounded examples. Explicit defaults are allowed only for display metadata (for example long name/headsign), not keys, coordinates or type/direction enums. Retain schema-required routeShortName, and use a reviewed fallback only where UI expectations support it.
5. Labels/codes are text. Numeric labels/codes can become decimal text if safe; retain leading zeros on strings. Unknown accessibility string values stay representable; clients already compare known enums for display. Validate timestamps including excessive future skew; don't consider arbitrarily future timestamps fresh.
6. Do not silently skip malformed static identity rows and then mirror the reduced feed: `mirrorRows` deletes absent keys (`sync.ts:20–41`). Reject the snapshot and preserve last good data, or explicitly disable pruning for a diagnosed degraded run. If future realtime parsing drops invalid optional rows, apply the same deletion safeguard and quality accounting.
7. Nonempty does not imply complete. Add a conservative anomaly guard for unusually large count drops/duplicate collisions before pruning; this is a heuristic requiring review/override for legitimate timetable changes, not proof that every 200 response is complete. Never replace a substantial table with a suspicious tiny snapshot silently.

Internal validators should agree with the normalized model. An incremental first step could normalize into today's API-shaped mutation args (optional fields emitted as null where required) and keep persistence unchanged. A cleaner final interface accepts canonical rows and removes duplicate API types; choose one during planning, avoid maintaining two independently handwritten normalization contracts.

For agencies, current stored dev IDs are all numeric. Tightening agencies to canonical numeric IDs should follow a migration audit of **all prod and dev agency records**; prod agencies were not censused here. A nonnumeric external agency ID would require a separate mapping/product decision, not arbitrary coercion. Keep the existing union only as a migration boundary if needed, not as the intended final contract.

### Downstream effects: widening the schema alone is unsafe

- `routes.ts:15–24` forwards agency_id unchanged into numeric `routes.agencyId`. Widening only `validators/route.ts` simply moves BUSU-BACKEND-6 to schema validation. Widening schema too exposes a string through `queries:routes` (`queries.ts:52–56`) and `actions:getAllRoutes` (`actions.ts:30–34`).
- iOS `PlainRoute` decodes routeId and agencyId as `Int` (`apps/ios/Sources/Models/RouteBundle.swift:24–32`); SwiftData stores both as Int (`Models/Persistence/LocalRoute.swift:6–7`), and `SyncManager.swift:52–80` persists the DTO. String agency IDs would break that decoding path.
- Android has `Int` routeId/agencyId DTO fields (`data/convex/dto/RouteBundle.kt:31–40`) and Room entity fields (`data/local/Entities.kt:9–10`). Its `ConvexInt` currently tolerates numeric-string JSON via `.content.toDouble().toInt()` (`data/convex/ConvexNumbers.kt:14–19`), but arbitrary strings fail and fractional/overflow conversions are not a sound ID policy. This tolerance does not make widening safe for iOS or backend joins.
- Backend `Map` joins use typed values (`queries.ts:16,28,105`), and indexed lookups require the same key type (`queries.ts:294–300`, `favorites.ts:16,26–37`). `2 !== "2"`; widening routeId inconsistently breaks vehicle-route/trip joins, favorite lookups and route bundle queries. `mirrorRows` also keys by exact JS Map equality.
- No active agency table join was found in backend query code; `by_agency`/`by_agency_id` still need matching canonical identity for future consumers. Route IDs are broadly used in mobile selections, caches, favorites and persisted local data. Normalizing at ingestion keeps those contracts intact without an app migration.

**Alternative, low effort / low risk but narrow:** normalize only routes.agency_id, plus make obviously optional route metadata tolerant. It fixes the known failure quickly but leaves six endpoint parsers and missing-field hazards unresolved.

**Alternative, high effort / high risk:** migrate all GTFS IDs to strings end-to-end. More general for arbitrary operators, but requires coordinated schema/index/join/query-argument/mobile DTO/local database/favorites migration. It is a separate product/data-model project, not the smallest resilience fix. Widening every column to number|string is not recommended.

## Q3. Retry and alert policy

### Current behavior and evidence

- `tranzy/lib.ts:24–47`: up to three HTTP attempts, waits 500 ms then 1,500 ms; retry statuses 429/500/502/503/504. Positive numeric Retry-After overrides waits. Network exceptions are not retried, HTTP-date Retry-After is ignored, and there is no jitter, attempt timeout, elapsed deadline or cap on Retry-After. JSON parsing/body reading happens outside the retry loop (`lib.ts:75–83`).
- A 500 can exhaust all retries within about two seconds plus request time, so a minute-long upstream incident will defeat every attempt. The single vehicle event [BUSU-BACKEND-4](https://mihais-org-c0.sentry.io/issues/BUSU-BACKEND-4) at `2026-10-26T12:05:34.933Z` proves one exhausted action, not the total incident duration. It is near the route error but does not prove a shared root cause; the latter was a successfully received incompatible payload.
- `syncJob` reports every caught exception at error level and rethrows (`sentry.ts:112–119`), while static jobs also send an error monitor check-in. One failed static run can therefore create both exception and cron issues.
- The 30-minute Map is per-isolate, in-memory, and keyed by job rather than failure class (`sentry.ts:8–9,43–67`). Restarts/multiple isolates defeat global deduplication. An upstream failure can suppress a later validation bug in the same job. The timestamp advances before delivery succeeds. It is a volume hint, not an incident policy or durable guarantee.
- The `@convex-dev/crons` component schedules each tick; there is no application-level persistent failed-run streak or durable health table in `schema.ts`. A thrown action does not itself establish a catch-up retry policy.

### Recommended policy and starting thresholds

**Medium effort / medium risk:** typed failure classes, bounded retry, and durable per-job health. Keep failed executions failed in Convex; reduce alert noise by classification and incident policy, not by returning fake success.

| Failure / job | Record | Sentry behavior |
|---|---|---|
| Our invariant/validator/programming error; invalid required upstream contract | First occurrence immediately, with field path and type summary | Error exception, stable fingerprint. No 30-minute job-wide suppression hiding a different bug. Repeated identical failures deduplicate durably. |
| Missing key/base URL, 401/403, wrong endpoint 404 | Fail immediately; no automatic HTTP retries | Configuration error immediately; includes deployment/job, never credentials or full request headers. |
| Transient HTTP/network/timeout | Retry within deadline, then record one failed run | A single exhausted run is a structured log/counter, not an error exception. Send truthful static error check-in; thresholds determine cron incident. |
| Hourly routes/stops/stop-times | Retain last good table | `failure_issue_threshold=2`, `recovery_threshold=1`, margin initially 5 min; independently alert stale after ~130 min without an accepted sync. Schema bugs still report immediately. |
| Daily agencies / weekly CTP schedules | Long next retry opportunity | Threshold 1/recovery 1 initially. A single exhausted run can warrant a nonpaging incident because waiting another day/week is costly. Use a bounded delayed retry only if separately designed with overlap/quota controls. |
| 20s vehicles, while clients active | One durable streak per failed run; retry attempts are not separate failures | Start a warning incident after at least 3 consecutive failed runs **and** at least 60s of failure; escalate on no accepted feed for 5 min after startup grace. Recover after 2 healthy runs. No fixed-cadence missed monitor while legitimately disarmed. |
| 5 min trips, while clients active | Same accepted-sync health | Warn after 2 failed runs or ~15 min stale, with activation grace; recover after one accepted run. Tune after measuring user impact. |

These are proposed operating choices, not verified existing settings or universal SLOs. Sentry failure/recovery thresholds control monitor issue creation/resolution and do **not** suppress exception events. Missed and failed check-ins count toward failures. Source: [Sentry threshold semantics](https://sentry.io/changelog/2023-12-20-margins-and-thresholds-for-cron-monitors/).

Retry suggestions: retain a maximum of three attempts; add per-attempt timeout covering headers **and body**, a total elapsed budget, bounded jitter, and capped numeric or HTTP-date Retry-After. For vehicles, start with a total budget below its 20s cadence (e.g. 8–10s); for hourly feeds use a longer measured budget. Do not blindly apply a short vehicle deadline to the large shapes payload. If Retry-After exceeds the remaining budget, stop this run and record next-eligible-at rather than sleeping an unbounded action. Treat DNS/socket failures/timeouts as transient; repeated malformed 200 bodies should produce a contract/upstream-format incident, not a fabricated empty feed.

Concurrency matters: cron actions may overlap or finish out of order. Use per-job run identity/ordering and atomic state transitions so an old failed run cannot overwrite a newer success. A small lease/coalescing mechanism can prevent overlap; it needs ownership/expiry semantics, not a bare boolean. Recovery state changes when data acceptance commits, not when Sentry sends successfully. Keep retry and reporting logic small enough to test independently.

Quota must include retries and both deployments if they share a key. At continuous activity, current nominal cadence costs about 4,682 Tranzy requests/day per deployment: vehicles 4,320 + trips 288 + three hourly endpoints 72 + two daily endpoints 2, before retries. Static jobs are staggered, but realtime requests and retries can still coincide. Whether dev/prod share a key/quota was not inspected. Do not increase steady polling frequency as a recovery strategy. The repo documents 5,000/day and 5/sec; treat the actual provider/account allocation as a value Mihai must confirm.

**Low effort / medium residual risk alternative:** add monitor thresholds and typed exception filtering first, keeping the in-memory throttle as best-effort. This reduces immediate noise but cannot reliably detect sustained realtime outages across isolates.

**High effort / medium-to-high risk alternative:** persistent retry queue, cross-job quota limiter and circuit breaker. Consider only if measured rate limits or outages justify it; it adds state/recovery paths and can defer important schema errors if poorly classified.

## Q4. Sentry hygiene

### Confirmed gaps

- Exception tags currently contain only `job`; environment defaults to production; neither events nor check-ins include release (`sentry.ts:13,50–68,85–97`). BUSU-BACKEND-4/-6 live reads showed no release and no usable Sentry stacktrace, although a string stack existed in extra data.
- All exceptions have generic `Error` type in the observed events. Raw Convex validation messages include row indices and values; grouping can split on varying payload contents. `extra.stack` is not structured `exception.values[].stacktrace.frames` (`sentry.ts:66–67`).
- Terminal-only check-ins use a fresh ID and carry monitor_config each run. There is no in_progress, so configured max_runtime does not measure a started job that hangs. A late terminal may be missed first rather than timed out from a recorded start.
- `send` has no explicit deadline; telemetry is awaited on the sync critical path. HTTP rejections log only status; network errors log the thrown object (`sentry.ts:16–40`). No retry/durable telemetry outbox exists. Malformed DSN is swallowed into a log; missing DSN is silently no-op. In particular, reporting must never mask the original action error or prevent accepted data health from being recorded.

### Recommended design

**Medium effort / low-to-medium risk:**

- Explicit environment names `development` and `production`, plus nonsecret deployment tag identifying `api.dev.busu-cluj.app` or `api.busu-cluj.app`. Validate presence/shape in deployment verification without printing values. Keep local/tests explicitly no-op.
- Stable fingerprints: contract `['sync-contract', endpoint, normalizedFieldPath, errorCode]`; upstream incident `['sync-upstream', provider, job, failureClass]`; stale `['sync-stale', job, reason]`. Do not include row index, raw value, timestamp, message prose or release. Tags: job, endpoint, deployment, provider, failure class, status code; bounded extras: attempts, elapsed time, input/accepted/rejected counts, first/last failure and last accepted time. Avoid attaching raw payloads, credentials or user data. Include environment in fingerprint only if separate dev/prod issues are deliberately desired; environment alert filters work without changing grouping.
- Emit genuine bugs as error, sustained upstream degradation as warning/nonpaging, stale user-serving data according to the freshness policy. Link associated events/check-ins with a shared trace/run context to avoid unrelated investigations. Use native structured stack frames if retaining the hand-rolled client; evaluate a supported Sentry SDK separately for runtime/bundle compatibility. An SDK alone does not solve acceptance semantics, job registration or incident thresholds.
- Add `release: 'busu-backend@<full-deployed-git-sha>'` to exceptions **and** check-ins. Preferred: generate a small build metadata constant in deployment packaging from the exact clean source being bundled, so a deployed function artifact carries its own revision. A build SHA should describe the backend artifact, not the iOS build or container image. The self-hosted Convex container SHA is the engine revision, not our functions revision.
- Alternative release injection: explicitly set a deployment `SENTRY_RELEASE` variable as part of an approved deploy. That is an environment mutation and has a timing/rollback race; already running old code can report the new value. Merely prefixing the local CLI with `SENTRY_RELEASE=$(git rev-parse HEAD) convex deploy` does **not** establish a runtime deployment variable. Whichever method is chosen, test rollback and verify the emitted revision on dev.
- Send in_progress and terminal with the same generated check_in_id for **scheduled static** executions; include config on the first check-in only. Set realistic per-job max runtime from measured executions. [Sentry's check-in protocol](https://develop.sentry.dev/sdk/telemetry/check-ins/) explicitly supports monitor upsert and recommends config only on the first check-in of each execution. Upserting every scheduled run is reasonable if code is the configuration owner; doing it on every lifecycle message is unnecessary.
- A monitor's config belongs to its slug, while health is broken out by environment. If dev/prod share a slug, keep schedule/threshold configuration identical so deployments cannot overwrite each other's policy. For different cadence/thresholds use distinct monitor slugs. Separate alert routing by environment does not require distinct slugs.
- Mark invocation source explicitly. A manual fetch should update data health but should not create/reconfigure or satisfy a scheduled monitor. Choose scheduled wrappers or an explicit validated origin argument; the current empty-args API does not distinguish callers. Manual test exceptions retain `invocation=manual` for alert routing.
- Bound telemetry delivery time and sanitize send errors; log an explicit delivery outcome without DSN/header/body. Keep data sync success separate from telemetry delivery success. If delivery guarantees become necessary, use a bounded durable outbox with expiry/idempotent event IDs; otherwise document best-effort delivery and rely on missing-check-in/external health detection. Do not recursively report Sentry delivery failures into Sentry.
- Keep dev alerts: route contract/config errors and sustained dev stale/missed incidents to a nonpaging development rule; prod stale/missed incidents to the production rule. Rate-limit notifications on incident transitions rather than sending every failed tick. Alert routing should use environment plus failure class/monitor slug. Current project alert rules were not inspected, so their exact conditions/targets remain unverified. Any changes require separate approval.

The hourly static check-ins are inexpensive. Avoid sending a pair every 20s for heartbeat-gated vehicles: it would sit at six check-ins/minute before overlaps/retries, the current documented per-monitor/environment limit, and fixed missed semantics conflict with legitimate idle periods. Use the health checker for realtime. Source: [Sentry JavaScript cron monitoring/rate limits](https://docs.sentry.io/platforms/javascript/guides/node/crons/).

## Q5. Independent freshness backstop

**Yes. Medium effort / medium risk.** Current Sentry wrapper judges promise fulfillment rather than accepted data. `mirrorRows` preserves existing rows on an empty feed (`sync.ts:17–18`) but most actions return success/count zero and check in ok. Shapes explicitly returns success false for empty input (`tranzy/shapes.ts:30–33`), which the wrapper also considers ok (`sentry.ts:108–111`). A separate last-accepted-data clock is necessary.

Recommended persistent job record: job, lastStartedAt, lastFetchOkAt, lastAcceptedAt, lastCompletedAt, outcome/reason, run ID/ordering, input/accepted/rejected counts, consecutive failures/successes, failureSince, nextEligibleAt and active incident identity. Keep it a separate health table so time-only updates do not rewrite all transit rows. For a one-mutation table, acceptance and lastAcceptedAt should commit atomically; unchanged-but-valid data still advances acceptance. For multi-batch jobs, only advance full-job acceptance after every batch and prune succeeds. Optional quality warnings are distinct from hard acceptance failure.

A checker running every minute should:

1. Compare each static job's last accepted snapshot against schedule-derived deadlines and confirm expected registry entries. Bootstrap never-run jobs with a first-slot deadline; do not make an absent health row silently healthy. Hourly initial grace is at most one slot plus margin. Daily/weekly jobs need their own next expected slot, not one universal TTL.
2. For realtime, check only while clients are active, with activation grace and a record of the current activation period. Expected idle disarm is healthy and does not reset the last good feed timestamp. A successful feed from a previous activation should not excuse a newly stuck job.
3. Track both transport freshness and content freshness. Accepted unchanged static data is healthy; accepted unchanged vehicle data with old tracker timestamps can be unhealthy. Measure routed, positioned vehicles that actually pass display eligibility, plus counts of valid/future/stale timestamps. Do not require every tracker to be fresh: old parked vehicles are expected.
4. Persist incident transitions, emit once on entry/escalation and once on recovery; re-evaluate threshold policy independent of exception delivery. Coalesce checker/failure-streak signals into one per-job availability incident where possible, rather than duplicating upstream warning, stale event and notification for the same transition.
5. Have its own scheduled check-in/missed monitor, preferably a native static cron rather than the very registry it audits. A checker in the same deployment cannot run if the deployment is down; an external Sentry missed-check-in or read-only external health probe is still needed. A health endpoint must expose a computed freshness verdict, not merely HTTP 200, and should reveal no secrets/user data.

Existing content warning is useful but incomplete: `tranzy/vehicles.ts:55–65` warns only when **no raw vehicle** is fresh during 03:00–20:00 UTC. One fresh unrouted/no-coordinate vehicle suppresses it even when zero vehicles are displayable. `isFresh` (`vehicles.ts:11–14`) accepts future dates without a lower age bound. Its service window is fixed UTC; decide whether that deliberate service approximation is adequate before changing it to Europe/Bucharest.

Related limitation to include in verification: `queries:liveVehicles` evaluates Date.now only when the query reruns (`queries.ts:5–8,17–24`). A frozen feed produces no vehicle writes, so a subscribed result need not expire just because five minutes passed. A freshness checker alert does not itself clear stale map markers. If map expiry is in scope, make the query depend on an advancing health clock or have clients expire markers locally. Test it explicitly; current stale-filter unit coverage only checks a fresh query execution.

**Low effort / medium residual risk alternative:** track only last successful action per table and emit stale messages. It catches missing executions but continues to trust empty/degraded data unless outcome semantics change too.

**High effort / low shared-failure risk alternative:** external read-only health polling plus an internal ledger/checker. This detects an entirely dead backend independently and can verify registry/data freshness, but needs an approved endpoint and external monitor setup. It supplements internal health rather than replacing it.

## Test evidence collected and proposed validation

Completed locally, without deployment writes:

```text
bun install --frozen-lockfile
412 packages installed; no tracked lockfile changes

cd packages/backend && bun run test
Test Files  2 passed (2)
Tests       5 passed (5)

bun run test convex/researchProbe.test.ts
Test Files  1 passed (1)
Tests       3 passed (3)
```

The throwaway probe confirmed numeric-string route agency ID rejection with no stored route, rejection of an omitted nullable vehicle field, and `syncJob` emitting ok for `{success:false,count:0}`. It used convex-test and a stubbed fetch to `example.invalid`, never deployment/network mutation. The file was removed after execution. The existing tests cover mirror/no-change/deletion, empty/unlabeled vehicles, stale filtering on query execution, shapes mirroring/pruning, and CTP parsing. They do not certify HTTP resilience or telemetry.

Implementation tests to require:

- Table-driven parsers for every field in the endpoint matrix: unknown extra field, missing/null optional, numeric-string IDs/coordinates/enums, invalid required field, blank/boolean/nonfinite/unsafe/fractional number, leading-zero collisions, duplicate keys, future/malformed timestamps, unknown accessibility strings, malformed envelope/JSON. Assert stable structured errors with bounded redacted context.
- Snapshot safety through convex-test: last good table retained on empty/rejected/suspicious partial input; no pruning after skipped invalid static keys; numeric string and number produce the same existing row identity; optional null removal patches correctly; unchanged accepted data advances health without transit-row writes. Both environments' agency data audited before schema tightening.
- Fake HTTP/clock tests: 500/502/503/504/429 then success; exhaustion; socket/DNS/timeout; numeric/date/invalid/huge Retry-After; jitter bounds, deadline/abort through body read; malformed 200 body; 401/403 no retry; no hidden unbounded retry or overlapping vehicle job. No real Tranzy quota consumed.
- Durable health tests: N failure transitions across fresh module instances; original failure retained if telemetry fails; later contract bug not suppressed by an earlier upstream error; out-of-order completion, lease expiry, overlap and recovery; truthful empty/degraded outcomes; skipped idle jobs do not claim accepted data.
- Fake Sentry envelope tests: explicit environment/deployment/release; stable fingerprint across changing row index/value; different failure classes separate; structured stack; in_progress/terminal reuse ID and config only once; manual run cannot start/satisfy a scheduled monitor; missing/malformed DSN or slow/rejected telemetry never hangs accepted sync or masks original exception. Verify a completed run with unchanged data is distinguishable from empty feed.
- Checker tests: never-run bootstrap, missing cron, schedule mismatch, hourly/day/week slots, active/idle/activation grace, frozen/empty/partially fresh/display-ineligible feed, future time, zero clients, checker failure and incident dedup/recovery. If content window changes, test DST/service boundaries.
- Client contract fixtures: iOS PlainRoute/PlainTrip/stop bundle decode still numeric where expected, Android DTO/Room mapping and bounds; existing favorites and indexed joins unchanged. A no-write/frozen-feed subscription or local expiry test must show whether map markers actually disappear.

After the plan and each required write are approved, verify on dev:

1. Deploy an exact revision, reconcile static registrations, read back six expected schedules/targets and explicit runtime config validity (names/booleans only). Keep vehicles/trips heartbeat-gated. Inspect no duplicate component/native jobs.
2. Observe **scheduled** routes/stops/stop-times and their development monitor check-ins over at least two slots. Daily/weekly checks require observing their actual next slot or a separately approved temporary schedule with cleanup; a manual fetch alone does not prove scheduling.
3. Verify release, environment, deployment, job/failure-class tags, field-path fingerprint and actual durations in a captured dev event. Confirm start/end association and max-runtime behavior using a controlled fake integration, never deliberately consuming real Tranzy quota to create failures.
4. With a fake upstream on an isolated test deployment or local harness, show one 500 run produces no debugging error issue, sustained failures create one degradation/freshness incident, a contract bug reports immediately, and recovery resolves the intended incident. Live Sentry probe creation is a write and needs approval; no probe was sent in this research.
5. Show dev no-client idle periods produce no realtime missed/stale noise, reactivation starts a grace period, and registry loss/frozen feed still alerts. Confirm dev delivery reaches the nonpaging rule and production filters exclude it.
6. Read representative mobile payloads and exercise numeric IDs, favorites, route bundles and no-write expiry. Remove temporary fixtures, schedules and monitors only under their approved cleanup scope. Only after acceptance consider approved prod rollout; do not deploy this research automatically.

## Decisions and unresolved evidence for Mihai / plan review

1. Confirm proposed availability targets: hourly two failures/~130 min stale; vehicles warning after >=3 failed runs and >=60s, serious stale after 5 min while active; trips ~15 min. Daily/weekly jobs initially alert on first exhausted scheduled run. Which dev/prod notification targets and escalation levels should those use?
2. Do dev and prod share the same Tranzy key/quota allocation? Names-only inspection cannot answer. Full-time realtime use in both would exceed one shared 5,000/day allocation even before retries.
3. Is numeric agency/route/stop identity intentionally limited to the current operator set? Approve strict normalization now, or reserve a separate end-to-end string-ID migration if nonnumeric IDs are a product requirement. Audit prod agencies before tightening its existing union.
4. Which missing display fields may use fallbacks (long name/headsign), and what count-drop threshold should hold pruning for review? Required identity corruption should preserve the last good snapshot.
5. Should scheduling stay in the runtime component with explicit reconciliation or move static jobs to native crons? Is sync-shapes currently intentionally stopped in dev as part of its separate investigation? The blanket registration command includes it.
6. Historical origin of the October 20 check-in remains unproved. It is off the current cron slot, and the Sentry tool's original-status row disagreed with the supplied description. Retained Convex logs cannot settle caller or historical cron deletion. This uncertainty does not block the missing-static-registration fix.
7. Current dev DSN/environment **values and ingestion**, exact deployed source revisions, project alert rules/targets, full live Tranzy payloads and prod agency contents were not verified. Complete those as explicit read-only/approved verification steps; do not infer them from variable presence or local source alone.

No implementation or deployment approval is implied by this report.

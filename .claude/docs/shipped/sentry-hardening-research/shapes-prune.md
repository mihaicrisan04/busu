# Nightly `sync-shapes`: research report

> Investigated 2026-10-26, approximately 16:15–16:34 UTC. Checkout `e00676ec1ac43d1c6fa2e7f2dee6ae43b6a1b86b`. Investigation only; no application changes, deployments, mutations, imports, or environment changes were made against DEV or PROD. Local experiments are untracked.

## 1. Root cause and confidence

**High confidence: `pruneShapes` exhausts the query/mutation system-time budget while discovering shape IDs. Its repeated open-ended index seeks are expensive on the pinned SQLite persistence implementation. Reducing the delete cap to 500 does not bound this work.**

Evidence:

- [BUSU-BACKEND-3](https://mihais-org-c0.sentry.io/issues/BUSU-BACKEND-3): four production occurrences, first `2026-10-23T03:37:35.898Z`, latest `2026-10-26T03:37:35.323Z`; `extra.stack` contains `tranzy/shapes.ts:60:8` → `sentry.ts:109:6`. Line 60 calls **prune**, after all update batches have returned (`packages/backend/convex/tranzy/shapes.ts:44–64`).
- PROD's deployed source contains `var _ = 500` and the same restart-from-null prune loop: `.research/sync-shapes/prod-shapes.js:18,47–57`. The smaller batch fix is present.
- A **read-only DEV replay** of that discovery loop, stopping at the first shape absent from PROD's trip references, failed after **16,077 ms** with exactly `SystemTimeoutError: Your request timed out performing too many system operations.` It contained no delete/write calls. See `dev-walk-probe.json:1` and `read-deployment.mjs:74–81` in this directory. This establishes that discovery alone can fail; it does not establish the exact syscall breakdown of the historical PROD mutation.
- PROD census succeeded by splitting discovery into four-ID readonly queries. Early slices returning **four documents** took roughly **3.6–3.9 s** each; the first slice took 12.0 s (`prod-distinct-progress.jsonl:1–9`). A logged example returned 808 logical read bytes/four documents in 3.877 s, with zero writes (request `ca14c105b27a9d6b`, `prod-probe-logs.jsonl`).
- In upstream source at the repo's pinned backend SHA, SQLite ignores `_size_hint`, executes SQL without `LIMIT`, and materializes the entire requested interval before returning its stream. The layer above then consumes only `max_results`. [SQLite source, lines 127–222 and 575–590](https://github.com/get-convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/sqlite/src/lib.rs#L127); [index reader, lines 85–103](https://github.com/get-convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/indexing/src/index_reader.rs#L85).

The precise historical PROD pause breakdown, failed prune iteration, and active container overrides remain unverified. CLI function-log history had only about 1,000 recent executions and no nightly shapes executions. `/version` returns `unknown` on both instances, so HTTP does not independently identify the running image SHA.

## 2. Q1–Q2: error semantics and deployment

### What the error means

It is a **time budget**, independent of the query/range count limit: **15 cumulative seconds** by default (`DATABASE_UDF_SYSTEM_TIMEOUT_SECONDS`), versus a separate one-second user-code default (`DATABASE_UDF_USER_TIMEOUT_SECONDS`). Database syscalls, initialization/module loading and concurrency-permit reacquisition count; one slow operation can exhaust it. See [timeout.rs:46–63,119–143](https://github.com/get-convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/isolate/src/timeout.rs#L46), [knobs.rs:906–919](https://github.com/get-convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/common/src/knobs.rs#L906), and [UDF syscall accounting:1157–1194](https://github.com/get-convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/isolate/src/environment/udf/mod.rs#L1157).

`packages/backend/selfhost/convex-prod.yml:3,11–18` pins that SHA and sets `ACTIONS_USER_TIMEOUT_SECS=900`, but **does not override the database timeout**. That action variable is unused in the pinned source; actual knobs are `V8_ACTION_USER_TIMEOUT_SECS` (default 1,800), `NODE_ACTION_USER_TIMEOUT_SECS` (600), and `V8_ACTION_SYSTEM_TIMEOUT_SECONDS` (300), at `crates/common/src/knobs.rs:190–207,978–981`. Action settings cannot enlarge mutation budgets. The ~16 s DEV failure agrees with the defaults; container overrides remain unchecked.

### Was `4c0e699` deployed?

**Its functional change is deployed now.** The authenticated read-only `/api/get_config` response shows the 500 cap and matching algorithm. `lastPushEvent` reports **2026-10-25 15:59:56.469 UTC** (`prod-last-push.json:2`; readable summary in `census-summary.json`). Therefore the October 26 failure happened after the latest deployment, with the smaller cap currently present.

This proves deployed code equivalence, not a Git SHA: deployments contain no release/commit identifier. It does **not** prove which source was running on October 24 or 25. The paginated audit endpoint returned no retained matching events; no mutation was run to distinguish implementations. Add a build SHA to future job logs/Sentry metadata and a read-only deployment-info query.

## 3. Q3: hypotheses and production census

Read-only snapshots, cross-checked against table-size queries; shape rows were read through bounded per-ID ranges. They are not a single cross-table transactional snapshot.

| Metric | PROD | DEV |
|---|---:|---:|
| Shape points | 122,232 | 118,137 |
| Distinct stored shape IDs | 326 | Not enumerated |
| Trip rows / distinct referenced shape IDs | 320 / 320 | 320 / not enumerated |
| Routes / stops | 170 / 915 | 169 / 915 |

PROD has **120,184 points across the 320 trip-referenced shapes**, plus **2,048 points across six unreferenced shapes**:

| Shape ID | Points |
|---|---:|
| `129_0` / `129_1` | 189 / 262 |
| `160_0` / `160_1` | 482 / 526 |
| `85_0` / `85_1` | 277 / 312 |

There are no duplicate `(shapeId, shapePtSequence)` keys. Largest stored shape: `190_1`, **1,284 points**. All trip shape references resolve. Evidence: `census-summary.json`, `prod-distinct-ids.json`, `prod-shapes.json`, `prod-trips.json`.

- **(a) Rewalking kept IDs — confirmed.** `lastShapeId` resets to null on every call; only `deleted`, not scanned IDs or elapsed work, controls the loop (`packages/backend/convex/shapes.ts:54–75`). An all-kept table must still walk every shape. In a local instrumented 320-kept/one-orphan case, consecutive 500-delete calls each made **321 discovery reads**, both starting at the beginning (`packages/backend/convex/sync.research.test.ts:20–32`). The first trip-unreferenced PROD shape is the **37th** sorted ID. Even computing distinct IDs once in one mutation would retain the wide-scan failure.
- **SQLite range materialization — strongly supported primary mechanism.** Each `.first()` requests a suffix containing many point documents. Ignoring caches/history, a full distinct walk over this snapshot describes approximately **19.34 million live document materializations**; reaching the first trip-unreferenced ID describes ~4.31 million. These are an algorithmic model, not measured SQLite row counters.
- **(b) Tombstones/MVCC — possible amplifier, unnecessary for reproduction.** The SQL groups historical index versions before excluding deleted entries. Defaults retain index history for four minutes and document history for 14 days (`crates/common/src/knobs.rs:636–653`). Retention backlog and physical row counts were not inspected. A zero-delete discovery replay already fails, so “recently deleted tombstones alone” does not explain the defect. A multi-day backlog would need separate evidence.
- **(c) Empty or massively changed feed — not established.** A literally empty feed returns before both update and prune (`tranzy/shapes.ts:30–33`), so it cannot produce this stack. A nonempty truncated feed is dangerous, but does not need to be invoked to explain this timeout. **Unreferenced by trips is not the same as absent from today's shapes feed.**

**Current Tranzy feed comparison: blocked on credentials; the private secret card timed out without input.** An unauthenticated GET to `https://api.tranzy.ai/v1/opendata/shapes` returned HTTP 403. No env values or keys were read. Consequently, 320 shapes / 120,184 points must not be reported as the current Tranzy feed count. Nor can today's response establish what Tranzy returned at 03:37 on earlier dates; future runs should retain sanitized counts and hashes.

## 4. Q4: `updateShapes` cost

`updateShapes` reads an **equality-bounded shape range**, then diffs by sequence and writes only changes (`packages/backend/convex/shapes.ts:19–38`; `sync.ts:20–40`). Unlike prune, it does not repeatedly scan the whole suffix. The action batches complete shapes at a nominal 2,000 points, allowing an overshoot by one shape (`tranzy/shapes.ts:6–7,53–57`).

A readonly approximation of the unchanged mirror over PROD's 320 referenced shapes / 120,184 points, grouped in sorted-ID order, completed:

| Measurement | Result |
|---|---:|
| Batches / largest batch | 54 / 2,854 points |
| Total wall time, sequential requests | 20.583 s |
| Median / p95 / slowest batch | 371.5 / 487 / 656 ms |

Evidence: `prod-mirror-read-probe.json`, `prod-mirror-read-summary.txt`; probe source at `read-deployment.mjs:83–100`. It runs the same bounded reads and simplified no-change bookkeeping; it **does not run `updateShapes`, perform writes, use the actual feed order, or benchmark transaction commits**. Individual transactions are far below 15 s in this sample; total action time is a separate budget. This is consistent with the nightly action reaching prune after its update phase.

Changed-feed/cold-seed cost remains unmeasured. A batch can require thousands of inserts/patches/deletes; a severely shortened shape can delete its entire previous tail. There is no hard per-shape cap, byte cap, or durable update checkpoint. At today's maximum shape size the theoretical incoming batch bound is 3,283 points, but existing-row size and future feed growth are independent. Full-churn and oversized-shape behavior need approved DEV load testing.

## 5. Q5: recommended design and alternatives

**Recommend a durable sync-run state machine, a shape catalog, and bounded per-shape work first. Treat compact per-shape storage as the preferred follow-up or combined migration if a larger change is acceptable.**

### Required behavior — effort M–L; risk medium (migration/concurrency)

1. **Fetch and validate before editing active geometry.** Persist a run ID, input hash, point/shape counts, per-shape counts/hashes and expected batches. Check schema, finite/ranged coordinates, sequence uniqueness/order, response status and trip-shape coverage. Empty/malformed/suspicious snapshots are quarantined and reported as degraded/error, with no promotion or pruning. Validate the complete snapshot before any tail deletion.
2. **Stage a generation.** Keep the last accepted generation available to readers while applying a candidate. With point storage, use a generation+shape+sequence index; with compact storage, stage shape documents/chunks. Reuse unchanged immutable content by hash where practical. Publish only when all expected shapes/counts/hashes are complete, using an atomic active-generation/manifest switch. Garbage collection runs afterwards and never targets the active or retained rollback generation.
3. **Maintain one catalog entry per shape**, containing generation/content reference, point count/hash and lifecycle state. Bootstrap it once in bounded migration steps; the existing wide distinct walk must not be moved wholesale into a single “list distinct IDs” query. Compute and persist orphan work from the small catalog versus the accepted run's IDs, once per run. Never infer feed membership solely from trip references.
4. **Delete one known orphan at a time**, initially 50–100 points per transaction, under `eq(shapeId)` (and generation). Resume that same shape until empty, then advance the durable work cursor. Budget catalog items inspected as well as points deleted. On this SQLite version `.take(100)` alone is not a physical range bound: reject/quarantine oversized shapes or use sequence/chunk-bounded ranges for them. Do not delete a shape revived/referenced by a newer accepted generation.
5. **Advance state, counters and `ctx.scheduler.runAfter(0, nextStep)` in the same mutation.** Each transaction either commits progress plus its continuation or commits neither. Fence workers with run ID + expected step/version; duplicate or obsolete continuations become no-ops. Serialize publication and prevent overlapping runs from pruning each other's data. Add a watchdog that resumes stale work and escalates deterministic failures; scheduler chaining by itself does not repair a mutation that always times out. Fetch actions require explicit retry/resume handling. [Convex scheduling guarantees](https://docs.convex.dev/scheduling/scheduled-functions#error-handling).
6. **Report the actual run outcome.** Include deployment SHA, run/generation, phase, batch, point/shape counts, deletions and progress timestamps in structured logs/Sentry. Emit `ok` only after publication and required completion criteria; a producer merely scheduling work is not a completed sync. The current wrapper reports `ok` for `{success:false}` because it only checks whether the handler throws (`sentry.ts:109–111`). Use stable check-in IDs/outbox delivery so retries do not invent extra successful runs.

**Completeness limitation:** a valid HTTP-200 array cannot prove that Tranzy sent every shape or every tail point. Ratios and trip coverage are useful anomaly checks, not proof. For strong protection, hold any unexplained disappearance/shrink for a trusted complete feed signal or operator confirmation. Repeated identical responses reduce transient risk but cannot prove completeness. Thresholds, confirmation policy and stale-data tolerance are product/operations decisions for Mihai.

### Options

| Option | Effort / risk | Assessment |
|---|---|---|
| Persist a seek cursor and cap both scans and deletes | S / low code risk, residual performance risk | Emergency containment only. Avoids restarting, but even one broad SQLite suffix read can become too expensive. Cursor must not skip the unfinished orphan. |
| Catalog + durable per-shape deletion + validated staged publication | M–L / medium | Recommended scoped repair; preserves point-query contract and fixes work bounds, resumption and destructive-feed handling. Catalog alone does not make pre-validation in-place updates safe. |
| One compact document per shape, catalog/manifest + generation switch | M–L / medium migration/API risk | Preferred storage end state: ~326 documents instead of 122,232; geometry replacement and orphan deletion become shape-level operations. Use lossless tuples or versioned binary encoding; cap document size and split oversized shapes into bounded chunks. Current largest shape is only ~41 KB at 32 bytes/point, before metadata. |
| Scheduler chain without changing the scan | S / high residual risk | Rejected as a sufficient fix: it just schedules the same failing mutation repeatedly. |
| Smaller delete cap, `Promise.all` deletes, or a higher timeout | XS–S / high residual risk | Rejected as the design. None bounds ID-discovery cost. Raising `DATABASE_UDF_SYSTEM_TIMEOUT_SECONDS` is an operational mitigation requiring approval and load evidence. |
| Upgrade/fix upstream SQLite or migrate persistence to Postgres | L / high operational risk | Can address physical scan cost, but does not solve feed completeness, atomic publication or resumption. Validate a specific fixed image; do not assume latest is fixed. |

**Client implications of compact storage:** `queries:routeBundle` reads all ordered point docs for each trip (`queries.ts:316–329`), exposed through `actions:getRouteBundle` (`actions.ts:15–19,37–44`). iOS and Android require `_id`, `shapeId`, lat/lon and sequence; optional distance is decoded too (`apps/ios/Sources/Models/RouteBundle.swift:51–57`; `apps/android/app/src/main/kotlin/com/mihaicrisan/busucluj/data/convex/dto/RouteBundle.kt:57–63`). Decode compact geometry server-side and preserve this DTO, including deterministic point ID strings, to avoid forcing a mobile rollout; update `Doc<"shapes">[]` server annotations accordingly. Preserve `includeShapes:false`. Both clients cache geometry for 30 days (`apps/ios/Sources/Services/SyncManager.swift:98–115`; Android `data/local/CacheTtl.kt:9,22–23`), so storage repair alone will not immediately refresh old client geometry; content-version cache invalidation is a separate compatible API/client follow-up. Convex documents cap at 1 MiB and arrays at 8,192 elements, so “one arbitrary shape array forever” needs an oversize path. [Convex limits](https://docs.convex.dev/production/state/limits#documents).

## 6. Q6: tests, approved-later load check, and open questions

### Executed locally

Baseline: `cd packages/backend && bun run test` → **2 files, 5 tests passed**. With the throwaway `convex/sync.research.test.ts` → **3 files, 9 tests passed** (`tests-research.txt`). The additional tests demonstrate:

- 1,201 orphan points drain as 500 + 500 + 201 with kept data intact.
- A 500-delete cap still permits 321 discovery reads and repeats them next call.
- A nonempty truncated feed deletes a shape tail and another shape: four stored points become one.
- An empty feed preserves data and returns `success:false` without throwing.

These establish functional behavior, not SQLite performance: `convex-test` does not reproduce persistence materialization or real system-time exhaustion.

### Implementation test plan

- Catalog discovery is bounded and performed once; zero-orphan runs, 320 kept IDs, multiple orphans, oversized orphan, exact-boundary batches, nonunique/corrupt rows, and an unfinished orphan all terminate without repeated prefix walks.
- Replay a batch/continuation; crash before commit, after commit and before action response; retry fetch and resume a stale run. Assert exact counters, one active generation and no lost continuation. Inject a deterministic failure and verify watchdog escalation rather than an infinite retry chain.
- Overlap two runs and invoke an obsolete worker after a new publication; it cannot alter current geometry or prune revived shapes. Reject publication if any staged shape/chunk is missing.
- Empty, wrong-agency, malformed, duplicate-sequence, nonfinite-coordinate, whole-feed truncation and single-shape tail truncation retain last-good active geometry and report a degraded outcome. Cover legitimate shrink confirmation separately.
- Round-trip compact encoding without precision/order loss; old iOS/Android DTO decoding, stable point IDs, distance/null handling, both directions, `includeShapes:false`, missing geometry and size/chunk boundaries.

### DEV load experiment — not performed; requires separate approval

Use the captured 122,232-point/326-shape fixture plus synthetic 2×/5× datasets. Prefer an isolated DEV test table/component; seeding the live `shapes` table would disrupt shared DEV clients/crons. Pin the backend image and retain baseline fixture/cleanup ownership.

After a reviewed harness exists, the proposed entry point is:

```sh
cd packages/backend
./selfhost/env.sh dev bunx convex run research/shapesLoad:run \
  '{"fixture":"prod-2026-10-26","scale":1,"scenario":"unchanged"}'
```

`research/shapesLoad:run` **does not exist yet**; this is the exact proposed write-bearing action to approve after implementation, not a runnable instruction for today. Separate reviewed deploy/fixture setup and cleanup commands also need approval. Repeat unchanged, cold seed, all coordinates changed, 2,048 orphan points, 90% orphaned, one oversized shape, replay/interruption and overlapping-run scenarios. Instrument actual mutation execution/system time, logical/physical reads where available, peak memory, OCC retries, commit latency and client query latency. Start serially on the shared VPS. Proposed acceptance: every work transaction below 3 s p95 and 5 s maximum at target scale, bounded memory/work, correct final hashes, successful interruption recovery, and no active-generation loss for rejected feeds. Inspect cold-cache and retention-heavy runs; approve their staging separately.

### Open questions for Mihai

1. Supply a Tranzy key through a new private secret card, or provide a sanitized current shapes response, to finish the exact feed-vs-PROD comparison. `python3 .research/sync-shapes/compare-feed.py <sanitized-feed.json>` computes the missing comparison without any deployment writes. Historical 03:37 responses remain unavailable.
2. Should any disappearance/shrink require confirmation, or should specified thresholds plus repeated snapshots permit automatic publication? How long may last-good geometry remain active?
3. Choose catalog/point storage first, or combine this work with compact per-shape storage and staged publication. Retain one rollback generation or more?
4. Approve a later read-only container inspection for the actual image and timeout overrides, plus `SystemTimeout: pause breakdown` host logs. CLI logs cannot supply that host-level diagnostic.
5. Approve an isolated DEV load harness and its explicit deploy/seed/run/cleanup scope after the implementation plan is reviewed.

**Workspace audit:** tracked files are unchanged. Only `.research/sync-shapes/` and the throwaway research test were added. No commits, pushes, PRs, or main-checkout edits. Readonly inline queries use Convex's test-query API; no application data was mutated or query code deployed. The backend internally uploads transient query bundles as part of that API.

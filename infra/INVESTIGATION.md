# Convex database, memory and recovery investigation

> **Status:** in-review; recommendations only · **Updated:** 2026-10-28
>
> The original investigation was read-only. Later approved incident actions paused dev, restarted prod once, and re-armed its two failed realtime polling definitions; see the recovery runbook. No configuration/image/data migration, PR, push or commit occurred. Mihai selected **one hour of internal document history for dev** (`DOCUMENT_RETENTION_DELAY=3600`) and **24 hours for prod** (`DOCUMENT_RETENTION_DELAY=86400`) on 2026-10-28. Each policy is deployment-wide, including system tables. Dev stays on the VPS initially; relocation is a fallback if measured capacity remains inadequate. Completed-job retention and further prod recovery operations still require approval. The one-hour benchmark uses a prod-data model, not a measured dev dataset.

Findings below describe the investigated checkout `bdb978ac`; local implementation is now in progress. See [the recovery runbook](convex/RECOVERY.md) for prepared configuration changes and current rollout gates. The later authorized dev pause and prod incident restart are recorded in the recovery runbook; no remote configuration/data migration has been applied.

## Decision

**The vehicle-history theory is substantially correct, but history is not retained forever.** The pinned binary defaults to **14 days of document history**, versus **four minutes of index history**. The stock upstream Compose file already overrides document history to **two days**; Busu's custom Compose omitted that override. Cleanup is running close to its configured boundary.

**A SQLite implementation bug amplifies that history into multi-GB memory and the long restart.** Startup asks for the newest document timestamp twice. Both calls request one result, but SQLite eagerly deserializes **all 2,590,628 revisions** before yielding the first result. The actual final system-index loading stage takes about **0.14 seconds** in the VPS log. An image upgrade alone does not fix this: the newest published release still has the eager scan.

Selected order: keep dev on the VPS, rehearse and compact dev first with one-hour document retention, then schedule one prod cutover with 24-hour document retention. Measure combined capacity after recovery; move dev to mihais-box only if headroom remains inadequate. If the initial capacity check cannot support a safe dev restore without endangering prod, pause that rollout and bring the relocation fallback back for approval. Keep the backend commit unchanged for that recovery. Pursue the small upstream `max_ts` fix separately. Do not enable unattended restarts or prod image auto-deploy before recovery.

## Evidence and boundaries

- Checkout: `bdb978ac09ce325d85551f9c517abeb8d6b168d9`, branch `investigate/convex-db-bloat`.
- Main census: local read-only SQLite connection to a fresh extraction of `~/Backups/mihais-vps/busu-convex-prod/sqlite-20261027T1406.tar.zst`; snapshot watermark **2026-10-27 14:06:42.598706 UTC**.
- Current-data comparison: `export-20261027T1408.zip`, **5,133,069 bytes compressed**, **21,065,668 bytes of uncompressed document JSONL**. “5 MB of data” is a compressed export, not the expected SQLite size. Export and SQLite snapshots differ by approximately two minutes.
- VPS: bounded SSH reads of `free`, `df`, `docker stats --no-stream`, selected non-secret `docker inspect` fields, environment **names only**, `/proc/<backend-pid>/status`, volume sizes and bounded startup logs. No SQLite queries, exports, filesystem scans or experiments on the VPS.
- Local runtime replay: the **same backend commit**, pulled from the renamed registry, two-CPU Docker quota, one container at a time, 9 GiB memory/no additional swap, `--network none`, no published ports, fake instance secret, and **all stored environment-variable documents removed** from disposable copies. Only module storage copied; original credential files were never read or mounted. No production keys or upstream requests. Three successful `/version` probes; all test containers removed.
- Runtime candidates use synthetic retention-compacted copies, not an official export/import restore. They establish startup/memory effects; they do **not** certify production restore, jobs, clients or steady-state memory.

Units: exact byte columns are bytes; MB/GB are decimal unless marked MiB/GiB. Counts and byte totals below are from the backup unless explicitly labelled live VPS.

## 1. Where the database goes

### Physical SQLite allocation

`page_size=4096`, `page_count=380710`, `freelist_count=0`, `auto_vacuum=0`, `journal_mode=delete`.

| SQLite object | Allocated bytes | Share |
|---|---:|---:|
| `documents` | 1,037,144,064 | 66.51% |
| `sqlite_autoindex_documents_1` — PK `(ts, table_id, id)` | 152,059,904 | 9.75% |
| `documents_by_table_and_id` — `(table_id, id, ts)` | 148,135,936 | 9.50% |
| `indexes` — Convex logical index entries | 134,832,128 | 8.65% |
| `sqlite_autoindex_indexes_1` — PK `(index_id, key, ts)` | 87,126,016 | 5.59% |
| `persistence_globals` + its PK | 81,920 | 0.005% |
| SQLite schema | 4,096 | 0.0003% |
| **Total** | **1,559,384,064** | **100%** |

There are **833,142,866 bytes of document JSON**, versus **46,209,298 bytes in current non-deleted versions**, including system tables. The rest is historical values, row metadata, B-trees and partially filled pages. Zero free pages does not mean perfect packing: local `VACUUM INTO` produced **1,464,082,432 bytes**, saving only **95,301,632 bytes / 6.11%** while retaining every revision. It cannot solve retention or startup memory.

### Convex table census

“Extra revisions” = all stored rows minus current non-deleted documents; includes old versions and tombstones, not just updates to surviving IDs. JSON bytes are logical payload, not physical allocation. All logical tables share the physical `documents` B-tree, so assigning its pages precisely to individual Convex tables would be misleading.

| Convex table | Current documents | Stored revisions | Extra revisions | All JSON MB | Current JSON MB |
|---|---:|---:|---:|---:|---:|
| `vehicles` | 416 | 2,252,107 | 2,251,691 | 748.506 | 0.137 |
| `crons/_scheduled_jobs` | 36,249 | 96,191 | 59,942 | 41.504 | 15.298 |
| `shapes` | 122,232 | 151,995 | 29,763 | 24.484 | 19.765 |
| `crons/crons` | 8 | 19,038 | 19,030 | 5.605 | 0.002 |
| `crons/_scheduled_job_args` | 36,249 | 40,401 | 4,152 | 5.056 | 4.782 |
| `_session_requests` | 11,862 | 11,862 | 0 | 5.040 | 5.040 |
| `clientActivity` | 1 | 11,863 | 11,862 | 1.257 | 0.0001 |
| `schedules` | 256 | 751 | 495 | 0.639 | 0.213 |
| `stopTimes` | 4,241 | 4,470 | 229 | 0.559 | 0.539 |
| `stops` | 915 | 920 | 5 | 0.172 | 0.172 |
| `_modules` | 58 | 122 | 64 | 0.074 | 0.037 |
| `trips` | 320 | 339 | 19 | 0.064 | 0.062 |
| `_index` | 179 | 179 | 0 | 0.049 | 0.049 |
| `routes` | 170 | 176 | 6 | 0.044 | 0.044 |
| `_deployment_audit_log` | 14 | 14 | 0 | 0.024 | 0.024 |
| Other nonempty tables combined | 153 | 200 | 47 | 0.063 | 0.044 |
| **Total** | **213,323** | **2,590,628** | **2,377,305** | **833.143** | **46.209** |

Other user tables: `agencies` **6 current / 6 revisions**; `waitlist` **6 / 6**; `favorites` and `userPreferences` **0 / 0**. The six waitlist rows must survive recovery. Do not use older migration notes saying only three exist.

Vehicles account for **89.84% of all stored JSON**. Their current data is just **137,316 bytes**. Shapes dominate *current user data* and indexes, not historical JSON.

### Logical indexes

**823,068 persisted index rows**, including **172 tombstones**, and **37,168,888 key bytes**. These occupy the shared physical `indexes` objects above; key bytes exclude document IDs, timestamps, row headers and SQLite index overhead.

| Logical index/table | Rows | Key bytes |
|---|---:|---:|
| `shapes.by_shape_id` | 122,232 | 6,043,146 |
| `shapes.by_id` | 122,232 | 4,155,888 |
| `shapes.by_creation_time` | 122,232 | 5,255,976 |
| `shapes.by_shape_sequence` | 122,232 | 7,143,234 |
| `crons/_scheduled_jobs` — 5 indexes combined | 181,539 | 7,924,943 |
| `crons/_scheduled_job_args` — 2 indexes | 72,498 | 2,791,173 |
| `_session_requests` — 3 indexes | 35,586 | 1,801,772 |
| `stopTimes` — 5 indexes | 21,205 | 1,004,020 |
| `vehicles` — 5 indexes | 14,828 | 666,867 |
| Remaining indexes | 8,484 | 381,869 |

Vehicle index rows are orders of magnitude fewer than vehicle document revisions. Index retention already works on the short window. Shrinking it is not the main fix. Application index declarations: `packages/backend/convex/schema.ts:7`, `:52`, `:74`.

### Recent revision growth

UTC days; final day is partial. Initial current versions can predate the retention window and remain valid indefinitely. High vehicle churn in this backup begins on October 22, so it has not yet accumulated fourteen full high-traffic days.

| UTC date | Vehicle revisions | Vehicle JSON MB | Scheduler-job revisions | Cron-registry revisions | Heartbeat revisions |
|---|---:|---:|---:|---:|---:|
| 2026-10-22 | 292,726 | — | 11,028 | — | 597 |
| 2026-10-23 | 538,931 | 179.721 | 18,173 | 3,685 | 3,277 |
| 2026-10-24 | 345,423 | 114.050 | 18,010 | 3,670 | 2,734 |
| 2026-10-25 | 347,307 | 114.731 | 18,394 | 3,718 | 2,609 |
| 2026-10-26 | 446,588 | 148.789 | 15,757 | 3,187 | 1,704 |
| 2026-10-27 through 14:06 | 280,717 | — | 9,425 | — | 941 |

October 23–26 average: **419,562 vehicle revisions/day**, **139.3 MB/day of vehicle JSON**. Physical growth is workload/packing dependent; roughly **0.25–0.30 GB/day** at this mix is an estimate, not a measured live growth slope. Fourteen days at this traffic would mean roughly **5.9 million vehicle versions**; waiting for default retention to stabilize is not a capacity plan.

Other growth: shapes gained **22,514 revisions on October 14**, **6,646 on October 15**, **1,516 on October 17**, **592 tombstones on October 23**, and **1,704 revisions on October 24**. They are not rewritten every polling tick. Trips/stops/routes are comparatively static. Schedules rewrite on the weekly scrape, including `syncedAt` (`convex/schedules.ts:12`, `:27`).

## 2. Retention and reclamation

At backend `155deb4b`, these are process environment knobs, in **seconds**, not Convex app environment variables:

| Setting | Binary default | Busu effective | Meaning |
|---|---:|---:|---|
| `DOCUMENT_RETENTION_DELAY` | 1,209,600 / 14 days | 14 days | Historical document log retention |
| `INDEX_RETENTION_DELAY` | 240 / 4 minutes | 4 minutes | Index snapshot window |
| `SCHEDULED_JOB_RETENTION` | 604,800 / 7 days | 7 days | Completed/failed/canceled jobs before logical GC |
| `MAX_SESSION_CLEANUP_DURATION_HOURS` | 336 / 14 days | default | Session-request cleanup policy; preserve protocol idempotency |

Verified from container environment **names**: neither backend overrides these. See pinned [knobs.rs:536](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/common/src/knobs.rs#L536), [retention knobs:636](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/common/src/knobs.rs#L636), and [upstream Compose:32](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/self-hosted/docker/docker-compose.yml#L32). The two-day Compose override existed even at the pinned commit. Busu's omission is at `infra/convex/docker-compose.yml:12`.

Backup watermarks:

| Watermark | UTC |
|---|---|
| Max repeatable snapshot | Oct 27 14:06:42.599 |
| Document minimum snapshot | Oct 13 14:06:27.597 |
| Document cleanup confirmed | Oct 13 14:00:42.607 |
| Index minimum snapshot | Oct 27 14:02:27.597 |
| Index cleanup confirmed | Oct 27 13:57:37.595 |

Document cleanup is about **5m45s behind its boundary**, index cleanup about **4m50s**. This is evidence of functioning retention, not an indefinitely stuck collector. Latest unchanged documents can be older than fourteen days. Deletion history can also extend beyond that age because a prior version is retained until its superseding revision ages out.

There is no per-`vehicles` retention option in the inspected implementation. The document knob affects the whole deployment. It removes historical versions, **not current business documents**; it does not create an app-visible history feature. It can break old streaming-export/backfill cursors and other consumers requiring historical snapshots. Keep index retention at 240 seconds initially; do not set document retention to zero or below the index window. [Boundary coupling and deletion logic](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/database/src/retention.rs#L491).

**Safe pruning uses the native retention worker.** It preserves needed predecessor versions and removes obsolete rows/tombstones in batches. A raw `DELETE WHERE ts < cutoff` would destroy still-current documents and index references. No manual SQL deletion recipe from this investigation belongs on a live deployment.

### Local compaction models and runtime tests

Models preserve all in-window revisions, each needed last non-deleted predecessor below the boundary, all existing index rows and globals. **Zero dangling positive index references** in each model. Globals were retained for modelling, not advanced as a supported migration. Environment docs were stripped only in runtime copies. These are disposable analysis fixtures, never candidate deployment artifacts.

| Local model | SQLite bytes | Revisions | Start to `/version` | Cgroup peak memory |
|---|---:|---:|---:|---:|
| Full history, vacuumed | 1,464,082,432 | 2,590,628 | 37.910 s | 7,003,283,456 B / 6.52 GiB |
| 48-hour history | 712,880,128 | 1,103,250 | Not run | Not measured |
| 24-hour history | 511,590,400 | 718,111 | 7.506 s | 1,780,191,232 B / 1.66 GiB |
| One-hour history | 266,063,872 | 248,174 | 2.079 s | 540,745,728 B / 516 MiB |

Cgroup peaks include file cache and other charged memory; these are not process RSS figures. Immediate charged memory at readiness was respectively **5.65 GB**, **1.52 GB**, **475 MB**, not a steady-state load test. Single runs, ARM Mac Docker, warm host caches, two-CPU quota, no clients/upstream traffic; no claim of VPS-equivalent performance. Scheduled workers may mutate the disposable DB after startup, so model sizes above were measured **before** boot.

A current-app-documents-only packing model is **152,993,792 bytes**, **128,571 documents**, **519,835 index entries**. It excludes most system state and is a **size floor**, not a tested restore. A fresh deployment should therefore be budgeted around **0.15–0.25 GB initially**, not 5 MB. With 24-hour retention and current traffic, expect roughly **0.4–0.6 GB** after history and system records accumulate; a one-hour policy models around **0.25–0.30 GB** with existing seven-day scheduler retention. Lowering completed-job retention can reduce those further; that reduction was not modelled.

### Reclaim choices

1. **Preferred: fresh deployment + export/import**, after a dev rehearsal. Avoids loading and pruning the old history and naturally discards historical system state. Requires restoring code, protected app configuration, instance identity and crons separately. Keep the old volume intact for rollback. Importing back into the *same bloated volume* is not compaction.
2. **Alternative: native retention, then offline `VACUUM`**. Requires restarting with the knob, waiting for cleanup watermarks to catch up, then another maintenance stop for SQLite compaction. The first restart still loads old history; native expired-log scans also eagerly materialize ranges. This is poorly suited to the currently full-swap VPS. Rehearse on dev/a copy with sufficient memory first; avoid raising delete parallelism on this box.
3. VACUUM alone: only 6.11% measured saving, same revision count/startup allocation. Low benefit.

Offline VACUUM needs exclusive access and disk headroom; SQLite documents up to twice the database size in extra free space. With rollback journaling, do not copy only the main file while it is being written: use the SQLite backup API or a stopped-volume backup. [SQLite VACUUM](https://www.sqlite.org/lang_vacuum.html).

## 3. Why cold start takes 15 minutes

The bounded VPS log corrects the timing labels:

| Event, 2026-10-28 UTC | Time |
|---|---|
| Container start | 01:01:23.368 |
| Connected to SQLite | 01:01:23.872 |
| `Bootstrapping indexes` | **01:08:24.278** |
| `Bootstrapping table metadata` | 01:08:24.319 |
| Retention workers/subscriptions start | 01:15:50.132 |
| Final `Loading 19 tables with 48 indexes` | 01:15:50.149 |
| `Loaded indexes into memory` | 01:15:50.285 |

Thus approximately **14m27s from container start**, split into two seven-minute pauses. It was not fourteen minutes solely building the final indexes.

Source chain:

- [`Database::load`, database.rs:1036](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/database/src/database.rs#L1036) calls `new_idle_repeatable_ts` **before** snapshot bootstrap, and calls `max_ts` again **after** bootstrap at line 1053.
- [`PersistenceReader::max_ts`, persistence/mod.rs:587](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/common/src/persistence/mod.rs#L587) calls `load_documents(all, Desc, 1, ...)` and consumes one entry.
- [`SqlitePersistence`, sqlite/src/lib.rs:427](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/sqlite/src/lib.rs#L427) fills a `Vec` with **every deserialized document** synchronously. `load_documents` ignores `_page_size` at line 481. Its SQL at line 674 has **no LIMIT**. The stream abstraction does not bound this allocation.
- Only selected **system tables** are intentionally preloaded, not every historical vehicle or every app index: [`APP_TABLES_TO_LOAD_IN_MEMORY`, model/src/lib.rs:619](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/model/src/lib.rs#L619). Metadata bootstrap loads another system set. The final system-index phase is fast in both VPS and local logs.

The local full-history replay reproduces both pauses and a **7 GB cgroup peak** without network activity. Large transient decoded logs plus allocator retention, then swapping, explain the memory amplification. Exact allocator/RSS attribution on the VPS was not profiled; the source, timing and differential runtime evidence strongly identify this path.

A direct SQL benchmark on the Mac found the same newest timestamp using either `SELECT max(ts)` or descending `LIMIT 1`: approximately **0.000014 s / 0.000109 s**. Reading all **2,590,628 row headers and JSON lengths**, without decoding document values, took **3.879 s**. This is not an apples-to-apples Rust benchmark; it demonstrates that finding the timestamp does not require deserializing the log.

**Small upstream fix:** override SQLite `max_ts` with `SELECT MAX(ts)` plus the `MaxRepeatableTimestamp` maximum. Test empty DB, repeatable watermark greater than latest document, tombstone as latest entry, and historical-log cardinality. Also page actual log consumers and honor `index_scan` bounds. Do **not** globally turn `_page_size` into `LIMIT 1`: other callers need the complete stream. A custom image would add maintenance risk, so prefer an upstream fix; opening an issue/PR was not authorized.

### Live memory and limits

At approximately 10:00 UTC, VPS: **3.7 GiB RAM**, **3.6 GiB used**, **162 MiB available**, **8.0 GiB swap used / zero free**; root disk **27 GB used, 9.4 GB available**.

| Backend process | RSS | Swapped anonymous memory | Sum, approximately |
|---|---:|---:|---:|
| Prod | 2,129,172 KiB / 2.03 GiB | 5,768,320 KiB / 5.50 GiB | **7.53 GiB** |
| Dev | 314,912 KiB / 308 MiB | 2,383,864 KiB / 2.27 GiB | **2.57 GiB** |

RSS plus swap is indicative process footprint, not a complete attribution of the host's RAM/swap. `docker stats` alone showed prod **2.034 GiB** and dev **284.7 MiB** and hid the swap burden. Dokploy itself was about **658 MiB**. Both dashboards were running by this check, started **06:30:18/19 UTC**; they are no longer currently down.

All four Busu containers: memory limit **0**, reservation **0**, memory+swap config **0** (unlimited/default), `restart=unless-stopped`. `infra/convex/docker-compose.yml:2`, `:51` defines no resource budget. These are standalone Compose containers on a Swarm-enabled host; Swarm service settings for other apps do not limit them.

There is no single Convex total-memory knob. Candidates include `UDF_CACHE_MAX_SIZE` (100 MiB), `INDEX_CACHE_SIZE` (512 MiB), module/code/source-map caches, execution-log retention, and `APPLICATION_MAX_CONCURRENT_*`. Cache sizes are bounds, not necessarily eagerly allocated. `SHARED_UDF_CACHE_MAX_SIZE` refers to Conductor and must not be assumed to control this standalone process. None fixes the unbounded startup Vec. Source: [knobs.rs:67](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/common/src/knobs.rs#L67), [:1958](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/common/src/knobs.rs#L1958).

After compact-restore/soak measurements, set explicit container budgets with peak headroom and a total host budget. A **2 GiB prod limit** is only a starting candidate after a measured peak below roughly 1.5 GiB; the 24-hour model already peaked at 1.66 GiB locally, so do not blindly apply it. Setting 1–2 GiB now would turn startup into OOM/restart failures. Compact dev first and measure the combined host budget; move dev only if the capacity gates fail. Do not disable swap or drop caches on the running VPS.

## 4. App write path and alternatives

`cronManager.ts:28` polls vehicles every **20 s** while clients are active; trips every **300 s** at line 37. `activity.ts:5` uses a **five-minute idle window** and writes a heartbeat singleton; clients are intended to heartbeat roughly every minute. `tranzy/vehicles.ts:17` disarms realtime crons when idle; `tranzy/lib.ts:27` retries upstream failures twice. Every successful response reaches `vehicles.updateVehicles` at `tranzy/vehicles.ts:39`.

`vehicles.ts:24` drops unlabeled entries, maps stable feed fields and mirrors by label. **Unchanged rows are already skipped**, using `sync.ts:31` / `:48`; changed rows use `patch`. Both patch and replace persist a complete new document version in this SQLite layout; switching between them does not provide delta compression. There is no unconditional ingestion timestamp added to every vehicle. Existing regression coverage checks unchanged ticks (`sync.test.ts:36`).

Local previous-version comparison for **all 446,588 vehicle revisions on October 26**:

- **0 identical full documents**.
- **152,574 / 34.16%** changed only `timestamp`.
- **289,624 / 64.85%** changed latitude and/or longitude.
- The remainder changed combinations of other fields/timestamps. This measures stored revisions, not upstream responses that were already skipped.

| Option | Impact / tradeoff | Effort | Risk | Downtime | Cost |
|---|---|---|---|---|---|
| Preserve current diff-before-patch | Already implemented; no new saving from “skip unchanged” | None | Low | None | Free |
| Lower deployment retention + compact | Largest immediate reduction, measured above; no DTO change | 0.5–1 day plus soak | Medium, restore/policy | One approved cutover | Free |
| 20 s → 30/60 s polling | Theoretical tick/request reductions **33% / 67%**; fewer observed positions, actual document savings depend on upstream movement | Hours plus both-app QA | Medium, product freshness | Code deploy, normally short | Free |
| Coalesce timestamp-only updates to at most once/minute | Targets the 34% timestamp-only subset; maintain bounded freshness updates | 0.5–1 day | Medium | Code deploy | Free |
| Coalesce heartbeats in backend, while preserving cron re-arming | Reduces singleton writes and matching `_session_requests`; small compared with vehicles | Hours | Low–medium | Code deploy | Free |
| Native static crons instead of component's recurring scheduler chain | Can reduce dynamic cron-registry/job churn; preserve idle gating, recovery and deployment semantics | 1–2 days | Medium | Code deploy | Free |
| One compact fleet snapshot document | Reduces revision/index row count, but rewrites the whole fleet each tick; can **increase JSON bytes** compared with per-vehicle diffs | 1–2 days | Medium | Code deploy | Free |
| Separate positions table in same deployment | Better schema boundary only; **same global MVCC retention**, no intrinsic fix | Hours–day | Low–medium | Code deploy | Free |
| Separate short-retention Convex deployment | Isolates policy but another process adds baseline memory; poor fit for this VPS | Days | Medium | Migration window | Free software; extra hosting **after v2** |
| Shared server-side in-memory feed cache/proxy | Removes position history entirely; one upstream poll, credentials kept server-side, bounded cache lifetime | 2–5 days | High, new delivery/recovery path | Staged migration | Free on existing host |
| Direct upstream requests per client | Exposes key or requires proxy; multiplies quota usage and loses shared subscriptions; reject | — | High | — | — |
| Client interpolation between fixes | Improves animation, does not establish real positions or remove authoritative ingestion | Days, both apps | Medium | App release | Free |

Do not simply ignore timestamps: a stationary bus would disappear after the current **five-minute freshness filter** (`vehicles.ts:9`, `queries.ts:19`). Also freshness is reevaluated only when the subscribed query reruns (`queries.ts:5`); a completely frozen feed can leave a cached result visible. Any coalescing design must cover stopped buses, new/removed vehicles, route/trip changes, stale-feed transitions and map/arrivals/route bundles in **both apps**. Confirm a product choice before trading freshness for writes. The 5,000/day and 5/second upstream quota is documented in repo guidance; upstream contract was not independently authenticated in this investigation.

## 5. Version and SQLite/WAL

| Artifact | Commit date | Age on 2026-10-28 |
|---|---|---:|
| Backend `155deb4b74a7eb091a3999027a1554bd42589137` | 2026-09-09 23:54 UTC | ~49 days |
| Dashboard `0dda4d6a68612c6ba49c755e410feca46f56f7ce` | 2026-08-14 00:40 UTC | ~75 days |
| Newest published precompiled release observed | `cccbade43d6ca1e6023d085011d4b88887fc3224`, published 2026-10-28 00:09 UTC | Current at inspection |

[Release](https://github.com/convex/convex-backend/releases/tag/precompiled-2026-10-28-cccbade). Main was slightly newer (`dfed7320...`, 02:21 UTC); main is not a published-image recommendation.

Checked release source, not just release notes: [document/index retention defaults](https://github.com/convex/convex-backend/blob/cccbade43d6ca1e6023d085011d4b88887fc3224/crates/common/src/knobs.rs#L696) remain fourteen days/four minutes; [`max_ts`](https://github.com/convex/convex-backend/blob/cccbade43d6ca1e6023d085011d4b88887fc3224/crates/common/src/persistence/mod.rs#L695), eager document loading and unbounded index materialization remain. SQLite changes since the pin include integer/`IndexRef` plumbing and a rusqlite upgrade. Retention changes largely concern V6 persistence; they do not establish a SQLite fix. There is **no automatic SQLite → WAL switch** or journal/cache setup in either inspected SQLite constructor.

WAL can improve commit I/O, but this implementation uses one mutex-protected SQLite connection and still eagerly collects results. WAL cannot remove MVCC history or fix that Vec. Treat WAL as a separate dev benchmark, including checkpoint size, crash recovery and backup handling; never flip a production PRAGMA ad hoc. [SQLite WAL](https://www.sqlite.org/wal.html).

**Registry migration is operationally relevant.** On the Mac, pulling `ghcr.io/get-convex/convex-backend:155deb4b...` returned `denied`; `ghcr.io/convex/convex-backend:155deb4b...` succeeded (manifest digest `sha256:c94c9dc231dc4d1c9358e920c919c3cb53e5abfa546845b7f8515bf1df645fbc`). Existing cached VPS containers still run. Do not assume a cold rebuild can pull the old namespace; verify/pre-pull both rollback images before maintenance.

Upgrade separately: snapshot/export dev, pin the new namespace + verified manifest digest, restore/upgrade a dev clone, inspect migrations, dashboard pages and subscription behavior, soak through scheduled runs, then schedule prod. Preserve the matching old binary **and pre-upgrade data volume**; image rollback alone may not reverse storage migrations. The older dashboard was deliberately pinned separately because published builds produced missing-module HTTP 500s (`.claude/plans/active/self-hosted-convex-migration.md:25`). That is historical repo evidence, not a claim the latest dashboard still fails. Re-test dashboard routes before pairing versions. [Upstream upgrade procedure](https://github.com/convex/convex-backend/blob/cccbade43d6ca1e6023d085011d4b88887fc3224/self-hosted/advanced/upgrading.md).

## 6. PostgreSQL on the same box

**Not the first fix.** PostgreSQL is free software and Convex supports `POSTGRES_URL` / `--db postgres-v5`. Moving requires exporting data, deploying code/config and importing into a dedicated Convex database; it does not turn Convex collections into normal application tables or eliminate Convex retention/system records. [Official setup](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/self-hosted/advanced/postgres_or_mysql.md).

A different persistence implementation can avoid SQLite-specific eager scans and offer better concurrent I/O, but its actual startup/memory benefit here has not been benchmarked. It adds a DB process, buffer budget, credentials, WAL, backups and maintenance to a host with **zero swap headroom**. Do not borrow the live `aws-saa` database or Dokploy's database. Fix retention and reassess host headroom first; only compare Postgres on a separate disposable dev fixture if a remaining bottleneck warrants it. Effort **1–2 days + migration drill**, risk **medium**, downtime **one tested export/import window**. Dedicated/managed Postgres or more RAM: **after v2**.

## 7. Healthchecks, dashboards and auto-restart

The current `start_period: 20s` (`infra/convex/docker-compose.yml:24`) is incompatible with observed startup. No explicit timeout/retries; Docker defaults apply. `unless-stopped` restarts exited containers, **not merely unhealthy ones**. That currently avoids an autoheal loop by accident.

Proposed next Compose change, after approval and dev testing:

```yaml
healthcheck:
  test: ["CMD", "curl", "--fail", "--silent", "--show-error", "--max-time", "3", "http://localhost:3210/version"]
  interval: 10s
  timeout: 5s
  start_period: 30m
  retries: 6
```

Success can mark the container healthy before thirty minutes; this is a failure grace period, not a mandatory delay. Set Dokploy's deployment waiting allowance above it if using a wait-for-health deploy. Keep a longer grace until actual post-recovery startup is demonstrated. [Docker healthcheck](https://docs.docker.com/reference/compose-file/services/#healthcheck).

For dashboard, remove the health dependency or change it to `service_started` (`infra/convex/docker-compose.yml:58`): a dashboard can start while the API is still warming up and show a connection failure until ready. Test that behavior on dev. `service_healthy` can fail the original Compose creation run; a later healthy backend does not automatically rerun the failed Compose command. Docker daemon restarts do not execute Compose dependency orchestration. The current dashboards were manually/otherwise started later; no change was made here. [Compose startup order](https://docs.docker.com/compose/how-tos/startup-order/).

Do **not** add autoheal until startup is bounded. If eventually used, opt in only Busu containers by explicit label, honor health `starting`, add restart cooldown/maximum-attempt alerting, and stop after repeated failure. A Docker socket grants host control; a `:ro` mount does not make the Docker API read-only. Use the narrowest suitable socket proxy/allowlist or a host-side scoped check. Never select every unhealthy container, especially `aws-saa` or Dokploy. `/version` proves the listener is alive, not fresh vehicles or successful scheduled sync; keep separate freshness/cron monitors.

## 8. Backup design — no installation in this investigation

Run the timer and CLI on **mihais-box**, pulling from the prod API over the tailnet path, with the archive written directly to its HDD. This avoids storing copies or running compression/restic on the VPS. A Convex export still causes **server-side snapshot/export work** and normally a local export artifact; it is not a zero-cost API read. Approve and measure the first run after memory recovery. Tailnet DNS/routing must preserve the correct TLS hostname; verify the route rather than assuming the public URL is private.

Proposed nightly flow at **01:30 UTC**, away from 03:37/04:00 UTC sync jobs:

1. systemd service/timer on mihais-box, `flock`, restrictive umask, no shell tracing. Explicit self-hosted prod URL; scoped admin credential delivered through approved secret provisioning. Use pinned repo tooling: `bunx convex export --path <private-staging-directory>/snapshot.zip`, not npm/npx. Add file-storage inclusion when storage becomes nonempty; verify the pinned CLI flag during implementation.
2. Check exit status, ZIP CRCs, expected table entries, counts, size/change anomalies and a SHA-256 manifest. Atomically move only a validated archive from the private staging directory into the completed-backup directory. The manifest records source environment, schema/code/image revisions, export time and storage inclusion. Alert on missing/suddenly shrinking user tables; do not log emails or configuration values.
3. Restic encrypts a dedicated Busu backup directory to an **R2 Standard** repository/prefix. Keep the password and narrowly scoped R2 credentials off git, supplied by protected host configuration. Verify the new restic snapshot exists and its ID is recorded.
4. Only after both copies and validation succeed, send the Better Stack heartbeat. Report `/fail` on error without sending secrets or raw command output. Suggested frequency **24 h**, grace **2 h**, with a first successful check-in during setup; pending heartbeats do not alert before activation. [Heartbeat behavior](https://betterstack.com/docs/uptime/cron-and-heartbeat-monitor/).
5. Start with **14 daily / 4 weekly / 3 monthly** archives, about **108 MB** at today's 5.13 MB size before restic overhead. Assume ZIPs may defeat cross-snapshot deduplication. Verify repository integrity on a schedule; rotate a small `--read-data-subset` through the month. Weekly forget/prune runs on mihais-box, never the VPS. [Restic repositories](https://restic.readthedocs.io/en/stable/030_preparing_a_new_repo.html), [integrity checks](https://restic.readthedocs.io/en/stable/045_working_with_repos.html).
6. Monitor **account-wide R2 usage**, not only logical restic snapshot sizes. Free Standard allowance currently includes **10 GB-month**, **1M Class A**, **10M Class B** requests; egress is free. Alert/fail the success heartbeat at roughly **8 GB** account/bucket budget pressure and before request allowances. A budget alert is **not a spending cap**. Do not silently allow billable growth; stop offsite writes and alert while continuing the local copy until Mihai chooses retention or after-v2 spending. [R2 pricing](https://developers.cloudflare.com/r2/pricing/).

**Monthly restore drill into dev:** requires a separate approved window, since it mutates dev. Restore a randomly selected retained snapshot *from R2*, verify manifest/checksum, back up existing dev first, restore code/config plus data into an isolated dev target, repair/re-register crons, compare counts/IDs and deterministic query results, verify both mobile apps and a naturally scheduled sync, measure startup and recovery duration, then restore prior dev state unless the window intentionally adopts the restored data. Keep prod waitlist/private data off public dev; use protected raw-restore validation, then sanitize before opening dev access. Record the result and a separate monthly drill heartbeat/report. Do not automatically destroy active dev each month.

Exports do not preserve operational configuration, deployed code, instance secret, system jobs or full history. Keep approved configuration/credential recovery in protected host backups and 1Password, with references only in this repo. Preserve a pre-maintenance full-volume/SQLite backup for image rollback; do not nightly upload 1.5–1.8 GB history archives to a 10 GB free budget.

Repo-owned future files: `infra/backups/backup.sh`, validation helper, systemd unit/timer examples, `restore.md`, non-secret config template, retention/budget rules and drill ledger. Fleet-owned: installation, HDD paths, Tailscale route/ACL, credentials, restic password, heartbeat URL and machine service records. No live setup or credential lookup was performed.

## 9. Git-based Dokploy deployment and Renovate

`infra/README.md:31` confirms raw Compose is still authoritative. `packages/backend/selfhost/convex-{dev,prod}.yml` are older duplicates. Current repo has **no `.github/workflows/`**; CI deployment is a design item, not a verified existing workflow.

Proposed design:

- Update the **existing** Dokploy app source, dev first, to the repository and `infra/convex/docker-compose.yml`; preserve app/project names, protected environment and exact named-volume identity. Review rendered Compose without secrets printed. Do not create a differently named project and accidentally attach an empty volume. Named data must stay outside the git checkout. [Dokploy Compose](https://docs.dokploy.com/docs/core/docker-compose).
- Separate environment image pins, e.g. small `infra/convex/dev.yml` and `prod.yml` overlays, or a reviewed image manifest per environment. One shared changing pin plus auto-deploy on both apps would upgrade prod before dev has proved anything.
- Dev automatically deploys **only dev image/config paths** on the selected branch. Prod deploys only a deliberate promotion change after dev soak/approval. Use Dokploy watch paths so unrelated iOS/docs commits cannot restart prod. Keep prod automatic deployment disabled until compact-restore gates pass. [Watch paths](https://docs.dokploy.com/docs/core/watch-paths), [Auto Deploy](https://docs.dokploy.com/docs/core/auto-deploy).
- **Renovate ignores Git-SHA Docker tags** under normal Docker versioning. Merely adding Renovate will not bump the existing pins. Preferred simple design: a dev overlay using `ghcr.io/convex/{convex-backend,convex-dashboard}:latest@sha256:<verified digest>` with Renovate digest PRs, `automerge: false`; PR metadata records source release/commit. Promote the **same tested digests** into prod separately. Do not group backend+dashboard until the current dashboard packaging issue has been retested. A release-aware custom manager mapping GitHub releases to registry SHAs is the alternative if readable SHA tags are required. Validate with a Renovate dry run. [Hash-tag limitation](https://docs.renovatebot.com/modules/versioning/docker/), [digest updates](https://docs.renovatebot.com/docker/).
- Define separately how Convex **application code** deploys. Switching Docker Compose to git does not deploy `packages/backend/convex` functions. Serialize application/infrastructure changes; no concurrent `convex deploy` and image restart. Document rollback compatibility for both.

Every infrastructure deployment can restart prod. Until recovery, allow **~15 minutes outage**, with potentially longer rollback. Auto-deploy is not zero downtime for a single SQLite writer. No rollout, workflow or Renovate configuration was changed here.

## 10. Fallback: move dev to mihais-box — affected surfaces only

Free on existing hardware; requires approval to move/restart dev and provision its secrets. Frees roughly **2.27 GiB swapped process memory + ~0.3 GiB resident**, plus dashboard overhead on the VPS; moving it does not itself release prod's swapped pages or shrink prod history.

- `infra/convex/`: standalone dev Compose/override with local named volume, loopback port bindings and no VPS `dokploy-network`/public Traefik dependency. Do not copy the production network setup unchanged.
- Tailscale Serve: distinct HTTPS origins/ports for **API/websocket**, **HTTP actions**, and **dashboard**; set `CONVEX_CLOUD_ORIGIN`, `CONVEX_SITE_ORIGIN`, `NEXT_PUBLIC_DEPLOYMENT_URL` consistently. No Funnel. Check existing Serve port assignments before reserving any; home T3 and other services already use it. Restrict tailnet access to development devices/CI, not all tailnet members by default.
- `apps/ios/project.yml:84`: Debug `BUSU_CONVEX_URL`; regenerate project. Release remains prod. Physical iPhone needs Tailscale; validate simulator access through the Mac.
- `apps/android/app/build.gradle.kts:81`: Debug `CONVEX_URL`; leave release prod. Validate emulator/device tailnet routing.
- `packages/backend/selfhost/env.sh:10`: dev URL and credential reference; consolidate or retire duplicate `convex-dev.yml` / `convex-prod.yml` after the git migration. Document the canonical deploy wrapper.
- Developer configuration: variable-name-only inventory, then approved protected provisioning; do not print/read existing env values. Update dev MCP/deployment targets and landing-preview URL **if** previews currently target dev; verify protected provider configuration before changing it.
- CI: add Tailscale GitHub Action/identity + restrictive ACL for a future dev-deploy job, explicit dev URL, protected key, serialized deploy. Current checkout has no workflow to edit. Never make prod client traffic depend on the home box.
- `infra/README.md`, relevant plans/onboarding commands, monitoring and restore destinations. Better Stack cannot normally reach a tailnet-only dev URL; replace its public check with a private agent/outbound heartbeat rather than making dev public again.
- Fleet repo: service install, disk/volume recovery, startup order, firewall/ACL/Serve mapping, credentials and machine/maintenance docs. Check home-box memory pressure and reliability before placing the only dev/backup copy there; this investigation did not operate on that box.

## 11. Other observations

- Scheduler records are mostly finished work: **35,925 successful**, **260 canceled**, **56 failed**, **8 pending**, zero current in-progress in the snapshot. Therefore 36k records is not a 36k-job execution backlog. The eight pending jobs are component reschedulers. Lowering `SCHEDULED_JOB_RETENTION` to **86,400** is a reasonable dev-tested complement; it retains failures one day and removes finished job argument docs through the native GC. Historical deletion remains governed separately by document retention. [GC](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/application/src/scheduled_jobs/mod.rs#L1160).
- `_session_requests` holds protocol idempotency outcomes, not optional debug logs. It has exactly as many records as heartbeat mutations in this period. Do not delete it manually or casually shorten its cleanup policy.
- Local copied file storage: **0 uploaded files**, **~5.8 MiB modules**, **~4.8 MiB export files**, empty search storage. Live VPS prod storage was **16 MiB**, dev **6.2 MiB**. SQLite live `du` was already **1.8 GiB prod / 767 MiB dev** on October 28, versus the smaller October 27 backup. No current per-table census is claimed for that larger file.
- `shapes.ts:60` still scans an open-ended index suffix with `.first()` repeatedly. The SQLite implementation also ignores `_size_hint` and materializes the entire suffix (`sqlite/src/lib.rs:127`, `:575`). The 500-delete cap does not cap discovery cost. Separate fix: shape catalog/bounded discovery or chunked per-shape storage; do not bundle it into emergency compaction. No fresh production failure replay was performed here.
- `ACTIONS_USER_TIMEOUT_SECS=900` (`infra/convex/docker-compose.yml:17`) is not the pinned binary's recognized knob. Correct action knobs are `V8_ACTION_USER_TIMEOUT_SECS` / `NODE_ACTION_USER_TIMEOUT_SECS`; neither raises mutation system-time limits. Changing them does not fix history/startup. [Action knobs](https://github.com/convex/convex-backend/blob/155deb4b74a7eb091a3999027a1554bd42589137/crates/common/src/knobs.rs#L197).
- Compose exposes no direct public host ports and backend is not privileged, but both backend and dashboard share the broad external `dokploy-network`; backend defaults to root, writable rootfs and default capabilities. No Docker socket mount in the backend. Optional hardening after recovery: distinct app/private networks reachable by Traefik, `no-new-privileges`, drop unneeded capabilities and a tested non-root UID with writable volume ownership. Public dashboard uses Convex admin-key authentication; hiding it on the tailnet is an exposure reduction, not a substitute for key security. No authentication bypass was tested or found.
- Startup warns that UDF `fetch` is unrestricted. Trusted deployed code can therefore reach private-network services. Do not treat installed application code as sandboxed from the host network. An SSRF exploit was not established; keep admin/code deployment access tightly scoped.

## Incident postmortem — live buses missing, 2026-10-28

**Chain.** Swap grew for days (avg 1.9 GiB on Oct 25 -> 2.3 -> 2.6 GiB on Oct 27). The 01:01 UTC reboot cold-started both bloated backends together: swap hit 95-100% and stayed there. From 09:00 `kbavail` was 70-150 MB; paging climbed 26k -> 71k pages/s (11:30) -> 787k pages/s with 85% system CPU (12:00). Around 11:25 the component's `rescheduler` mutation hit the 1 s limit under that thrash and failed. The `@convex-dev/crons` rescheduler is the only thing that re-queues itself, so one failure silently ends polling: vehicles at 11:25:41, trips at 11:51:54. Nothing re-arms a failed job (`activity.heartbeat` only checks the name exists via `registerCrons`, `cronManager.ts:73`).

**Dev was not the cause.** Dev (native crons, newer code) hit the same thrash, reported `sync-vehicles recovered` at 11:26 (Sentry BUSU-BACKEND-A) and kept polling. Prod's legacy component chain died. Dev added memory pressure (2.3 GiB in swap) but the fragility is prod's cron design plus its 7.2 GiB footprint.

**Why it was not caught.**
1. Prod runs older code than dev. Realtime-health monitor, once-per-incident alerts and "recovered" events exist only in dev's deployment (Sentry env `development`); prod had no deadman check on live buses.
2. In this checkout `syncJob` check-ins skip realtime jobs (`sentry.ts:11`, `cronspecs` holds static jobs only), and a dead rescheduler never runs our action, so no error can fire.
3. Better Stack watches `/version` (process up), not "fresh vehicles exist". It opened a prod incident at 11:54 (timeout), ~30 min after polling died, and 11:54 was the thrash, not the cause. No incident was acknowledged.
4. No host memory/swap alert even though `sar` already recorded the trend.
5. Prod restart did not help memory: after the 12:18 restart prod is RSS 2.0 GiB + 5.3 GiB swapped (7.2 GiB), same as before.

**Fixes, ranked.**
1. Deadman on what users see: Better Stack heartbeat pinged by `sync-vehicles` on each successful write (fails if no ping in ~2 min during 03:00-20:00 UTC), plus a keyword monitor on a tiny HTTP action returning the newest-vehicle age. Free tier. Hours.
2. Self-healing: have `fetchVehicles` re-arm itself (native `scheduler.runAfter` chain with try/finally) or a root-level watchdog cron that re-registers realtime crons when the newest vehicle fix is older than 2 min and a client is active. Port dev's native-cron code to prod.
3. Ship the same backend code to dev and prod (deploy from one commit; dev first).
4. Host alert: `mem-report.sh` PSI/swap check from mihais-box, ping a heartbeat; alert at swap > 80% or PSI `some avg10` > 10.
5. The DB recovery plan in this file (retention + fresh restore) removes the cause of the thrash.

## Ranked recommendations

Effort includes preparation, excludes elapsed soak time. All are **free on existing hardware** unless explicitly marked otherwise.

| Rank | Recommendation | Expected impact | Effort | Risk | Downtime / gate |
|---|---|---|---|---|---|
| 1 | Dev-first compact restore + selected retention: dev 1 h / prod 24 h | 1.56 GB → ~0.15–0.25 GB initially, ~0.4–0.6 GB at 24 h steady workload; much lower boot allocation | 0.5–1 day + soak | Medium | Approved dev window, then one prod cutover; plan 10–20 min, rollback can add 15+ min |
| Fallback | Move dev off VPS if compacted deployments still lack headroom | Releases ~2.27 GiB swapped process memory and ~0.3 GiB RSS | 0.5 day | Medium, home/tailnet reliability | Dev only; no intentional prod restart |
| 3 | Fix SQLite `max_ts` upstream; optionally test a reviewed pinned custom image | Removes two all-history startup decodes, regardless of file size; does not shrink disk | ~1 day engineering, upstream wait unknown | Medium if custom binary | Dev first; prod image swap currently causes long startup |
| 4 | Increase health grace, start dashboard independently; keep autoheal off initially | Avoids restart loops and stranded dashboard creation | 1–2 h | Low | Next approved config rollout; recreation can restart prod |
| 5 | Completed-job retention 24 h, then verify native GC and bounded memory | Removes most of ~36k completed jobs and args | Hours + 1-day observation | Low–medium | Process setting needs restart; combine with recovery |
| 6 | Nightly pull export + restic/R2 + heartbeat + restore drill | Recovery from future failures, capacity alerts | 1 day + monthly drill | Medium, restore/config omissions | Backup none; drill affects dev |
| 7 | Separate dev/prod digest promotion + git-based Dokploy + Renovate | Reproducible upgrades and explicit prod control | 0.5–1 day | Medium | Each image/config deployment can restart backend |
| 8 | Timestamp-only coalescing / polling change after product choice | Reduces write rate and bandwidth; preserves MVCC model | 0.5–1 day + apps QA | Medium | App/backend deployment; freshness tradeoff |
| 9 | Compact shapes or shared ephemeral feed cache | Lowers persistent document/index count or removes position history entirely | 2–5 days | High | Staged contract-compatible migration |
| 10 | PostgreSQL same-box comparison | Possible persistence-specific improvement, unmeasured here | 1–2 days | Medium | One migration window; additional RAM use |
| After v2 | More RAM, dedicated/managed DB or managed Convex | Capacity / operational isolation | Varies | Varies | **Paid; do not purchase now** |

## Concrete plan for rank 1

### A. Approvals and preparation

1. **Document history selected: dev one hour** (`DOCUMENT_RETENTION_DELAY=3600`), **prod 24 hours** (`DOCUMENT_RETENTION_DELAY=86400`), deployment-wide in each environment, including system tables. Mihai confirmed these policies on 2026-10-28; the app exposes current positions only. Before rollout, confirm no streaming-export/integration consumer needs a longer window. Completed-job retention (proposed 24 h via the separate `SCHEDULED_JOB_RETENTION` knob) remains a separate approval.
2. Approve a dev restore/restart window on the existing VPS and later prod maintenance separately. Dev relocation is not a prerequisite or currently selected; it needs separate approval if the capacity gates fail. Provision any needed credentials through the approved secret flow; never use the existing `env.sh` wrapper in this investigation to read its key file. No approval is implied by this report.
3. Record exact current prod code revision, binary+dashboard image digests, app configuration inventory, instance identity, data/volume names and recovery credentials under protected storage. Pre-pull **both** forward and rollback images from a working registry namespace, and verify their architectures. Keep the current backend commit for recovery; separate the version bump.
4. Check RAM, swap and disk with prod still live. Keep dev on this VPS initially. In the approved dev window, stop the old dev backend before starting its fresh replacement, retaining its original volume/config for rollback; do not run both dev copies concurrently or restart prod. Confirm the reduced footprint and leave room for the later prod restore. If even this sequential dev operation lacks safe headroom, stop and request approval for the relocation fallback.

### B. Rehearse on dev before touching prod

5. Back up dev for rollback using an approved method/window. Build a **fresh isolated dev volume on the existing VPS**, replacing the stopped dev instance sequentially; preserve the old dev volume. Any extra heavy offline rehearsal belongs on the Mac, not alongside live prod on the VPS. Set dev’s selected `DOCUMENT_RETENTION_DELAY=3600`, keep `INDEX_RETENTION_DELAY=240`, and test `SCHEDULED_JOB_RETENTION=86400` only if that separate completed-job policy is approved. Keep document retention configurable per environment; prod uses `DOCUMENT_RETENTION_DELAY=86400`. Apply the longer health grace/dashboard startup change. Restore approved dev settings without printing them; keep prod keys/URLs out of the dev target.
6. Deploy the exact compatible application code/component definitions, then import an approved current export using explicit self-hosted target selection. A fresh volume needs code and configuration, not only data. Official ZIP import preserves `_id`/`_creationTime`; verify all six waitlist rows and any newly present preferences/favorites. [Import contract](https://docs.convex.dev/database/import-export/import).
7. **Repair the crons component deliberately.** This export includes eight `crons` rows with `functionHandle` and `schedulerJobId`, but does not include the corresponding internal scheduled jobs. `cronManager.ts:82` will see those rows and skip registration; a successful import plus “eight crons” does not prove execution. On the isolated restore, test deleting/re-registering imported definitions through supported component functions (including missing-job cancellation semantics) and refresh function handles. If that path fails, add a narrowly scoped restore helper for review; do not manually rewrite internal SQLite tables or silently edit the ZIP. Existing component `public.ts:270` errors on a missing scheduler job. Use `deleteAllSyncCrons`, then register static jobs; realtime jobs arm on a deliberate heartbeat. Rehearse every command before prod.
8. Confirm root **and component** namespaces; compare counts and `_id` hashes, query responses, dashboard, websocket reconnect and protected config availability. Verify actual `Vehicles sync` timestamps/counts and one **naturally scheduled** static run; use a defined overnight/next-slot gate for daily/weekly jobs. Old vehicles in a backup being stale is expected until a real refresh.
9. Test fresh install/connect on **iOS and Android**, map + search + favourites + arrivals/route sheet/schedules, foreground/idle/re-arm and settings; landing waitlist schema/endpoint. No strings/UI changes are required for infra-only recovery, so RO/EN/public copy stays unchanged unless the implementation adds collection or changes behavior. No backend DTO/schema change is proposed; regenerated files are only needed if application code changes.
10. Measure clean restarts after import and again after **24–48 h of representative traffic**, plus native retention/GC progress and swap. Check both the dev footprint and the combined host budget; repeat after prod recovery. Dev’s one-hour policy does not validate prod’s 24-hour startup/memory requirements: rehearse the prod policy separately on an offline 24-hour fixture and retain conservative VPS headroom; any temporary 24-hour dev rehearsal needs separate approval. Keep dev here only if normal activity and sequential restarts fit with useful headroom and without sustained swap thrash. Reopen the move-to-mihais-box decision if those gates fail, rather than preemptively moving dev. Proposed gate: cold API readiness **≤60 s**, no swap thrash, peak within a reviewed host/container budget, no user-data loss, functioning scheduled work. **Planning estimate: 30–120 s on the VPS after recovery**, not a measured promise; if the dev/host rehearsal misses the gate, do not cut over. Initial DB **0.15–0.25 GB**, growth toward **0.4–0.6 GB** under the selected 24-hour policy, from the local model. Measure export/import elapsed time separately to set the final window.

### C. One approved prod cutover

11. Schedule a quiet period and keep automatic deploy/restart off. Block/drain **all external writes**, including websocket clients, HTTP actions and landing waitlist; establish a tested maintenance/read-only barrier before the final snapshot. Quiesce cron writers through approved controls and account for the heartbeat re-arm path. Do not rely on a stale export while users can still mutate data.
12. Take a final validated export and protected configuration snapshot, then stop the old backend once and take/verify an offline full-volume backup. Preserve the old named volume without renaming/deleting it. This backup/export step is explicitly **not authorized yet** and must not run under the investigation's read-only allowance.
13. Start the fresh prod target using the rehearsed image/config, `DOCUMENT_RETENTION_DELAY=86400` and isolated new volume, import, repair/re-register crons, and run the acceptance checks while traffic remains blocked. Keep the public API/site origins and instance identity consistent; avoid two writable backends behind the same route. Retarget the existing Dokploy app/volume deliberately using the rehearsed configuration. No `down -v`.
14. Reopen traffic only when data, fresh positions, subscribers and health pass. Monitor memory, swap, DB allocated/live rows and cron outcomes over two retention windows. Set resource limits only from these measurements. Retain the old offline volume/backup through an agreed rollback period, not forever.

**Downtime:** plan **10–20 min** for the full approved window until rehearsal supplies an actual import/export duration; normal subsequent cold starts should be tens of seconds to low minutes, subject to the ≤60 s gate. No claim that today's production backend can be rebuilt in the 2–8 s local benchmark time.

**Rollback before reopening writes:** stop the candidate, restore the exact prior routing/config/image and attach the intact old volume. Expect the old **~15 min startup** (possibly worse at current file size), so reserve **30+ min total contingency**. Keep the old image cached and confirmed pullable. If a candidate has accepted new waitlist/preferences writes, freeze again and reconcile/export those before rollback; otherwise they would be lost. Never run old and new writers against the same SQLite volume. Dev rollback similarly reattaches its original volume/config.

### Implementation chunks after selection

1. Recovery-artifact verification and capacity check for retaining dev on the VPS; relocation only as an approved fallback.
2. Repo retention, health and environment-specific image/config changes; dev restore/cron-repair rehearsal and acceptance ledger.
3. Approved prod maintenance with rollback rehearsal evidence.
4. Backup automation/drill and separate git/Renovate/version-upgrade follow-up.

Track readiness in `.claude/plans/active/convex-db-bloat.md`. Do not combine a storage-provider migration, shape redesign or polling/freshness product change with the emergency recovery.

## Reproduction and audit ledger

Local scratch: `/tmp/busu-convex-investigation.jRajhP` (private directory). `analysis.json`, `retention-models.json`, `vehicle-deltas.json`, `scan-benchmark.json`, `startup-benchmarks.json`, local startup logs and the analysis/model/benchmark scripts retain detailed evidence. Models are **not backups** and must never be deployed. Raw extraction and disposable database fixtures can be recreated from the original archives.

Representative read-only SQL used on the Mac:

```sql
PRAGMA page_size;
PRAGMA page_count;
PRAGMA freelist_count;
PRAGMA journal_mode;
SELECT name, SUM(pgsize), SUM(payload), COUNT(*)
FROM dbstat GROUP BY name ORDER BY SUM(pgsize) DESC;
SELECT hex(table_id), COUNT(*), COUNT(DISTINCT id), SUM(deleted),
       SUM(length(CAST(json_value AS BLOB))), MIN(ts), MAX(ts)
FROM documents GROUP BY table_id;
-- Current versions: join on (table_id, id, MAX(ts)), then exclude tombstones.
-- Resolve table/index IDs only through _tables/_index metadata, not app values.
SELECT date(ts / 1000000000, 'unixepoch'), COUNT(*)
FROM documents WHERE table_id = :vehicles_tablet GROUP BY 1;
```

Original archive SHA-256:

- `sqlite-20261027T1406.tar.zst`: `22f61da588f4b296bee8b9ce244778192789951f67486b14ebd72107c447bbe8`
- `export-20261027T1408.zip`: `205a1f5466e0f51ee354b787eca39a44d09ff8467e75a9559e5dc7b67c273388`

Scope audit: no production SQL/VACUUM/backup command; no dev/prod `convex run/deploy/env set`; no restart/recreate/redeploy on either remote stack; no `.env`, secret file or 1Password value read; no messages sent externally. All three local test containers removed. Registry image was added only to local Docker cache. The raw extraction, synthetic SQLite databases and sanitized runtime copies were removed after analysis; aggregate evidence, scripts and source/log excerpts remain in the private scratch directory. Runtime tests validate startup and memory only; native retention-policy rollout, supported export/import, cron recovery and actual-host cold-start targets remain dev-first acceptance work.

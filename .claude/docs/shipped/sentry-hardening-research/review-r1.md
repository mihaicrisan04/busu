# Review round 1 — findings and responses

Reviewers: Codex Sol (xhigh, cross-provider) and Claude Opus (red-team), both read-only on draft 1, 2026-10-26. Verdict from Codex: not ready; direction sound. Claims marked ✓ were re-verified by the plan author.

| # | Finding | Source | Response in draft 2 |
|---|---|---|---|
| 1 | Hash skip + 200-point delete loop: an interrupted prune leaves a shape half-deleted forever (hash still matches) | both ✓ | Hash skip dropped. `deleteShape` removes all points + catalog row in one mutation; `updateShapes` writes points + catalog atomically. |
| 2 | Seed of 326 IDs in one mutation exceeds the 32k-doc read limit; seed list not a completeness guarantee | Codex | Seed step dropped. Catalog self-populates on first run; legacy orphans cleaned one-off by explicit ID after two runs. |
| 3 | Drop guards stick forever on real seasonal changes; per-run % lets slow truncation through; stopTimes "deletes only" mixes timetables; trips omitted | both | Two-consecutive-observation rule replaces thresholds-with-override; whole-table hold; trips included; residual slow-shrink risk stated. |
| 4 | Trip coverage gate compares against a `trips` table that only syncs with active clients | Claude | Coverage is a warning, not a gate. |
| 5 | Omitting optional fields still fails required-nullable validators | Codex ✓ | Normalize missing/null → `null` into today's arg contract; validators unchanged. |
| 6 | Contract/config errors on the 20 s vehicles job → ~4.3k events/day | Claude | Durable incident dedupe for every error class (open / 6 h re-notify / recover). |
| 7 | Component overlap guard is dead (`executionJobId` never written) → overlapping vehicle runs, backwards jumps | Claude ✓ | Total fetch deadline below interval, ≤1 retry for vehicles, `updateVehicles` ignores older snapshots, health ignores out-of-order completions. |
| 8 | Dev root cause "never registered" contradicts migration log (all 8 registered 09-11) | Claude ✓ | Cause map corrected: registrations deleted later; manual runtime registration is the defect. |
| 9 | Native crons cutover: double runs not harmless (out-of-order snapshots), leftover helpers can re-register, rollback leaves no crons | both | Cutover outside slots, delete static helpers + runbook refs, explicit rollback commands. |
| 10 | Lost realtime cron never repaired (heartbeat sees name, skips); deregister races heartbeat | Claude | Heartbeat repairs non-pending registrations; deregister re-checks activity in-mutation. |
| 11 | `sync-health` duplicates static monitors; real gap is realtime | Claude | Static jobs: Sentry monitors only. `realtime-health` cron for vehicles/trips while active. |
| 12 | "Success" ≠ accepted data: CTP swallows failures to null, empty/frozen feeds report ok, displayable-vehicle check too weak | Codex | Outcome model `accepted/degraded/idle/failed` in PR 1 for every producer; CTP coverage; displayable-vehicle freshness. |
| 13 | Sentry `send` unbounded and awaited → can block sync | Codex | 3 s deadline, best-effort, after outcome persisted, original error rethrown. |
| 14 | Manual runs create/satisfy scheduled monitors (how BACKEND-1's dev env started) | both | Check-ins only when `{scheduled:true}` from native crons. |
| 15 | `environment()` defaults to production | Claude | Unset → no-op; set prod env var before PR 1. |
| 16 | PR 1 (shapes) unverifiable on dev before crons exist; degraded outcomes before wrapper supports them | both | Reordered: PR 1 = crons + outcome model + telemetry; shapes is PR 2. |
| 17 | iOS URL-error branch can never match (Rust surfaces strings); recovery duplicates in-flight calls; FFI not cancellable; flag resets don't rerun visible `.task`s; failure collapsed into nil/[] | both | Retry only exact "channel closed"; one in-flight task per resource; post-await cancellation/generation checks; `recoveryGeneration` drives visible `.task(id:)`; explicit outcomes. |
| 18 | Range-read rule understates cost (retained versions/tombstones; churned tables) | Claude ✓ | Principle 1 updated; hot churned reads listed as a measured follow-up. |
| 19 | Root-cause wording overclaims (6 shapes "orphans", IOS-4 path, app hangs "almost certainly") | both | Confidence column added; wording softened. |
| 20 | Monitors: one schedule per slug across environments; 3×20 s ≈ 40 s not 60 s; first-slot grace | Codex | Same schedule both envs (no slower dev slug); vehicles threshold = 3 failures AND ≥60 s; realtime activation grace. |
| 21 | Rollback / restore for geometry | both | `convex export` before PR 2 prod deploy; rollback runbook per PR. |

Not adopted: staged generations/atomic publish (L effort; per-shape atomic mirror + two-observation rule covers the observed risks), per-trip stopTimes guard (whole-table fingerprint rule covers it more simply), NWPathMonitor.

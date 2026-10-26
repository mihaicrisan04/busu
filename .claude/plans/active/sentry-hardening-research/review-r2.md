# Review round 2: findings and responses

Reviewer: Codex Sol (xhigh, cross-provider), read-only on draft 2, 2026-10-26. Verdict: not ready.

Round-1 status:

- **Closed:** 1, 2, 4, 5, 6, 7, 8, 11, 13, 14, 15, 17, 18, 19.
- **Partial:** 3, 9, 12, 16, 20, 21.
- **Not closed:** 10.

New findings F1–F9 and how draft 3 answers them:

| # | Finding | Response in draft 3 |
|---|---|---|
| F1 | PR 3 stores its fingerprint in `syncHealth`, which only arrives in PR 4; PR 1 also needs persistence | Minimal `syncHealth` moves into PR 1; PR 4 only adds the incident fields. |
| F2 | Batching by ≤2,000 incoming points doesn't bound existing-point reads (7 shrinking 5k shapes → 35k reads) | One complete shape per mutation (≤ 5k read + 5k written). |
| F3 | The heartbeat repair needs `schedulerJobId`, which the component API strips; app code can't read the component's scheduler | **Component removed.** All 8 jobs are native crons; realtime actions gate on client activity themselves. No repair path is needed. |
| F4 | Rollback: old `pruneShapes` can commit deletes, and old updates bypass the catalog | Rollback artifact = previous commit with the prune call removed. Decisions read actual points, not catalog metadata. Restore covers `shapes` + `shapeCatalog` together. |
| F5 | Mass-missing >25% wedges forever; equal counts confirm different truncations | The mass rule becomes a diagnostic only. Confirmation compares fingerprints (geometry hash / "absent"), and a different candidate replaces the pending one. |
| F6 | "Outside slots" isn't a safe cutover; component can't cancel executions it never recorded; Monday 04:00 slot missed | Two deploys: A removes registration and clears the component, then verify the drain via read-only `_scheduled_functions`; B adds native crons. All slots listed. `scheduled` defaults to false. |
| F7 | CTP coverage per route hides per-day failures; `fetchSchedule` collapses errors to null; empty feeds undefined | Tagged `ok/notFound/failed`, a route/service-day baseline from stored rows, a 15 s timeout. Every empty feed is degraded (vehicles out of hours excepted). |
| F8 | A 2-min activation grace misfires for trips, whose first run comes 5 min after activation | `activatedAt` persisted; freshness uses `max(lastAcceptedAt, activatedAt)` with 3 / 15 min allowances. |
| F9 | Incident events and the monitor double-notify for the same outage | One notifying owner per failure (principle 5): static → monitor; realtime failing → job incident; realtime not running → `realtime-health`. The rest are `notify:false`. |

Also adopted:

- "zero point writes" wording;
- `realtime-health` checks in ok while idle;
- the concrete iOS shape: two retained tasks, load state, one recovery token, rerun only failed visible loads;
- release tagging and compact storage deferred.

Verified by the reviewer:

- native cron args are passed as given;
- all stored IDs/enums on both deployments fit Int32;
- trips are 320 records.

## Round 3 (Codex Sol, xhigh): verdict NOT READY → fixed in place

Native-cron design confirmed viable on pinned `155deb4`:

- 20 s intervals work;
- the first run happens immediately;
- overruns skip slots without overlapping;
- an unmounted component keeps its data and the deploy still succeeds.

R2 closure:

- **Closed:** F1, F2, F3, F5, F8, F9.
- **Partial:** F4, F6 and F7. Their three blocking gaps are fixed directly in draft 3:

1. Drain checks run in the component's `_scheduled_functions` namespace, with exact commands. The rollback helper passes `{ scheduled: true }` and the reverse-cutover order is written out.
2. CTP: a baseline pair returning `notFound` or `failed` → degraded; the baseline is read before upserts; bootstrap handling defined.
3. Geometry restore: the export predates `shapeCatalog`. Procedure: pause → import `shapes` only → clear the catalog → resume.

Non-blocking edits applied:

- full-churn dev acceptance criteria;
- canonical shrink fingerprint;
- `activatedAt` bootstrap/transition rule;
- `realtime-health` suppression bounded to recent failures;
- string tag value plus a notification check;
- monitor config added to approvals.

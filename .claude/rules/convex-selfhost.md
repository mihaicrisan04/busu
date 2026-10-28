---
paths:
  - "packages/backend/convex/**"
---

# Convex on the self-hosted SQLite backend

- An index range read costs the **whole range**, retained versions and tombstones included: the pinned backend scans without `LIMIT`. `.first()`, `.take(n)` and `.paginate()` bound the results, not the work.
- Bound every query with equality on a range that stays small even after heavy churn (e.g. `eq("shapeId", id)`). Never walk distinct keys by seeking `gt(lastKey)` across a big table.
- Per transaction: 32k docs read, 16k written, 15 s of system time (`DATABASE_UDF_SYSTEM_TIMEOUT_SECONDS`).
- Sync jobs are native crons in `convex/crons.ts`; never register crons at runtime.
- Every write is a stored revision until the history window passes (dev 1 h, prod 6 h). Diff before writing high-churn rows (`mirrorRows`); don't add per-tick writes without checking the revision rate.

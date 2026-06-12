# Port the Convex transit backend from the uni project

> **Status:** shipped · **Updated:** 2026-06-12

## Goal

Bring the working GTFS/Tranzy sync backend from the uni project into `packages/backend/convex/`, adapted to bun and this monorepo, so the dashboard shows live CTP Cluj data and the iOS port (next plan) has a real API to talk to.

Linear: create a `BUS` ticket when implementation starts; branch `mihai/bus-<n>-port-transit-backend`.

## Context

**Source** — `/Users/mihai/dev/UBB/Semester5/ma/crud-project-mihaicrisan04`, branch `origin/native` (local branch `server` is identical for `server/`), dir `server/convex/`. ~1,360 lines across 29 TS files. Architecture: `@convex-dev/crons` component fires internal actions in `tranzy/` (one per GTFS entity), each fetches from the Tranzy API (`tranzyFetch` in `tranzy/lib.ts` — env-driven base URL/key/agency headers) and hands the payload to an upsert `internalMutation` in the matching root file (`vehicles.ts`, `routes.ts`, …) that returns `{ inserted, updated }` stats. Validators in `validators/` mirror the API contract (`v.union(type, v.null())` — the API sends explicit nulls; mutations convert null → `undefined`). Public reads in `queries.ts`, deviceId favorites in `favorites.ts`, one-shot action wrappers for the Swift client in `actions.ts`, runtime cron registration helpers in `cronManager.ts`.

**Target** — `packages/backend/` (`@busu/backend`): `convex/schema.ts` already ported (identical to source minus `todos`), `convex/auth.config.ts` scaffolded for Clerk (untouched by this plan), `package.json` with `dev`/`deploy`/`typecheck` scripts. No Convex deployment linked yet (no `.env.local`). Turbo has `dev` and `typecheck` tasks; biome at the root.

Note: the backlog draft referenced `ARCHITECTURE_DEEP_DIVE.md` — that file doesn't exist on `origin/native`. The docs there (`ARCHITECTURE.md`, `CRONS_EXPLAINED.md`) don't discuss cron gating; the gating design below is new in this plan.

## Approach

Straight port, file-for-file, with small targeted fixes — the source backend works and the schema is already in place. Adaptations:

- **Drop** `todos.ts` (course artifact) and built-in `crons.ts` (empty `cronJobs()` shell; we only use the `@convex-dev/crons` component, registered at runtime).
- **Keep** `actions.ts` — it is *not* redundant: convex-swift has no one-shot query (only `subscribe`/`mutation`/`action`), so these wrappers are the Swift client's only way to do non-subscription reads. Verify this against the current convex-swift API during the iOS port; delete then if it has grown one-shot queries.
- **Keep** `initShapes.ts` (manual bulk import, 5000/batch insert-only) and the daily `fetchShapes` cron (500/batch, index-lookup upserts).
- **Fix** `routeByShortName` to use a new `by_short_name` index on `routes` instead of a full-table scan + `find` (one index added to the scaffolded schema).
- **Trim `cronManager.ts`** while porting: the seven copy-pasted `if (await crons.get(...) === null) register(...)` blocks become one loop over a flat schedule table (each entry: name, interval, fn handle). Keep `registerAllSyncCrons`, `registerRealtimeCrons`, `registerStaticDataCrons`, `listAllCrons`, `deleteAllSyncCrons`; add `deregisterRealtimeCrons` for the gating below.
- bun not pnpm; biome formatting; keep the per-sync `console.log` stats (useful in the dashboard logs), drop the banner-style logging in `initShapes`.

### Realtime crons: 20s, gated on client activity (decided 2026-06-12)

Source intervals stay as-is — vehicles + trips every **20s**, routes 2min, stops/stopTimes 1h, shapes/agencies daily — but the two realtime crons only run while a client is actually watching. Always-on 20s would be ~8,640 fires/day (well past the 1M function-calls/month Convex free tier for zero users); gated, the idle cost is just the static crons (~50 fires/day).

Design (new `activity.ts` + one schema table):

- `clientActivity` table — singleton doc `{ lastSeenAt: v.number() }`.
- `heartbeat` public mutation — upserts `lastSeenAt = Date.now()`; if the realtime crons aren't registered (`crons.get` returns null), registers them at 20s. Client calls it on app-foreground and every ~60s while active.
- Self-disarm — `fetchVehicles`/`fetchTrips` first read `lastSeenAt` (internal query); if idle longer than `IDLE_MS = 5 * 60_000`, call `internal.cronManager.deregisterRealtimeCrons` and return without fetching. Both actions may race to deregister; delete is try/catch'd like in `deleteAllSyncCrons`.
- Static crons stay always-on (registered once via `registerStaticDataCrons`) — they're cheap and keep routes/stops fresh for cold app-opens.
- Heartbeat interval (60s) ≪ idle threshold (5min), so an active client never lets the crons lapse; runtime registration via the crons component is what makes this possible without deploys — that's why we keep it over static `cronJobs()`.

The iOS port must wire `heartbeat` into the app lifecycle — noted in `backlog/port-ios-app.md`.

## Implementation steps (commit-sized)

1. **Component wiring** — add `@convex-dev/crons` to `@busu/backend`, port `convex.config.ts`, `bun install` at root, `bunx convex dev --once`/codegen so `_generated` picks up the component (`_generated` is committed in this repo). Stage `package.json` + `bun.lock` together.
2. **Schema** — add `.index("by_short_name", ["routeShortName"])` to `routes` and the `clientActivity` table.
3. **Fetch plumbing** — port `validators/` (7 files) and `tranzy/lib.ts` verbatim.
4. **Sync layer** — port `tranzy/{vehicles,trips,routes,stops,stopTimes,shapes,agencies,initShapes}.ts` and root upsert mutations `{vehicles,trips,routes,stops,stopTimes,shapes,agencies}.ts`.
5. **Public API** — port `queries.ts` (switch `routeByShortName` to the index), `favorites.ts`, `actions.ts`.
6. **Cron manager + gating** — port `cronManager.ts` rewritten as the loop described above (realtime at 20000ms) plus `deregisterRealtimeCrons`; add `activity.ts` (`heartbeat`, internal `lastSeen` query); wire the idle check into `fetchVehicles`/`fetchTrips`.

Each step should pass `bun run typecheck` + `bun run lint`. Load the official `convex` skill before writing the code.

**Runbook after merge (user-driven, not commits):**
- First `bunx convex dev` in `packages/backend` is interactive (creates/links the dev deployment) — user runs it.
- `bunx convex env set TRANZY_API_BASE_URL / TRANZY_API_KEY / TRANZY_AGENCY_ID` (agency 2 = CTP Cluj) on the dev deployment — user supplies the key (never read from `.env*`).
- One-off `initShapes` from the dashboard to bulk-load shapes, then `registerStaticDataCrons`. Realtime crons arm themselves on the first `heartbeat`.

## Risks / edge cases

- **`stopTimes` (and to a lesser degree `trips`) upserts `.collect()` the whole table and run as one unbatched mutation.** Convex caps a mutation at 16,384 docs read / 8,192 written; a full city's `stop_times` may exceed that once the table is populated. It worked in the uni deployment, so port as-is — but if the hourly sync starts failing on limits, batch it exactly like `shapes` (chunked action → index-lookup mutation). Treat as a known follow-up, not a blocker.
- **Vehicle identity is `label`** (`updateVehicles` matches on it) — quirky but matches the API behavior; don't "fix" during the port.
- **Realtime data goes stale while crons are disarmed** — by design; the first heartbeat re-arms them, so a fresh app-open sees ≤20s-old data within one tick. Static crons keep everything else current.
- **Static crons still run 24/7 on the dev deployment** — cheap, but run `deleteAllSyncCrons` when pausing work on the project.
- Tranzy API failures throw inside the actions; the cron component just runs again next tick. Acceptable — no retry logic needed.
- `agencies.agencyId` is `v.union(v.number(), v.string())` in the schema — the API is inconsistent here; validators already handle it.

## Decisions (review, 2026-06-12)

1. Realtime cadence stays **20s from day one**, made affordable by the activity gating — folded into this plan (was originally proposed as a deferred follow-up).
2. CI typecheck/lint gates are out of scope — captured separately in `backlog/ci-checks.md`.

## Testing plan

> Verified 2026-06-12 on a local anonymous deployment (`CONVEX_AGENT_MODE=anonymous`): typecheck/lint clean, push clean, favorites round-trip, indexed routeByShortName, and the full gating cycle (idle skip → heartbeat arms 20s crons → ticks pass the gate → self-disarm 5min after last heartbeat, static crons untouched). Live data too, with the TRANZY_* env vars copied from the uni project's deployment: 420 vehicles / 168 routes ingested, queries return live positions, routeByShortName("25") resolves via the index. Still pending: the cloud dev deployment runbook above (user-driven).

- `bun run typecheck` and `bun run lint` clean at every step.
- `bunx convex dev` runs clean with the component installed.
- From the dashboard (dev deployment): run each `tranzy/*` fetch action once manually; tables fill with plausible counts (routes ≈ dozens, stops/trips ≈ thousands, shapes ≈ tens of thousands via `initShapes`).
- `queries.vehicles` returns live positions that change between runs; `queries.stopsForTrip` returns an ordered stop list for a real `tripId`.
- `favorites.add` → `list` → `isFavorite` → `remove` round-trip with a dummy deviceId.
- **Gating round-trip**: `registerStaticDataCrons` → `listAllCrons` shows 5; run `heartbeat` → shows 7 and vehicle positions start updating every 20s; stop heartbeating → within ~5–6 min the realtime crons self-remove (`listAllCrons` back to 5, logs show the disarm).

# packages/backend — AGENTS.md

Convex backend on two self-hosted instances (dev and prod, `infra/README.md`). Syncs live GTFS data from Tranzy (`convex/tranzy/`) and timetables scraped from ctpcj.ro (`convex/ctp/`) on native crons (`convex/crons.ts`), and serves the iOS app, the Android app and the landing build.

## Verify

```bash
bun run typecheck      # tsc over convex/
bun run test           # vitest + convex-test, no deployment touched
mise run check         # repo-wide lint + typecheck + strings
```

## Deployments

- `bun run dev` / `bunx convex dev` push this checkout to the deployment `.env.local` points at, which is the shared **dev** instance. That's fine for iterating; another worktree doing the same overwrites you, so say in your report when you pushed.
- Merging to `main` deploys dev; prod only on Mihai's say-so. Every deploy command, including by hand when Actions is down, is in `infra/README.md` ("Deploying").
- Explicit target for one-off CLI commands: `./selfhost/env.sh dev bunx convex <cmd>` (admin keys in `~/.convex-selfhost/`, never print them). Anything through `env.sh prod` needs approval.
- `bunx convex codegen` is not local-only: it uploads the schema for analysis and stages new indexes on the deployment. Run it against dev only, and commit `convex/_generated` with the change.
- Env vars: update the 1Password item (`busu` tag) first, then `./selfhost/env.sh <env> bunx convex env set`. Never print values.

## Rules

- Keep schema and API changes additive. Released app builds keep calling the old API for months.
- Self-hosted SQLite: an index range read costs the **whole range**, retained versions and tombstones included. `.first()`, `.take(n)` and `.paginate()` bound the results, not the work. Bound every query by equality on a range that stays small after heavy churn (e.g. `eq("shapeId", id)`); never walk distinct keys with `gt(lastKey)` across a big table.
- Every public query in `convex/queries.ts` has a budget for documents read and KB sent, on a Cluj-sized network (`convex/budgets.test.ts`). A new query needs its line there. Over budget, look for a missing index or an unbounded range first; raise a number only when the feature needs the reads, and say why in the PR.
- Per transaction: 32k docs read, 16k written, 15 s of system time.
- Every write is a stored revision until the history window passes (dev 1 h, prod 6 h). Diff before writing high-churn rows (`mirrorRows`); don't add per-tick writes without checking the revision rate.
- Crons are native in `convex/crons.ts`; never register them at runtime.
- `tripRuns` stay 7 days and `etaErrors` 3 (`etaLearning.ts`); the history store keeps them forever (`packages/history`, BUSU-121). The nightly `eta-cleanup` only reaches 3 days past that: after more missed nights, or a shorter keep, drain the rest once with `convex run etaLearning:cleanup '{"olderBy": <ms>}'`.
- `POST /mcp` (`convex/http.ts`, `convex/mcp/`) is a public, read-only MCP server for AI assistants (BUSU-100): tools wrap the public queries, every answer carries the CTP attribution from `convex/city.ts`, calls are rate limited (`limits.ts`) and counted in PostHog when `POSTHOG_PROJECT_KEY` is set. A timetable change asks GitHub to rebuild the landing when `LANDING_DISPATCH_TOKEN` is set (prod only).
- `GET /live.json` (`convex/live.ts`) is the city-wide vehicle snapshot the landing's line pages poll through `busu-cluj.app/live.json` (BUSU-128). The CDN keeps it for 5 s (`CDN-Cache-Control`), so it must stay the same for every caller: no parameters (a query string gets a 400), no per-visitor data, and it never wakes the vehicle sync. It carries only vehicles running a trip (BUSU-129) and is rate limited (`limits.ts`) for callers going around the CDN (BUSU-130).
- Transit data: read `.claude/docs/transit-data-model.md` first (tables, canonical joins, what the apps subscribe to). Cluj timetables are not in Tranzy: they come from the ctpcj.ro CSVs (`convex/ctp/`, scraped hourly).

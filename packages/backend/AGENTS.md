# Busu backend

Read `.claude/docs/transit-data-model.md` first. Keep schemas and APIs additive because shipped clients run for months. Register native crons in `convex/crons.ts`.

Run `bun run typecheck`, `bun run test` and root `mise run check`. Target CLI commands explicitly with `./selfhost/env.sh dev bunx convex <cmd>`. Report shared dev pushes. Codegen uploads schema and stages indexes, so run on dev only and include `convex/_generated`. Mihai maintains secret values in 1Password. For an environment change requiring a new value, have him update that record first. Production operations follow root rules and `infra/README.md`.

## Storage

- SQLite reads the entire index range including tombstones and retained versions. Even first, take and paginate only bound results. Use narrow equality ranges such as `eq("shapeId", id)`. Avoid walking distinct keys with `gt(lastKey)`.
- Each transaction allows 32k reads, 16k writes and 15 seconds of system time. Diff high-churn rows before writing (mirrorRows). Check revision rates because dev retains one hour and prod six.
- Keep tripRuns seven days and etaErrors three. Nightly cleanup reaches three extra days. After longer gaps or shortened retention, plan a one-off `etaLearning:cleanup` with olderBy in ms. History retains both indefinitely.

## Public contracts

- Keep POST /mcp read-only, rate limited and attributed to CTP via `convex/city.ts`. Timetable changes can trigger landing rebuilds on prod.
- GET /live.json caches for five seconds across users. Reject query strings with 400, include only vehicles running trips, avoid caller-specific data and never wake sync. Retain origin rate limits.

Every public query in `convex/queries.ts` has a budget for documents read and KB sent, on a Cluj-sized network (`convex/budgets.test.ts`). A new query needs its line there. Over budget, look for a missing index or an unbounded range first; raise a number only when the feature needs the reads, and say why in the PR.

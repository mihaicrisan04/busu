# packages/history — AGENTS.md

The ETA history store (BUSU-121): a bun CLI on mihais-box that pulls `tripRuns`, `etaErrors` and `etaAccuracyDaily` from prod Convex into DuckDB and archives closed weeks as Parquet to R2. How it runs, installs and alerts: `infra/history/README.md`. Prod's side is `history:page` in `packages/backend/convex/history.ts`.

## Verify

```bash
bun test               # pull and archive against an in-memory DuckDB, no deployment touched
bun run typecheck
HISTORY_DB=/tmp/h.duckdb CONVEX_URL=https://api.dev.busu-cluj.app CONVEX_ADMIN_KEY_FILE=~/.convex-selfhost/dev-admin-key bun src/cli.ts pull   # against dev, over the tailnet
```

## Rules

- Columns live in `src/store.ts` (`TABLES`). A new Convex field needs its column there; an unknown field is dropped, not an error. Changing a column type on the box needs a migration, since `create table if not exists` won't alter it.
- Prod reads stay bounded: every `history:page` call has both ends of its `_creationTime` window set (`PLANS` in `src/pull.ts`). Never ask for an open-ended range on a big table.
- Pulls are idempotent: rows are keyed by Convex `_id`, so a re-pulled page is ignored. Keep it that way.

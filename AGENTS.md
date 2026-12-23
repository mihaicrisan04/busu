# Busu Cluj

Before editing, read the area's AGENTS.md under `apps/`, `packages/` or `infra/`. Workflow changes also use `infra/AGENTS.md`. Look up transit joins in `.claude/docs/transit-data-model.md`. Cluj timetables come from ctpcj.ro, live vehicles from Tranzy. Keep city facts centralized per app and providers configurable.

Use `working-with-plans` for Linear (BUSU), `busu-cluj-conventions` for branches and PRs, `busu-design` for visuals, `copywriting` for user-facing text and `release` for shipping. Keep media in the shared iCloud `assets/` outside git (`docs/media.md`).

## Verify and deploy

- Use Bun, `mise run worktree:setup` in a fresh worktree and `mise run check` for JS/TS. Follow `verify-busu` for runtime checks.
- `bun dev` and Convex dev overwrite the shared dev deployment. Push there only when needed and report it. Merging to main can deploy dev and the public landing site.
- Direct requests authorize the specified action without reconfirmation. Production backend commands (including admin queries, codegen, deploy workflows and writes) and key rotation or deletion require explicit scope. Public landing reads are fine. See `infra/README.md` and `busu-prod-server` for operations.
- Keep secret files closed, including local.properties and keystore.properties. List names only.

## Hit every surface

Report what applies to each user-facing change.

- Check both apps or name the other platform's follow-up issue. Cover RO and EN.
- Check every relevant entry point (map, search, favourites, schedules, Settings) and reverse state (remove, disable, deny).
- Check backend compatibility with both apps and landing. Include generated Convex files.
- Update privacy, help, store listings and What's New when data collection, permissions or contacts change.

Use `investigate-user-report` for individual rider reports and store reviews.

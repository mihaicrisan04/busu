# AGENTS.md

Busu Cluj — real-time public transport for Cluj-Napoca: live vehicles from the Tranzy API (GTFS), timetables scraped from ctpcj.ro. Native iOS (SwiftUI) and Android (Kotlin + Compose) apps on a self-hosted Convex backend, plus the busu-cluj.app landing site. Shipped: iOS on the App Store, Android on Google Play. No accounts (Clerk is deferred). The core app is free; Busu+ (widgets, the lock screen, app icons: yearly, monthly or lifetime through RevenueCat, BUSU-16) shipped in 1.3.

## Start here

Every area has its own `AGENTS.md` with its rules, commands and verify loop. **Before changing anything under a folder below, read that folder's `AGENTS.md`**: Claude Code loads it by itself when it reads files there, Codex only when it starts inside the folder.

| Folder | What | Area doc |
|---|---|---|
| `apps/ios` | SwiftUI app, XcodeGen (`project.yml`; the `.xcodeproj` is generated and gitignored) | `apps/ios/AGENTS.md` |
| `apps/android` | Kotlin + Compose + Mapbox, pure Gradle (versions in `gradle/libs.versions.toml`) | `apps/android/AGENTS.md` |
| `packages/backend` | Convex functions, schema, sync from Tranzy and ctpcj.ro | `packages/backend/AGENTS.md` |
| `packages/history` | ETA history store: pulls runs and errors from prod into DuckDB on mihais-box, Parquet to R2 | `packages/history/AGENTS.md` |
| `apps/landing` | Astro + Tailwind 4, busu-cluj.app on a Cloudflare Worker (timetables at `/orar`, `status.json`) | `apps/landing/AGENTS.md` |
| `apps/composer` | Playwright WebKit image composer: store shots, social posts and emails | `apps/composer/AGENTS.md` |
| `infra` | Self-hosted Convex: prod on the vps (Dokploy), dev on mihais-box (tailnet only); deploy flow, restore; rules for `.github/workflows` too | `infra/AGENTS.md` |
| `docs` | Canonical, tool-neutral docs: `design.md` (brand contract), `copy.md` (RO/EN voice), `media.md`, `app-status.md`, `app-store/`, `play-store/`, `compliance/` | — |
| `releases` | One `x.y.z.yml` per version: the notes every store and the changelog read | `release` skill |
| `scripts` | Repo-wide checks (`check-strings`, `check-permissions`, `check-listings`, `check-docs`, `check-constants`), the release CLI and the What's New feed (`whats-new`) | — |
| `.claude/docs` | Agent reference: `transit-data-model.md`, `design-ios.md`, `stack-decisions.md`, `convex-db-bloat-investigation.md` (the 2026-10 Convex database incident) | — |
| `.agents/skills` | Repo skills (Claude sees them through `.claude/skills` symlinks) | table below |

Root config: `mise.toml` (tools + every task, `mise tasks` lists them), `t3.json` (T3 Code worktree setup), `plugbay.toml` (MCP servers for this repo: xcodebuild, convex, posthog, betterstack, sentry, and busu-dev, the app's own MCP server on the dev backend; linear, paper and pencil come from `~/dev/personal/plugbay.toml`, all on the personal account), `turbo.json`, `biome.json`.

## Skills

Load the matching skill before the work (Claude: Skill tool; Codex: read `.agents/skills/<name>/SKILL.md`).

| Skill | When |
|---|---|
| `working-with-plans` | starting, planning, resuming or closing out any non-trivial piece of work (Linear) |
| `busu-cluj-conventions` | any commit, branch or PR |
| `ios-dev-loop` | debugging `apps/ios` without Xcode: failed builds, logs, data that doesn't show up |
| `verify-busu` | proving a change on the running apps: which surface it needs, reaching each screen and state, evidence for both platforms, cleanup |
| `investigate-user-report` | a rider says something is wrong: a review, an email, a message; "is it only them?" |
| `release` | cutting, building, uploading or submitting a release, hotfixes, "what's ready to ship" |
| `app-status` | maintenance windows and forced updates via `busu-cluj.app/status.json` |
| `busu-prod-server` | the Hetzner vps running Convex: health, hcloud, alerts, OOMs, backups hurting prod |
| `busu-design` | any design work: routes to the brand contract and the surface's guidance |
| `busu-social-content` / `busu-social-design` | what to post / how posts look and render |
| `busu-email` | writing or sending an email to users (Resend broadcasts) |
| `copywriting` | writing or reviewing any user-facing copy, RO and EN: app strings, landing, store listings, release notes, posts |
| `swiftui-expert-skill`, `mapkit` (vendored) | SwiftUI views and state, maps and location |

## Commands

```bash
bun install                  # all JS workspaces (bun, NEVER npm/pnpm/yarn)
bun dev                      # turbo: landing dev server + convex dev (pushes this tree to the shared DEV backend)
mise run check               # lint, typecheck, tests, RO/EN strings, iOS permissions — run before ending any JS/TS task
mise run worktree:setup      # fresh worktree: bun install, xcodeproj, env files + android local.properties, assets link (--no-install / --no-xcode skip the slow parts)
mise tasks                   # everything else; per-area commands are in each area's AGENTS.md
```

## Facts and conventions

- **Plans-first, in Linear**: every plan, backlog item and its status is a Linear issue in team `Busu Cluj` (key `BUSU`, `linear` MCP server). `BUSU-12` anywhere in the repo means that issue. No plan files in the repo; `.claude/scratch/` is for throwaway local notes (`working-with-plans`).
- **Branches/PRs**: trunk-based, branch named after the issue (`busu-12` in it), PRs target `main`, say `Fixes BUSU-12`, and are squash-merged by Mihai (agents only through `mise run pr:self-merge`, for low-risk files); releases live on `release/x.y` branches and `vx.y.z` tags. Titles are conventional and plain: `fix(ios): favourites no longer jump when a bus arrives`. Details in `busu-cluj-conventions`.
- **Deploys**: merging to `main` deploys the dev backend and the landing site, when GitHub Actions runs. The prod backend only ships on Mihai's say-so: the manual workflow run, or by hand from a checkout when Actions is down (`infra/README.md`). Pushing to dev from a checkout (`bun dev`, `convex dev`) is fine. Flow, secrets and restore: `infra/README.md`.
- **Media is not in git.** `assets/` is a gitignored symlink to iCloud Drive "Busu Media" (`docs/media.md`), reference images included. Commit code, config, copy and docs only.
- **bun everywhere** for JS. Stage `package.json` + `bun.lock` together. Lint is biome (`bun run lint`), typecheck via turbo (`bun run typecheck`).
- Code style: clean and concise, minimal comments, no unnecessary abstractions, no backward-compat remnants.
- Build for options: features, cities and providers are added or swapped by config, not rewrites. One shared component per pattern; city facts (coordinates, timezone, ticketing, line prefixes) live in one place per app, never as new inline literals (BUSU-17).
- Verify with evidence: paste test/build output, don't assert success.

## Hit every surface

The most common gap here is a change that works where it was tested and is missing everywhere else. Before calling user-facing work done, walk this list and say which entries applied:

- **Both apps.** iOS and Android ship the same product. A feature or fix on one needs the other, or an explicit "android follows in <plan>".
- **Both languages.** Every string ships in RO and EN, in the app strings and on the landing page (voice: `docs/copy.md`).
- **Entry points.** A behavior reachable from the map is usually also reachable from search, favourites, the schedules sheet and Settings. Fixing one is not fixing the feature.
- **Backend contract.** A Convex schema or function change reaches both apps and the landing page; `_generated` is committed with it.
- **Reverse states.** A way in needs a way out and a way to see it: favourite/unfavourite, enable/disable, permission granted/denied.
- **Public copy.** New data collection, permissions or contact changes also touch the privacy policy, help page, store listing (`docs/app-store/listing.md`) and the release's What's New.

## Safety — NEVER without explicit user approval

- Anything against the **prod** backend: `convex deploy`, `convex env set`, `convex run`, codegen through `selfhost/env.sh prod`, the prod deploy workflow, data-mutating one-offs.
- Deleting or regenerating API keys (Tranzy, Mapbox, Sentry, PostHog, App Store Connect, Dokploy).
- Never read `.env*`, `local.properties`, `keystore.properties` or other secret files: list variable names only (`grep -o '^[A-Z_]*'`) and ask for values. Claude Code also enforces this with `.claude/hooks/guard.py`; Codex has no such hook, so the rule is on you.

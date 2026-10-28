# AGENTS.md

Busu Cluj — real-time public transport tracking for Cluj-Napoca (live GTFS data from the Tranzy API). Monorepo: native SwiftUI iOS app, Convex backend, Astro landing page (live on busu-cluj.app), future admin dashboard. Auth via Clerk; monetization TBD (Polar/StoreKit — see plans).

## Layout

```
apps/ios            SwiftUI app — XcodeGen (project.yml), .xcodeproj is generated+gitignored
apps/android        Kotlin + Compose + Mapbox — pure Gradle (no package.json), versions in gradle/libs.versions.toml
apps/landing        Astro + Tailwind 4 (live: busu-cluj.app)
apps/composer       Playwright WebKit image composer: App Store shots (src/store) and social posts (src/social)
packages/backend    Convex (schema, auth.config for Clerk; sync layer being ported)
apps/admin          (future) Next.js admin over Convex
```

## Commands

```bash
bun install                  # all JS workspaces (bun, NEVER npm/pnpm/yarn)
bun dev                      # turbo: landing + convex dev
mise run check               # lint + typecheck — run before ending any JS/TS coding task
mise run landing:deploy      # manual vercel prod deploy of apps/landing — only when asked (merges to main deploy it already)
mise run release:status      # what's unreleased, and whether backend/landing/notes are ready (release skill)
mise run app:status          # forced-update / maintenance switch (status.json); app:maintenance, app:min-version edit it — docs/app-status.md
mise run store:render        # compose App Store screenshots into assets/app-store/{ro,en} (store:preview to iterate)
mise run social:render       # render social posts for every platform into assets/social/<slug>/ (SLUG=<slug> for one; preview at /social)
mise run ios:generate        # project.yml -> xcodeproj (required after editing project.yml)
mise run ios:build           # simulator build — run to verify any iOS change compiles
mise run ios:run             # build + install + launch on simulator
mise run ios:device          # build + install + launch on the paired iPhone (DEVICE=<udid> to override)
mise run ios:archive         # release archive + upload to App Store Connect (build number = commit count)
mise run ios:format          # swiftformat + swiftlint --fix
mise run android:build       # debug APK — run to verify any Android change compiles
mise run android:test        # Android unit tests
mise run android:run         # install + launch on the running emulator (android:emulator boots one)
mise run worktree:setup      # fresh git worktree: bun install + xcodegen + copy .env files
cd packages/backend && bunx convex dev   # backend alone
gh workflow run backend-deploy.yml --ref main -f target=prod   # prod backend deploy — only when Mihai says so (merging to main deploys dev)
```

## Skills (Claude Code: load the relevant one before working)

| Skill | When |
|---|---|
| `working-with-plans` | starting, saving, or resuming any non-trivial piece of work |
| `busu-cluj-conventions` | writing any commit or PR, creating branches |
| `ios-dev-loop` | building/running/testing/debugging `apps/ios` — never open Xcode for routine work |
| `release` | cutting, building, uploading or submitting a release, hotfixes, "what's ready to ship" |
| `app-status` | maintenance windows and forced updates via `busu-cluj.app/status.json` |
| `busu-design` | any design work: routes to the brand contract and the surface's skill (iOS, web, social) |
| `busu-social-content` | what to post: formats, hooks, RO/EN copy, captions per platform |
| `busu-social-design` | how social posts look and ship: layouts, platform sizes, rendering, QA |
| `convex` (official) | writing any Convex function, schema, or component code |
| `clerk` (official) | Clerk auth integration work |
| `swiftui-expert-skill` | writing SwiftUI views/state management |

Reference docs in `.claude/docs/`: `stack-decisions.md` (why Clerk/Polar/XcodeGen/bun), `transit-data-model.md` (Tranzy/GTFS tables + canonical joins), `design-ios.md` (iOS idioms + component catalog); canonical brand contract at repo-root `docs/design.md` — read before UI work on any app. Path-scoped agent rules in `.claude/rules/`. Shipped plans archive: `.claude/docs/shipped/`.

## Facts and conventions

- **Plans-first**: research → plan md in `.claude/plans/` → implement later, possibly in another session (see `working-with-plans`).
- **Branches/PRs**: trunk-based — branches `mihai/short-kebab-slug`, PRs target `main` and are squash-merged; releases live on `release/x.y` branches and `vx.y.z` tags. PR and commit titles are conventional, plain language: `fix(ios): favourites no longer jump when a bus arrives`. PR bodies end with the model and harness that did the work (this repo opts in); commits never mention AI. Linear (team `BUS`) is not in use yet — skip ticket refs until it is.
- **Deploys**: merge to `main` deploys the dev backend and the landing site (busu-cluj.app ships from `main`); prod backend is a manual workflow run on Mihai's say-so. Flow, secrets and restore: `infra/README.md`; rules: `.claude/rules/deploys.md`.
- **Media is not in git.** `assets/` is a gitignored symlink to iCloud Drive "Busu Media" (`docs/media.md`); `mise run worktree:setup` creates it. Commit code, config, copy and docs only.
- **bun everywhere** for JS. Stage `package.json` + `bun.lock` together.
- `convex/_generated` is committed; refresh via `bunx convex dev`/`codegen`.
- Lint is biome (`bun run lint`); typecheck via turbo (`bun run typecheck`).
- Code style: clean and concise, minimal comments, no unnecessary abstractions, no backward-compat remnants.
- Build for options: keep things composable so features, cities and providers can be added or swapped by config, not rewrites. One shared component per pattern; city facts (coordinates, timezone, ticketing, line prefixes) live in one place per app, never as new inline literals (see `.claude/plans/backlog/multi-city.md`).
- Verify with evidence: paste test/build output, don't assert success.

## Hit every surface

The most common gap here is a change that works where it was tested and is missing everywhere else. Before calling user-facing work done, walk this list and say which entries applied:

- **Both apps.** iOS and Android ship the same product. A feature or fix on one needs the other, or an explicit "android follows in <plan>".
- **Both languages.** Every string ships in RO and EN, in the app strings and on the landing page.
- **Entry points.** A behavior reachable from the map is usually also reachable from search, favourites, the schedules sheet and Settings. Fixing one is not fixing the feature.
- **Backend contract.** A Convex schema or function change reaches both apps and the landing page; `_generated` is committed with it.
- **Reverse states.** A way in needs a way out and a way to see it: favourite/unfavourite, enable/disable, permission granted/denied.
- **Public copy.** New data collection, permissions or contact changes also touch the privacy policy, help page, store listing (`docs/app-store/listing.md`) and the release's What's New.

## Safety — NEVER without explicit user approval

- `convex deploy`, `convex env set`, `convex run` against **prod** (including the prod deploy workflow), or any data-mutating one-offs
- deleting/regenerating Clerk/Polar/Tranzy API keys
- Never read `.env*` or secret files — list variable names only (`grep -o '^[A-Z_]*'`), ask for values. (Also enforced by `.claude/hooks/guard.py` for Claude Code.)

# CLAUDE.md

Busu Cluj — real-time public transport tracking for Cluj-Napoca (live GTFS data from the Tranzy API). Monorepo: native SwiftUI iOS app, Convex backend, Next.js landing page, future admin dashboard. Ported and productized from a university project; auth via Clerk, monetization TBD (Polar/StoreKit — see plans).

## Skills (load the relevant one before working)

| Skill | When |
|---|---|
| `working-with-plans` | starting, saving, or resuming any non-trivial piece of work |
| `commits-and-prs` | writing any commit or PR, creating branches |
| `ios-dev-loop` | building/running/testing/debugging `apps/ios` — never open Xcode for routine work |
| `convex` (official) | writing any Convex function, schema, or component code |
| `clerk` (official) | Clerk auth integration work |
| `swiftui-expert-skill` | writing SwiftUI views/state management |

Reference docs: `.claude/docs/` (`stack-decisions.md` — why Clerk/Polar/XcodeGen/bun; `transit-data-model.md` — how the Tranzy/GTFS tables relate + the canonical joins, **read before touching transit data**; `design-system.md` — palette/type/spacing tokens + component catalog, **read before building iOS UI**). Shipped plans archive: `.claude/docs/shipped/`.

## Layout

```
apps/ios            SwiftUI app — XcodeGen (project.yml), .xcodeproj is generated+gitignored
apps/landing        Next.js 16 + Tailwind 4
packages/backend    Convex (schema, auth.config for Clerk; sync layer being ported)
apps/admin          (future) Next.js admin over Convex
```

## Commands

```bash
bun install                  # all JS workspaces (bun, NEVER npm/pnpm/yarn)
bun dev                      # turbo: landing + convex dev
bun run lint                 # biome check
bun run typecheck            # turbo typecheck
mise run ios:generate        # project.yml -> xcodeproj
mise run ios:build|run       # simulator build / launch (see ios-dev-loop skill)
cd packages/backend && bunx convex dev   # backend alone
```

## Conventions

- **Plans-first**: research → plan md in `.claude/plans/` → implement later, possibly in another session (see `working-with-plans`).
- **Linear**: team key `BUS`; branches `mihai/bus-123-slug`; `Fixes BUS-123` in PR bodies; `main` is protected — everything via PRs.
- **bun everywhere** for JS. Stage `package.json` + `bun.lock` together.
- `convex/_generated` is committed; refresh via `bunx convex dev`/`codegen`.
- Code style: clean and concise, minimal comments, no unnecessary abstractions, no backward-compat remnants.

## Safety — NEVER without explicit user approval

- `convex deploy`, `convex env set`, `convex run` against **prod**, or any data-mutating one-offs
- deleting/regenerating Clerk/Polar/Tranzy API keys
- Never read `.env*` or secret files — list variable names only (`grep -o '^[A-Z_]*'`), ask for values.

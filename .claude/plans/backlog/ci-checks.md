# CI: lint, typecheck and build gates

> **Status:** needs-shaping · **Updated:** 2026-09-25

## Goal

One GitHub Actions workflow that gates PRs into `develop`. There's no `.github/` today. Deferred on purpose (2026-09-25 audit): fine for now, pick up before the codebase or contributors grow.

## Prerequisite

- `mise run check` must be green. The 2026-09-25 audit found biome linting `assets/` and `apps/ios` files; that's being fixed on branch `mihai/biome-scope`.

## Proposed shape

A single `.github/workflows/ci.yml`, triggered on `pull_request` to `develop`/`main`, with path filters so each job only runs when its app changes:

1. **js** (ubuntu; `apps/landing/**`, `packages/backend/**`, root configs)
   - `oven-sh/setup-bun` pinned to `packageManager` in `package.json`
   - `bun install --frozen-lockfile` → `bun run lint` → `bun run typecheck` → `bun run build --filter=@busu/landing`
   - about 1 min; make it the required check on `develop`
2. **android** (ubuntu; `apps/android/**`)
   - `actions/setup-java` temurin 21 + `gradle/actions/setup-gradle` cache
   - `./gradlew :app:assembleDebug :app:testDebugUnitTest`
   - Mapbox token as a repo secret, never inline; about 4–6 min
3. **ios** (macos-15; `apps/ios/**`; not required at first)
   - `brew install xcodegen xcbeautify` → `xcodegen generate` → `xcodebuild build -scheme Busu -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO`
   - macOS minutes cost 10×, so filter paths strictly or use `workflow_dispatch` / an `ios` label
4. **no Convex deploys from CI**: prod deploys need explicit approval. Optionally check that the committed `_generated` is fresh.

## Open questions

- Pin mise's `bun = "latest"` to the same version as `packageManager` so local and CI match.
- What is `main` for? It's 234 commits behind `develop` and PR #7 is stale. Either fast-forward it at each store submission, or drop the split.
- Later: Vercel Git integration for landing PR previews, keeping prod deploys manual.

## Context

- Full audit notes: `.claude/scratch/audit-2026-09-25/06-landing-tooling.md` (CI proposal section)

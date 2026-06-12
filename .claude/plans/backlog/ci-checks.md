# CI: typecheck + lint gates

> **Status:** needs-shaping · **Updated:** 2026-06-12

## Goal

GitHub Actions workflow that runs `bun run typecheck` and `bun run lint` on every PR, required on protected `main` — before the backend/iOS ports grow the codebase.

## Notes

- bun + turbo are already the task runners; the workflow is mostly `bun install` + the two scripts
- decide: also `turbo build` for apps/landing? iOS build in CI (simulator, slow) — probably not yet
- split out of the transit-backend port plan during its review (2026-06-12)

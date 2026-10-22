---
name: busu-cluj-conventions
description: busu-cluj commit, branch and PR conventions (message style, branch naming, release flow, what to stage together). Load alongside the global `commit` skill whenever committing, branching, or opening/updating a PR in this repo.
---

# Commits & PRs

## Message style (commits and PR descriptions)

- Very concise, **bullet lists**.
- **No titles/headers** unless the PR is genuinely large/complex and needs them.
- Casual language, **very little uppercase** — only capitalize specific technical words (API, type/variable names, GTFS, etc.).
- No fluff, no unnecessary formality.
- **Never** add `Co-Authored-By` or any mention that the text was AI-generated.

## Branching

- `develop` is the integration branch; feature PRs target it. `main` is protected and only moves through a release PR from `develop`.
- Branch names: `mihai/short-kebab-slug`. Linear (team `BUS`) isn't in use yet — once it is, use its generated `mihai/bus-123-slug` names and `Fixes BUS-123` in the PR body.
- Small PRs over big ones.

## Releases

- Release PR `develop` → `main` titled `release x.y.z`; after merging, tag the merge commit `vx.y.z` so every store build maps to exact source.
- iOS builds: `mise run ios:archive` (build number = commit count, so uploads always go up). Keep `MARKETING_VERSION` fixed through a TestFlight beta; bump it only for the next store version.

## Staging rules

- **Dependency bumps: always stage `package.json` AND `bun.lock` together** in the same commit. Never one without the other.
- Same for `apps/ios/project.yml` and anything it implies — the `.xcodeproj` is gitignored, so `project.yml` IS the project; never commit a generated `.xcodeproj`.
- Run `bun run lint` (biome) before committing JS/TS; `mise run ios:format` before committing Swift.
- Only commit/push when explicitly asked.

## PRs

- Use the `gh` CLI for PR operations.
- Open feature PRs against `develop`.
- Keep the body to concise bullets per the style above.

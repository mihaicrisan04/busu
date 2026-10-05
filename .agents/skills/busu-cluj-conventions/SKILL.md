---
name: busu-cluj-conventions
description: busu-cluj commit, branch and PR conventions (message style, Linear-driven branch naming, what to stage together). Load alongside the global `commit` skill whenever committing, branching, or opening/updating a PR in this repo.
---

# Commits & PRs

## Message style (commits and PR descriptions)

- Very concise, **bullet lists**.
- **No titles/headers** unless the PR is genuinely large/complex and needs them.
- Casual language, **very little uppercase** — only capitalize specific technical words (API, type/variable names, GTFS, etc.).
- No fluff, no unnecessary formality.
- **Never** add `Co-Authored-By` or any mention that the text was AI-generated.

## Branching — Linear-driven

- `main` is the default branch. Never commit directly to it; all work goes through PRs.
- Tasks live in Linear (team key `BUS`). Branch names use Linear's generated format:
  `mihai/bus-123-short-kebab-description`
- Mention the ticket in the PR body with a magic word so Linear auto-links and auto-transitions: `Fixes BUS-123`.
- One ticket per branch/PR where possible; small PRs over big ones.

## Staging rules

- **Dependency bumps: always stage `package.json` AND `bun.lock` together** in the same commit. Never one without the other.
- Same for `apps/ios/project.yml` and anything it implies — the `.xcodeproj` is gitignored, so `project.yml` IS the project; never commit a generated `.xcodeproj`.
- Run `bun run lint` (biome) before committing JS/TS; `mise run ios:format` before committing Swift.
- Only commit/push when explicitly asked.

## PRs

- Use the `gh` CLI for PR operations.
- Open PRs against `main`.
- Keep the body to concise bullets per the style above.

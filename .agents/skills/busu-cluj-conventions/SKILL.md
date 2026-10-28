---
name: busu-cluj-conventions
description: busu-cluj commit, branch and PR conventions (conventional titles, message style, branch naming, release flow, what to stage together). Load alongside the global `commit` skill whenever committing, branching, or opening/updating a PR in this repo.
---

# Commits & PRs

## Titles (PRs and commits)

Conventional commit format, plain language: `type(scope): what changes, told as the outcome`.

- **types**: `feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `chore`, `revert`
- **scopes**: `ios`, `android`, `mobile` (ios + android together), `backend`, `landing`, `composer` (store shots + social posts), `admin`, `plans`, `ci`, `dev` (tooling, mise, agent setup). Omit the scope only when a change truly spans everything.
- Describe the behavior a user or dev now sees, not the edit: `fix(ios): favourites no longer jump when a bus arrives`, not `fix(ios): update FavouritesView sort`.
- Lowercase after the colon except proper nouns and technical names (GTFS, API, App Store, PostHog); no trailing period.
- Commits inside a PR follow the same format.

```text
feat(android): schedules and search catch up with ios
fix(backend): scraped stop names drop their CSV quotes
fix(ios): permission explainers always lead to the system prompt
docs(plans): v2 features backlog
chore(dev): worktrees run setup on create
```

## PR body

- Lead with the problem in a sentence or two, then what changed and why, as short bullets.
- End with a **verification** line: what you actually ran or checked (build, test, device) and the result. Say what you couldn't check. "builds" alone isn't enough for behavior changes.
- UI changes need before/after screenshots (simulator/emulator), a short recording when motion matters. Upload them to the PR; never commit PR-only assets.
- No headers unless the PR is large enough to need structure; then use `problem` / `change` / `verification`.
- End with the model and harness that did the work, t3code style: `Made with Claude Opus 5.5 in Claude Code (T3 Code).` This repo opts in to that line; it overrides the global no-AI-mention rule for PR bodies only.

## Message style

- Very concise, casual, **very little uppercase** — only capitalize specific technical words (API, type/variable names, GTFS, etc.).
- No fluff, no unnecessary formality.
- Commits: **never** add `Co-Authored-By` or any AI mention. The model/harness line belongs only at the end of PR bodies.

## Branching

Trunk-based, like t3code: `main` is the only long-lived work branch.

- Every PR targets `main` and is squash-merged, so the PR title becomes the one commit on `main`. Merging is Mihai's call.
- Branch names: `mihai/short-kebab-slug`. Linear (team `BUS`) isn't in use yet — once it is, use its generated `mihai/bus-123-slug` names and `Fixes BUS-123` in the PR body.
- One request is one PR. Small PRs over big ones.

## Releases

The step-by-step runbook (status, release PR, tag, builds, submission, hotfixes) is the `release` skill. The rules:

- One version for both apps: `MARKETING_VERSION` (`apps/ios/project.yml`) and `versionName` (`apps/android/app/build.gradle.kts`) always move together (`mise run release:bump`).
- `main` carries the **next** version. Right after `vx.y.0` is tagged, `chore(release): main moves to x.(y+1).0` bumps it, so builds from `main` never land on a version App Store Connect has closed.
- A release is a `chore(release): x.y.0 notes` PR with `releases/x.y.0.yml`. After it merges and QA passes, cut `release/x.y` from that commit and tag it `vx.y.0`. Store builds come only from tags, so every build maps to exact source.
- Hotfix: fix it on `main` first (normal PR), then `git cherry-pick -x` onto `release/x.y`, bump the patch there in a `chore(release): x.y.z` commit and tag `vx.y.z`. Release branches never merge back.
- iOS builds: `mise run ios:archive` from a checkout of the tag (build number = commit count, so uploads always go up).

## Staging rules

- **Dependency bumps: always stage `package.json` AND `bun.lock` together** in the same commit. Never one without the other.
- Same for `apps/ios/project.yml` and anything it implies — the `.xcodeproj` is gitignored, so `project.yml` IS the project; never commit a generated `.xcodeproj`.
- Run `bun run lint` (biome) before committing JS/TS; `mise run ios:format` before committing Swift.
- Only commit/push when explicitly asked.

## PRs

- Use the `gh` CLI for PR operations.
- Open PRs against `main`; squash-merge with `gh pr merge --squash` once Mihai says so.

---
name: busu-cluj-conventions
description: busu-cluj commit, branch and PR conventions (conventional titles, message style, branch naming, Linear references, what to stage together). Load alongside the global `commit` skill whenever committing, branching, or opening/updating a PR in this repo.
---

# Commits & PRs

## Titles (PRs and commits)

Conventional commit format, plain language: `type(scope): what changes, told as the outcome`.

- **types**: `feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `chore`, `revert`
- **scopes**: `ios`, `android`, `mobile` (ios + android together), `backend`, `landing`, `composer` (store shots + social posts), `ci`, `dev` (tooling, mise, agent setup), `release`. Omit the scope only when a change truly spans everything.
- Describe the behavior a user or dev now sees, not the edit: `fix(ios): favourites no longer jump when a bus arrives`, not `fix(ios): update FavouritesView sort`.
- Lowercase after the colon except proper nouns and technical names (GTFS, API, App Store, PostHog); no trailing period. Commits inside a PR follow the same format.

```text
feat(android): schedules and search catch up with ios
fix(backend): scraped stop names drop their CSV quotes
chore(dev): worktrees run setup on create
```

## PR body

- The problem in a sentence or two, then what changed and why as short bullets. Headers (`problem` / `change` / `verification`) only for large PRs.
- A **verification** line: what you actually ran or checked and the result, and what you couldn't check. "builds" alone isn't enough for behavior changes. UI changes get before/after screenshots uploaded to the PR, never committed.
- Three optional sections, each only when it has something to say. A small fix needs none of them:
  - **behaviour changes to sign off**: what users have today → what they get now, for anything removed, moved or with a new default. Mihai reads this one first, so a change that isn't listed is a change he didn't approve.
  - **edge cases**: `case: how it was checked → result`, one line each. "How" is a test, a simulator, a phone, or "read in code". Cover AGENTS.md's "Hit every surface" entries that apply.
  - **not tried**: platforms, devices or states nobody has run this on.
- Report flaky tests with counts, on `main` too: "fails 3 of 16 on main, 7 of 16 here".
- An approach you measured and dropped gets one line with the number, so nobody tries it again.
- Lists, not tables or `<details>`: the body becomes the squash commit's message.
- `Fixes BUSU-123` when the PR finishes the issue, `Refs BUSU-123` for a partial step. Before merging, note in the issue what shipped and open new issues for leftovers.
- Last line: the model and harness that actually did the work, `Made with <model> in <harness> (T3 Code).` (e.g. `Made with GPT-6.1 Sol in Codex (T3 Code).`). This repo opts in to that line; it overrides the global no-AI-mention rule for PR bodies only. Commits never mention AI and never carry `Co-Authored-By`.

Style: very concise, casual, very little uppercase.

## Branching

- Trunk-based: every PR targets `main` and is squash-merged (`gh pr merge --squash`), so the PR title becomes the commit. Merging is Mihai's call, with one exception below.
- **Low-risk PRs an agent may merge itself**: once Mihai has asked for the PR and its checks are done, run `mise run pr:self-merge <n>`. If it says the PR qualifies, `--confirm` merges it; then say so, with the link. If it says no, the PR waits for Mihai: never split a PR, retarget it or merge another way to get around it. What qualifies is in `scripts/lib/self-merge.ts`: internal docs, composer sources and new test files. Nothing that reaches riders, goes to prod or sets the rules for agents, that file included.
- Branch name: the one Linear generates for the issue (`gitBranchName`, "Copy git branch name"), e.g. `mihai/busu-123-short-slug`. Without an issue: `mihai/short-kebab-slug`.
- One request is one PR. Small PRs over big ones.
- Releases, tags, hotfixes and version bumps: the `release` skill.

## Staging

- Stage `package.json` and `bun.lock` together, always.
- `apps/ios/project.yml` is the project; never commit a generated `.xcodeproj`.
- `bun run lint` before committing JS/TS, `mise run ios:format` before committing Swift.
- Only commit or push when asked.

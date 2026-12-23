---
name: busu-cluj-conventions
description: Busu branches, commits and PRs. Use with the global commit skill.
---

# Busu contributions

- Use Linear's `gitBranchName` or `mihai/short-slug` without an issue. One PR per request, targeting main for squash merge. See `release` for release branches and hotfixes.
- Use conventional outcome titles such as `fix(ios): favourites no longer jump when a bus arrives`. Types are feat, fix, refactor, perf, test, docs, chore and revert. Scope by ios, android, mobile (both), backend, landing, composer, ci, dev or release unless repo-wide. Lowercase except proper names, no trailing period or AI attribution.
- Keep the PR brief. Include actual verification, gaps, attached before/after UI screenshots and `Fixes BUSU-123` for complete work or `Refs BUSU-123` for partial work.
- Pair package.json with bun.lock. Follow `apps/ios/AGENTS.md` for tracked Xcode exceptions. Run `bun run lint` for JS/TS and `mise run ios:format` for Swift before committing.
- Commit, push, open or merge only as requested. A direct request suffices.

Use lists in PR bodies because they become squash messages. When applicable lead with behavior changes needing sign-off (old → new), then edge cases with evidence and untested states. Give flaky counts on both branches and measurements for discarded approaches.

For an authorized low-risk merge use `mise run pr:self-merge <n>` and only add `--confirm` if eligible. Respect refusals. Never split, retarget or bypass the check.

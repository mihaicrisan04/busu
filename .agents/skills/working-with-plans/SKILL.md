---
name: working-with-plans
description: The talk-research-plan-then-implement-later workflow used in this repo. Every plan, backlog item and its status lives in Linear (team Busu Cluj, key BUSU); there are no plan files in the repo. Use when starting a new piece of work, when asked to plan or research something, when saving a plan, when picking up a BUSU issue to implement, or when closing work out after a PR.
---

# Working with plans

We separate **planning** from **implementing**. We talk through a problem, research it, and write a detailed plan. Later — possibly a different session or agent — we pick that plan up and implement it. A plan must carry enough detail to resume cold, with no memory of the conversation that produced it.

## One source of truth: Linear

Team **Busu Cluj**, key **BUSU**, through the `linear` MCP server (Claude and Codex both have it through plugbay). A plan **is** a Linear issue: a short summary at the top of the description, then a `## Plan` section with the full body. `BUSU-12` anywhere in the repo, a commit or a PR means that issue.

- No plan files in the repo. `.claude/plans/` is gone on purpose; don't recreate it.
- `.claude/scratch/` (gitignored, this machine only) is for throwaway notes while researching. Anything worth keeping goes into the issue before the session ends.
- `.claude/docs/shipped/` is the frozen archive of plans from before Linear (2026-10-29). Read it for history; never add to it.
- Big research that would drown an issue goes in a Linear document linked from the issue, not in the repo.

| Status | Means |
|---|---|
| Backlog | captured, still needs shaping or input |
| Todo | shaped and approved, nothing left to decide |
| In Progress | being implemented |
| In Review | PR open (the GitHub integration moves it) |
| Done / Canceled | merged / dropped or superseded |

Labels: one or more `Area` labels (`ios`, `android`, `backend`, `landing`, `composer`, `ci`, `dev`, the commit scopes), a type (`Feature`, `Bug`, `Improvement`) when it helps, and `Needs decision` while it waits on Mihai. Use relations (`blocks`, `related to`) instead of prose links.

## Lifecycle

1. **Capture**: search Linear first, the work may already be scoped. Otherwise create an issue in Backlog.
2. **Plan**: write the plan into the issue description. Open questions get the `Needs decision` label until answered. Approved → Todo.
3. **Implement** on the issue's branch (the name Linear generates, `busu-cluj-conventions`); move the issue to In Progress. The PR body says `Fixes BUSU-12` (or `Refs BUSU-12` for a partial step).
4. **Close out before merge**: update the issue with what actually shipped and anything that changed from the plan. Leftovers become new issues linked with `related to`. Merging moves the issue to Done.

## What a plan must contain

- **Goal** and a one-paragraph problem statement.
- **Context**: the relevant files, modules, and current behavior, with repo paths.
- **Approach**: the chosen design and *why*, plus alternatives considered and rejected.
- **Step-by-step implementation** broken into commit-sized chunks (checkboxes work).
- **Edge cases, risks, open questions.**
- **Testing plan**: how to verify (build, tests, device).
- Convert relative dates to absolute (e.g. "next week" → the actual date).

## Conventions

- Issue titles say the outcome, like PR titles: "Android language picker can stay in English", not "Fix locale".
- Don't put plan detail in `AGENTS.md` or code comments; point at the issue id instead.
- Media for a plan (screenshots, references) lives in `assets/` (iCloud, `docs/media.md`) or is uploaded to the issue, never in git.

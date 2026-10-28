---
name: release
description: Ship a Busu version end to end (iOS, Android, landing, Convex backend), from "what's unreleased" to store submission and the follow-ups after approval. Use when Mihai asks to cut, prepare, ship, tag, upload or submit a release, start a hotfix, or asks what's ready to release.
---

# Releasing Busu

One version for both apps, built from a tag. The agent drives every step; Mihai approves the outward-facing ones (⛔). His go for one step never covers the next. The pipeline plan behind this is `.claude/plans/active/release-pipeline.md`; branch and tag rules are in `busu-cluj-conventions` → Releases.

## 0. Where things stand

```bash
mise run release:status
```

It shows:

- the version in this checkout and the last tag on `main`;
- whether `releases/<version>.yml` exists;
- the commits since the last tag;
- whether prod Convex is behind `main` (`deployed/prod` vs `packages/backend/convex`);
- landing changes and what `status.json` serves;
- the latest CI run on `main` and the open PRs.

Read it before proposing anything.

## 1. Scope and version

- **Minor** (`x.y.0`) for anything cut from `main`. **Patch** (`x.y.z`) only for a hotfix on `release/x.y` (see the end).
- List the PRs since the last tag with what users would notice. Mihai decides what's in: unmerged PRs either merge first or wait for the next version.
- Start `.claude/plans/active/release-x.y.md` from [release-plan-template.md](release-plan-template.md), with the scope table and the QA list for this release.

## 2. Release PR

On a branch `mihai/release-x.y.z` from `origin/main`:

```bash
mise run release:bump x.y.z    # MARKETING_VERSION + versionName, and a releases/x.y.z.yml skeleton
```

Write the notes in `releases/x.y.z.yml`. The landing build fails until they're there.

- **What goes in:** user-visible changes only, 4–9 bullets per language, most noticeable first. Backend, CI and refactors stay out.
- **Voice:** Mihai's, in the first-person singular ("îți spun", "I"). In Romanian, "reminder", never "memento"; "Busu e gratuită". RO can carry a bullet EN doesn't need (e.g. "Setările sunt acum complet în română").
- **Quote** any bullet that contains `": "`, or YAML reads it as a map.
- **`play:`** gives a shorter text per language when the notes are over 500 characters with Android in `platforms`. The build tells you.
- **`testers:`** says what TestFlight testers should try.

Check with `mise run release:notes x.y.z appstore ro` (and `en`, `play`, `testflight`).

Open `chore(release): x.y.0` with the notes in the body. ⛔ Mihai edits and merges.

## 3. QA on `main`

QA the merge commit of the release PR:

- **iPhone:** `mise run ios:device` (Debug, so the Developer tools are there);
- **Android:** `mise run android:emulator` + `android:run`;
- tick the checklist in `release-x.y.md`.

Bugs found here get fixed in normal PRs. Then QA again on the new merge commit and tag that one.

## 4. Cut the release ⛔

Only after Mihai says go, on the QA'd commit `<sha>` of `main`:

```bash
git tag -a vx.y.0 <sha> -m "x.y.0" && git branch release/x.y <sha>
git push origin vx.y.0 release/x.y
gh release create vx.y.0 --verify-tag --title "Busu x.y.0" --notes "$(mise run -q release:notes x.y.0 github)" --generate-notes
```

## 5. Backend prod ⛔ (only when step 0 flagged it)

The apps reach users only after prod runs what they need. Keep the changes additive, because older builds stay in the wild.

```bash
gh workflow run backend-deploy.yml --ref main -f target=prod -f ref=vx.y.0
gh run watch "$(gh run list --workflow backend-deploy.yml --limit 1 --json databaseId --jq '.[0].databaseId')"
```

`release:status` should then say prod matches `main`. Container changes (`infra/convex`) go through `infra-deploy.yml`, as their own ⛔.

## 6. Builds from the tag

Always use a worktree under `~/.t3/worktrees/busu-cluj/`, never `/tmp`: `/tmp` worktrees were deleted mid-archive.

```bash
git worktree add --detach ~/.t3/worktrees/busu-cluj/release-vx.y.0 vx.y.0
cd ~/.t3/worktrees/busu-cluj/release-vx.y.0 && mise run worktree:setup
```

- **iOS** ⛔ upload: `mise run ios:archive`.
  - It uploads to App Store Connect with build number = commit count, and sends the dSYMs to Sentry.
  - "Invalid Signature" means the local Apple Distribution identity is missing (memory `ios-distribution-signing`).
- **Android:** `mise run android:bundle` needs `apps/android/keystore.properties` (not on this Mac yet). Play access is still blocked (`review/google-play-release.md`), so skip it until then and say so.
- **Landing** ⛔: `mise run landing:deploy` from this worktree. It ships `status.json` as committed on the tag (check it with `mise run app:status` first). The changelog still hides x.y.0, because `released` is null.

Remove the worktree once the upload is done.

## 7. TestFlight and submission

These are App Store Connect clicks until the API key lands (phase 5 of the plan). Hand Mihai the exact text:

- **TestFlight:** add the build to the internal group. What to Test comes from `mise run release:notes x.y.0 testflight ro` / `en`.
- ⛔ **Submit:** create version x.y.0 and paste What's New from `release:notes x.y.0 appstore ro` / `en`. Then attach the build, set the 7-day phased release, choose manual or automatic release, and submit for review. The store listing copy itself lives in `assets/app-store/listing.md`.

## 8. After approval

- ⛔ **Release** it, unless Mihai chose automatic release.
- Open a PR `chore(release): x.y.0 is live` that sets `released: <date>` in `releases/x.y.0.yml`. After it merges, a landing deploy from `main` (⛔) puts it on `/changelog`.
- **Forced update:** only if this release must block older builds, raise `minVersion` with the `app-status` skill.
- Close out:
  - the log in `release-x.y.md`, then move it to `.claude/docs/shipped/`;
  - the `release-track-status` memory.

## Hotfix x.y.z

1. Fix it on `main` first (a normal PR).
2. Branch `mihai/release-x.y.z` from `release/x.y` and `git cherry-pick -x <main sha>`.
3. Run `mise run release:bump x.y.z` and write the notes in `releases/x.y.z.yml`.
4. Open a PR into `release/x.y`. ⛔ Mihai merges it.
5. Run steps 4–8 with the tag on the `release/x.y` head. The backend deploy only accepts commits on `main`, so backend fixes ship from `main` first.
6. Port `releases/x.y.z.yml` to `main` in a small PR, so the changelog has it.

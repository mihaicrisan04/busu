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

`main` already carries x.y.0: it moved there right after the previous cut (step 4). So the release PR is the notes file only. On a branch `mihai/release-x.y.z` from `origin/main`, write `releases/x.y.0.yml`:

```yaml
version: x.y.0
released: null            # set in step 8, when it reaches users
platforms: [ios, android]
notes:
  ro:
    - …
  en:
    - …
play: { ro: "…", en: "…" }        # only when the notes are over 500 characters
testers: { ro: "…", en: "…" }     # what TestFlight testers should try
```

- **What goes in:** user-visible changes only, 4–9 bullets per language, most noticeable first. Backend, CI and refactors stay out.
- **Voice:** Mihai's, in the first-person singular ("îți spun", "I"). In Romanian, "reminder", never "memento"; "Busu e gratuită". RO can carry a bullet EN doesn't need (e.g. "Setările sunt acum complet în română").
- **Quote** any bullet that contains `": "`, or YAML reads it as a map.
- **`play:`** gives a shorter text per language when the notes are over 500 characters with Android in `platforms`. The build tells you.
- **`testers:`** says what TestFlight testers should try.

Check with `mise run release:notes x.y.z appstore ro` (and `en`, `play`, `testflight`).

Open `chore(release): x.y.0 notes` with the notes in the body. Mihai edits them; merge once he's happy with them.

## 3. QA on `main`

QA the merge commit of the release PR:

- **iPhone:** `mise run ios:device` (Debug, so the Developer tools are there);
- **Android:** `mise run android:emulator` + `android:run`;
- **TestFlight:** the nightly build of that commit (`ios-testflight.yml`; What to Test lists the commits since the last tag) is the binary the tag will ship, so check it on the phone as well. Want it now instead of overnight? `gh workflow run ios-testflight.yml`;
- tick the checklist in `release-x.y.md`.

Bugs found here get fixed in normal PRs. Then QA again on the new merge commit and tag that one.

## 4. Cut the release ⛔

Only after Mihai says go, on the QA'd commit `<sha>` of `main`:

```bash
git tag -a vx.y.0 <sha> -m "x.y.0" && git branch release/x.y <sha>
git push origin vx.y.0 release/x.y
gh release create vx.y.0 --verify-tag --title "Busu x.y.0" --notes "$(mise run -q release:notes x.y.0 github)" --generate-notes
```

Then move `main` to the next version straight away, so builds from `main` (nightly TestFlight included) never land on a version App Store Connect has closed:

```bash
mise run release:bump x.(y+1).0   # on a branch from origin/main
```

Open `chore(release): main moves to x.(y+1).0` and merge it once CI is green.

## 5. Backend prod ⛔ (only when step 0 flagged it)

The apps reach users only after prod runs what they need. Keep the changes additive, because older builds stay in the wild.

```bash
gh workflow run backend-deploy.yml --ref main -f target=prod -f ref=vx.y.0
gh run watch "$(gh run list --workflow backend-deploy.yml --limit 1 --json databaseId --jq '.[0].databaseId')"
```

`release:status` should then say prod matches `main`. Container changes (`infra/convex`) go through `infra-deploy.yml`, as their own ⛔.

## 6. Builds from the tag

- **iOS** happens on its own: pushing the tag in step 4 starts `ios-testflight.yml` on the MacBook runner. It checks the tag matches `MARKETING_VERSION`, then reuses the nightly's build of that commit or archives and uploads one (build number = commit count, dSYMs to Sentry). It waits for Apple's processing and sets What to Test from `releases/x.y.0.yml`. Follow it with `gh run watch "$(gh run list --workflow ios-testflight.yml --limit 1 --json databaseId --jq '.[0].databaseId')"`. If the Mac was asleep, it starts when the Mac wakes.
  - **Fallback**, if the runner is down: in a worktree of the tag under `~/.t3/worktrees/busu-cluj/` (never `/tmp`, worktrees there get deleted mid-archive), run `mise run worktree:setup && mise run release:upload`.
  - "Invalid Signature" means the local Apple Distribution identity is missing (memory `ios-distribution-signing`).
- **Android:** `mise run android:bundle` needs `apps/android/keystore.properties` (not on this Mac yet). Play access is still blocked (`review/google-play-release.md`), so skip it until then and say so.
- **Landing** needs nothing here. It deploys from `main` whenever a merge touches `apps/landing/**` or `releases/**` (`landing-deploy.yml`). The release PR's notes are already live, hidden, because `released` is null.

## 7. TestFlight and submission

These go through the App Store Connect API: the `asc` CLI with the team key "busu-release", set up in mise. `asc status --app $ASC_APP_ID` shows where everything stands. On a new Mac, put the `.p8` from 1Password ("App Store Connect API key (busu-release)", Dev vault) at `$ASC_KEY_PATH`, then run `asc auth login --name busu --key-id $ASC_KEY_ID --issuer-id $ASC_ISSUER_ID --private-key $ASC_KEY_PATH`.

- **TestFlight:** the workflow already set What to Test (RO + EN) from the notes. If the notes change afterwards, `mise run release:testflight x.y.0` sets it again. The internal group "Me" gets every build by itself.
- **Stage the submission:** `mise run release:submit x.y.0`. It creates the App Store version, copying description, keywords and URLs from the previous one, with manual release. Then it sets What's New in RO and EN, attaches the build, turns on the 7-day phased release, and runs a dry-run review submission. Show Mihai what it printed.
- ⛔ **Submit:** `mise run release:submit x.y.0 --confirm`.
- **Listing copy and screenshots** still live in `assets/app-store/listing.md` and App Store Connect. Change them there when a release needs it.

## 8. After approval

- ⛔ **Release** it: `asc versions release --version-id <id> --confirm` (the id is in `asc status --app $ASC_APP_ID`). The phased release then rolls it out over 7 days. `asc versions phased-release update --id <id> --state PAUSED` pauses it if crashes show up in Sentry.
- Open a PR `chore(release): x.y.0 is live` that sets `released: <date>` in `releases/x.y.0.yml`. Merging it deploys the landing, which puts the version on `/changelog`.
- **Forced update:** only if this release must block older builds, raise `minVersion` with the `app-status` skill.
- Close out:
  - the log in `release-x.y.md`, then move it to `.claude/docs/shipped/`;
  - the `release-track-status` memory.

## Hotfix x.y.z

1. Fix it on `main` first (a normal PR).
2. Branch `mihai/release-x.y.z` from `release/x.y` and `git cherry-pick -x <main sha>`.
3. Run `mise run release:bump x.y.z` and write the notes in `releases/x.y.z.yml` (same format as step 2).
4. Open a PR into `release/x.y`. ⛔ Mihai merges it.
5. Run steps 4–8 with the tag on the `release/x.y` head. The backend deploy only accepts commits on `main`, so backend fixes ship from `main` first.
6. Port `releases/x.y.z.yml` to `main` in a small PR, so the changelog has it.

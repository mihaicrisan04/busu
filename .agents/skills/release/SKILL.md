---
name: release
description: Prepare or ship Busu releases, tag builds, submit to stores, handle hotfixes or check readiness.
---

# Releasing Busu

Run the requested stages. A direct request authorizes each named action without reconfirmation. Preparing notes, cutting a tag, deploying production, submitting and publishing are separate actions. Follow global rules for commits, PRs, tracker writes and merges.

- One version for both apps: `MARKETING_VERSION` (`apps/ios/project.yml`) and `versionName` (`apps/android/app/build.gradle.kts`) move together via `mise run release:bump`.
- `main` carries the **next** version, so builds from `main` never land on a version App Store Connect has closed.
- Store builds come only from `vx.y.z` tags, so every build maps to exact source (build number = commit count). Release branches `release/x.y` never merge back.

## 0. Where things stand

Start with `mise run release:status`. Check last tag, notes, commits, backend drift, landing status, CI and open PRs.

## 1. Scope and version

Use a minor version from main and a patch only for hotfixes on release/x.y. List user-visible PRs since the last tag. Mihai picks unresolved scope. Track scope and QA in Linear's BUSU issue `Release x.y.0` using [the template](release-plan-template.md).

## 2. Release PR

For an ordinary release main already carries the version. On `mihai/release-x.y.z` from origin/main write `releases/x.y.0.yml` following [the notes schema and checks](notes.md). Bundle minor highlights with `mise run release:whats-new`, include both generated files and check both languages for each store. Use `chore(release): x.y.0 notes` with the notes in the PR body.

## 3. QA on main

Test the release PR’s merge commit. Use `mise run ios:device` and `verify-busu` for Android. For requested store QA builds dispatch both workflows on main.

```bash
gh workflow run ios-testflight.yml --ref main
gh workflow run android-play.yml --ref main
```

Check each run's headSha against the intended commit. If main moved, reconcile scope and repeat QA before tagging. The tag reuses the builds. Test TestFlight and Play internal on phones, complete [App Review checks](review-qa.md) and record results in Linear. Fix bugs via PRs and retest the new commit.

## 4. Cut the release

For a requested cut, use the tested commit `<sha>` of `main`:

```bash
git tag -a vx.y.0 <sha> -m "x.y.0" && git branch release/x.y <sha>
git push origin vx.y.0 release/x.y
gh release create vx.y.0 --verify-tag --title "Busu x.y.0" --notes "$(mise run -q release:notes x.y.0 github)" --generate-notes
```

Then move `main` to the next version straight away, so builds from `main` (the weekly and on-demand TestFlight builds included) never land on a version App Store Connect has closed:

```bash
mise run release:bump x.(y+1).0   # on a branch from origin/main
```

Open `chore(release): main moves to x.(y+1).0` and check CI before a requested merge.

## 5. Backend prod (only when step 0 flagged it)

The apps reach users only after prod runs what they need. Keep the changes additive, because older builds stay in the wild.

```bash
gh workflow run backend-deploy.yml --ref main -f target=prod -f ref=vx.y.0
gh run list --workflow backend-deploy.yml --limit 3 --json databaseId,status,event,createdAt   # pick the run you just started, then gh run view <id>
```

`release:status` should then say prod matches `main`. Container changes (`infra/convex`) go through `infra-deploy.yml`, as a separate operation.

## 6. Builds from the tag

The tag starts `ios-testflight.yml` and `android-play.yml`. Verify both runs by tag and head SHA using [build checks and recovery](builds.md). They reuse the tested binaries or upload replacements. Recheck replacements on device. Android goes to internal testing only. Landing notes stay hidden while released is null.

## 7. TestFlight, App Store and Play production

Follow [store staging and submission](stores.md). Validate the tag’s builds and localized notes, stage and inspect the dry runs, then submit only to the stores requested. Play managed publishing and manual App Store release remain separate. Keep the backend up during App Review. No maintenance, infra deployments or VPS changes until approval.

## 8. After approval

- **Publish on Play** once Google approves it: Play Console → Publishing overview → Publish changes (managed publishing holds approved changes until then).
- **Release** it: `asc versions release --version-id <id> --confirm` (the id is in `asc status --app $ASC_APP_ID`). The phased release then rolls it out over 7 days. `asc versions phased-release update --id <id> --state PAUSED` pauses it if crashes show up in Sentry.
- Open a PR `chore(release): x.y.0 is live` that sets `released: <date>` in `releases/x.y.0.yml`. Merging it deploys the landing, which puts the version on `/changelog`.
- **Forced update:** only if this release must block older builds, raise `minVersion` with the `app-status` skill.
- Finish the log in the `Release x.y.0` issue and mark it Done.

## Hotfix x.y.z

1. Fix it on `main` first (a normal PR).
2. Branch `mihai/release-x.y.z` from `release/x.y` and `git cherry-pick -x <main sha>`.
3. Run `mise run release:bump x.y.z` and write the notes in `releases/x.y.z.yml` (same format as step 2).
4. Open a PR into `release/x.y`. Merge only on request.
5. Tag the tested `release/x.y` head as `vx.y.z`. Skip branch creation and main version bump. Follow steps 5–8 with the patch version. The backend deploy only accepts commits on `main`, so backend fixes ship from `main` first.
   Android: versionCode is the commit count, which `main` has usually uploaded already, so `android-play.yml` refuses the hotfix tag (BUSU-147 follow-up).
6. Port `releases/x.y.z.yml` to `main` in a small PR, so the changelog has it.

## Seen before

Failures that already happened here. Add a row when a release hits a new one.

| What you see | Cause | Fix |
|---|---|---|
| a workflow fails in seconds with no log; the run page says "recent account payments have failed or your spending limit needs to be increased" | the GitHub Actions budget is used up | Mihai raises it, or use the by-hand fallbacks in step 6 and `infra/README.md` |
| "The job was not acquired by Runner of type hosted" | GitHub had no macOS runner | rerun it |
| archive fails on the limit of development certificates | every CI run made a new "Created via API" certificate (BUSU-189) | the workflow revokes them now; if it comes back, check its last step ran |
| "No profiles for …", "Cloud signing permission error", "Invalid Signature" | a missing or stale profile or certificate (BUSU-51, BUSU-150) | step 6, iOS |
| `asc`: "private key file is too permissive" | the `.p8` is readable by others | `chmod 600` it |
| Play warns that native code has no debug symbols | the pinned NDK isn't installed, and AGP skips the symbols silently | `sdkmanager "ndk;<version>"` (`apps/android/AGENTS.md`) |
| the landing deploy fails in `bun run build`, in `transit` | a public query to prod failed during the build | check that prod is up (`busu-prod-server`), then rerun |

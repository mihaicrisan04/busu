---
name: release
description: Ship a Busu version end to end (iOS, Android, landing, Convex backend), from "what's unreleased" to store submission and the follow-ups after approval. Use when Mihai asks to cut, prepare, ship, tag, upload or submit a release, start a hotfix, or asks what's ready to release.
---

# Releasing Busu

The agent drives every step; Mihai approves the outward-facing ones (⛔). His go for one step never covers the next.

- One version for both apps: `MARKETING_VERSION` (`apps/ios/project.yml`) and `versionName` (`apps/android/app/build.gradle.kts`) move together via `mise run release:bump`.
- `main` carries the **next** version, so builds from `main` never land on a version App Store Connect has closed.
- Store builds come only from `vx.y.z` tags, so every build maps to exact source (build number = commit count). Release branches `release/x.y` never merge back.

## 0. Where things stand

```bash
mise run release:status
```

It shows the version and last tag, whether the notes file exists, the commits since the tag, whether prod Convex is behind `main`, landing and `status.json` state, CI and open PRs. Read it before proposing anything.

## 1. Scope and version

- **Minor** (`x.y.0`) for anything cut from `main`. **Patch** (`x.y.z`) only for a hotfix on `release/x.y` (see the end).
- List the PRs since the last tag with what users would notice. Mihai decides what's in: unmerged PRs either merge first or wait for the next version.
- Open a Linear issue `Release x.y.0` (team `BUSU`, In Progress) whose description is [release-plan-template.md](release-plan-template.md) filled in: the scope table and the QA list for this release. The issue is the release's log from here on.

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
highlights:                       # the in-app What's New sheet (BUSU-25, BUSU-137); x.y.0 only, the schema rejects them on patches
  items:                          # 1–4, the changes worth stopping someone for; ids below live in apps/landing/src/release-notes.ts
    - icon: widget                # one of WHATS_NEW_ICONS: the picture when there is no graphic
      graphic: homeScreen         # one of WHATS_NEW_GRAPHICS, the item's picture in both apps
      tab: { ro: "…", en: "…" }   # the pill tab, at most WHATS_NEW_TAB_MAX characters
      chip: gift                  # optional: one of WHATS_NEW_CHIPS
      title: { ro: "…", en: "…" }
      body: { ro: "…", en: "…" }
      action: addWidget           # optional secondary button: one of WHATS_NEW_ACTIONS
      afterGift:                  # optional: title, body and action once the Busu+ gift is over, for non-buyers
        title: { ro: "…", en: "…" }
        body: { ro: "…", en: "…" }
      android:                    # optional: only the fields where Android's wording differs (title, body, tab, afterGift)
        afterGift: { title: { ro: "…", en: "…" }, body: { ro: "…", en: "…" } }
```

- **What goes in:** user-visible changes only, at least 4 bullets per language. Backend, CI and refactors stay out.
- **Order:** the first bullet is what most riders notice in their first minute after updating, not the change that took the most work. Things that got better come next. Fixes go last, in one or two bullets.
- **Fixes are told as symptoms**, with the condition, so a rider can tell whether it was their bug: "a line that didn’t load tries again by itself", not "fixed a loading issue".
- **A change someone could miss or dislike** (something removed, moved or off by default) gets its own bullet that says so plainly.
- **Check each bullet against its PR**: the button names, and that both platforms really have it.
- **Limits**, enforced by `mise run check`: at most 9 bullets per language, 200 characters each, no em dashes.
- **Voice:** `docs/copy.md`. RO can carry a bullet EN doesn't need (e.g. "Setările sunt acum complet în română").
- **Quote** any bullet that contains `": "`, or YAML reads it as a map, and every `{ ro: …, en: … }` string with a comma, or YAML cuts it there (the schema rejects the stray key).
- **Highlights** are not the notes again: a few short, concrete wins, a title and one line each. After writing them, `mise run release:whats-new` bundles them into both apps (`whats-new.json`, committed with the notes); `mise run check` fails while it's stale.
Check with `mise run release:notes x.y.z appstore ro` (and `en`, `play`, `testflight`).

Open `chore(release): x.y.0 notes` with the notes in the body. Mihai edits them; merge once he's happy with them.

## 3. QA on `main`

QA the merge commit of the release PR:

- **iPhone:** `mise run ios:device` (Debug, so the Developer tools are there);
- **Android:** `mise run android:emulator` + `android:run`;
- **TestFlight:** start the QA build as soon as the release PR merges: `gh workflow run ios-testflight.yml --ref main`. It takes about 11–20 min, mostly Apple's processing, and What to Test lists the commits since the last tag. Check that its `headSha` (`gh run list --workflow ios-testflight.yml --limit 1 --json databaseId,status,headSha`) is the merge commit; if `main` moved on, QA and tag that newer commit instead. This build is the binary the tag will ship (the tag reuses it), so check it on the phone as well. The scheduled run is weekly (Mondays, only when iOS changed), so never count on it for QA. After a fix, start a new QA build of the new merge commit;
- **Play internal:** the same for Android, `gh workflow run android-play.yml --ref main` (about 10 min). The tag reuses this build too; check it on an Android phone from the internal testing link;
- tick the checklist in the `Release x.y.0` issue, the App Review traps below included.

**App Review traps** (iOS, on the TestFlight build; reviewers are far from Cluj, on IPv6-only Wi-Fi, often on an iPad):

- **Fresh install, nothing granted** (2.1): delete the app, install it from TestFlight, deny location and notifications. It opens on the map over Cluj with live vehicles, no crash or hang, and every feature degrades instead of breaking.
- **Offline:** relaunch in airplane mode: the offline banner shows, not an endless spinner.
- **IPv6-only** (2.1): with the Mac on Ethernet or USB, ⌥-click the ⓘ next to System Settings → General → Sharing → Internet Sharing, turn on "Create NAT64 Network" and share over Wi-Fi. On the iPhone, turn on airplane mode, then Wi-Fi alone, and join it: map, vehicles, departures and search all load.
- **iPad** (2.1): install the same TestFlight build on an iPad and go through the map, a line, search and Settings: no crash, nothing clipped.
- **Nothing unfinished or hidden** (2.1, 2.5.19): no "Soon" or dead rows, every Settings link opens a live page, and no feature waits for a remote flag to switch on.
- **Store matches the build** (5.1.1, 2.3): a new or upgraded SDK, permission or data type also updates `apps/ios/Sources/Resources/PrivacyInfo.xcprivacy` (Organizer → Generate Privacy Report on the archive lists the required-reason APIs), its RO/EN purpose string, the App Privacy table and review notes in `docs/app-store/listing.md`, and the privacy policy. Screenshots still show the current UI. No store text mentions beta or Android, and Busu+ prices only appear as the store shows them: no hardcoded amounts, "was" prices or discounts.
- **First in-app purchases** (3.1.1, 1.3 and any release adding a product): each product in App Store Connect has its review screenshot and is attached to this version before submitting (they're reviewed with it), the review notes explain the gift (everything unlocked until 2027-03-08), and DSA trader status is live before Busu+ sells in the EU. Products and notes: `docs/app-store/listing.md`, `docs/play-store/listing.md`.

Bugs found here get fixed in normal PRs. Then QA again on the new merge commit and tag that one.

## 4. Cut the release ⛔

Only after Mihai says go, on the QA'd commit `<sha>` of `main`:

```bash
git tag -a vx.y.0 <sha> -m "x.y.0" && git branch release/x.y <sha>
git push origin vx.y.0 release/x.y
gh release create vx.y.0 --verify-tag --title "Busu x.y.0" --notes "$(mise run -q release:notes x.y.0 github)" --generate-notes
```

Then move `main` to the next version straight away, so builds from `main` (the weekly and on-demand TestFlight builds included) never land on a version App Store Connect has closed:

```bash
mise run release:bump x.(y+1).0   # on a branch from origin/main
```

Open `chore(release): main moves to x.(y+1).0` and merge it once CI is green.

## 5. Backend prod ⛔ (only when step 0 flagged it)

The apps reach users only after prod runs what they need. Keep the changes additive, because older builds stay in the wild.

```bash
gh workflow run backend-deploy.yml --ref main -f target=prod -f ref=vx.y.0
gh run list --workflow backend-deploy.yml --limit 3 --json databaseId,status,event,createdAt   # pick the run you just started, then gh run view <id>
```

`release:status` should then say prod matches `main`. Container changes (`infra/convex`) go through `infra-deploy.yml`, as their own ⛔.

## 6. Builds from the tag

- **iOS** happens on its own: pushing the tag in step 4 starts `ios-testflight.yml` on GitHub's `xcode-27` runner. It checks the tag matches `MARKETING_VERSION`, then reuses the QA build of that commit from step 3 or archives and uploads one (build number = commit count, dSYMs to Sentry). It waits for Apple's processing and sets What to Test from `releases/x.y.0.yml`. Find its run by the tag, not "latest" (weekly and manual runs share the workflow): `gh run list --workflow ios-testflight.yml --branch vx.y.0 --json databaseId,status,headSha`, then check `gh run view <id>` against the tag's SHA.
  - **Fallback**, if the workflow can't upload (a GitHub outage, an expired signing secret): in a worktree of the tag under `~/.t3/worktrees/busu-cluj/` (never `/tmp`, worktrees there get deleted mid-archive), run `mise run worktree:setup && mise run release:upload`.
  - "Invalid Signature" means the Apple Distribution identity is missing (on CI: the `APPLE_DISTRIBUTION_P12` secret of the `testflight` environment): cloud-managed signing breaks on the "Ş" in the certificate name. `security find-identity -v -p codesigning` must list a local "Apple Distribution: MIHAI DAN CRIŞAN (QJLTVSB2G4)"; if not, create one in Xcode → Settings → Accounts → Manage Certificates → + Apple Distribution.
  - **Profiles:** the API key can't use cloud signing, so export signs with the local Apple Distribution identity and the Xcode-managed App Store profiles "iOS Team Store Provisioning Profile: com.mihaicrisan.busucluj" and "…: com.mihaicrisan.busucluj.widgets" (App Group `group.com.mihaicrisan.busucluj`; the app also has push for Live Activities). Both must be installed and current. CI installs them from the `testflight` secrets `APP_STORE_PROFILE` and `APP_STORE_WIDGETS_PROFILE` (BUSU-150); copies are in 1Password, vault Dev, "Busu App Store profile (app|widgets) <uuid prefix>". Apple's API doesn't serve Xcode-managed profiles, so only Xcode signed in to the team refreshes them.
  - "No profiles for 'com.mihaicrisan.busucluj…'", "Cloud signing permission error", or a profile that "doesn't include the … capability" means a profile is missing or stale (a new capability, a renewed certificate; profiles and certificate expire 2027-10-23). Archive once on the Mac with Xcode signed in (`-allowProvisioningUpdates` without the `-authenticationKey…` flags, or Organizer) so Xcode refreshes both in `~/Library/Developer/Xcode/UserData/Provisioning Profiles`, then `base64 -i <file> | gh secret set APP_STORE_PROFILE --env testflight` (and `APP_STORE_WIDGETS_PROFILE` for the widgets one). Find the files by name: `security cms -D -i <file> | plutil -extract Name raw -`. A renewed certificate also needs a new `APPLE_DISTRIBUTION_P12` (1Password: "Busu CI: Apple Distribution p12").
- **Android** happens on its own too: the tag starts `android-play.yml` on `ubuntu-latest`. It checks the tag matches `versionName`, then reuses the QA build of that commit from step 3 or builds and uploads one (`mise run android:upload`: versionCode = commit count, R8 mapping to Play and Sentry), and releases it on internal testing with the notes from `releases/x.y.0.yml`. Find its run by the tag: `gh run list --workflow android-play.yml --branch vx.y.0 --json databaseId,status,headSha`. Production comes in step 7.
  - **Fallback**, if the workflow can't upload: in a worktree of the tag, `mise run worktree:setup && mise run android:upload` (it needs `apps/android/keystore.properties` and the Play key at `~/.google-play/busu-play-upload.json`, 1Password: "Google Play API key (busu-play-upload)").
  - The secrets live in the `play` environment: `ANDROID_UPLOAD_KEYSTORE` (base64 of the upload keystore), `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, `PLAY_SERVICE_ACCOUNT_JSON`, `MAPBOX_ACCESS_TOKEN`, `SENTRY_AUTH_TOKEN`.
- **Landing** needs nothing here. It deploys from `main` whenever a merge touches `apps/landing/**` or `releases/**` (`landing-deploy.yml`); while Actions can't run, `mise run landing:deploy` from an up-to-date `main`. The release PR's notes are already live, hidden, because `released` is null.

## 7. TestFlight, App Store and Play production

iOS goes through the App Store Connect API: the `asc` CLI with the team key "busu-release", set up in mise. `asc status --app $ASC_APP_ID` shows where everything stands. On a new Mac, put the `.p8` from 1Password ("App Store Connect API key (busu-release)", Dev vault) at `$ASC_KEY_PATH`, then run `asc auth login --name busu --key-id $ASC_KEY_ID --issuer-id $ASC_ISSUER_ID --private-key $ASC_KEY_PATH`.

- **TestFlight:** the workflow already set What to Test (RO + EN) from the notes. If the notes change afterwards, `mise run release:testflight x.y.0` sets it again. The internal group "Me" gets every build by itself.
- **Stage the submission:** `mise run release:submit x.y.0`. It creates the App Store version, copying description, keywords and URLs from the previous one, with manual release. Then it sets What's New in RO and EN, attaches the build, turns on the 7-day phased release, and runs a dry-run review submission. Show Mihai what it printed.
- ⛔ **Submit:** `mise run release:submit x.y.0 --confirm`.
- **Play production:** `mise run release:play-promote x.y.0` checks Play has the tag's build (versionCode = the tag's commit count; tags on `main` only, hotfixes stay in Play Console), puts it on production with the Play notes from `releases/x.y.0.yml`, has Play validate the edit and drops it. Show Mihai what it printed. `--rollout 0.2` makes it a staged rollout to 20%; raise it later in Play Console. The Play key's service account `busu-play-upload` has every app permission on Busu, production releases included (BUSU-151); the same key is the `PLAY_SERVICE_ACCOUNT_JSON` CI secret, and managed publishing keeps any production edit behind review and Mihai's Publish.
- ⛔ **Send to Play:** `mise run release:play-promote x.y.0 --confirm`. Managed publishing is on, so the edit goes to review. If other changes are already in review (declarations, listings, the previous release), Play won't send this one by itself: the script commits it held and says so, and Mihai sends everything for review in Publishing overview.
- **Backend up until approval** (2.1): while `asc status` shows Waiting for Review or In Review, no `app:maintenance`, infra deploys or VPS work. An outage mid-review is a rejection.
- **Listing copy and screenshots** still live in `docs/app-store/listing.md` and App Store Connect. Change them there when a release needs it.

## 8. After approval

- ⛔ **Publish on Play** once Google approves it: Play Console → Publishing overview → Publish changes (managed publishing holds approved changes until then).
- ⛔ **Release** it: `asc versions release --version-id <id> --confirm` (the id is in `asc status --app $ASC_APP_ID`). The phased release then rolls it out over 7 days. `asc versions phased-release update --id <id> --state PAUSED` pauses it if crashes show up in Sentry.
- Open a PR `chore(release): x.y.0 is live` that sets `released: <date>` in `releases/x.y.0.yml`. Merging it deploys the landing, which puts the version on `/changelog`.
- **Forced update:** only if this release must block older builds, raise `minVersion` with the `app-status` skill.
- Close out:
  - finish the log in the `Release x.y.0` issue and mark it Done;
  - the release status in the agent's own notes, if it keeps any (Claude: the `release-track-status` memory).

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

## Hotfix x.y.z

1. Fix it on `main` first (a normal PR).
2. Branch `mihai/release-x.y.z` from `release/x.y` and `git cherry-pick -x <main sha>`.
3. Run `mise run release:bump x.y.z` and write the notes in `releases/x.y.z.yml` (same format as step 2).
4. Open a PR into `release/x.y`. ⛔ Mihai merges it.
5. Run steps 4–8 with the tag on the `release/x.y` head. The backend deploy only accepts commits on `main`, so backend fixes ship from `main` first.
   Android: versionCode is the commit count, which `main` has usually uploaded already, so `android-play.yml` refuses the hotfix tag (BUSU-147 follow-up).
6. Port `releases/x.y.z.yml` to `main` in a small PR, so the changelog has it.


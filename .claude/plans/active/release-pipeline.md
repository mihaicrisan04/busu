# Release pipeline and release practices

> **Status:** in-progress (phases 1, 3, 4, 5, 9 merged: #93–#97, plus #100/#101 moving android CI to the mac; D5 decided; next: nightly TestFlight + release.yml) · **Updated:** 2026-10-28

## Goal

Make shipping a version of Busu (iOS, Android, landing, Convex backend) a short, repeatable flow that an agent runs end to end. Mihai approves only the outward-facing steps:

- merging the release PR
- pushing the tag
- the prod backend deploy
- submitting to the stores and releasing

Every PR gets checked by CI. QA happens on the exact binary that ships. Release notes are written once.

This plan supersedes `review/ci-cd-release-flow.md` (2026-10-26). Its CI and branching research is folded in here. Archive it once this plan is approved.

## Context (verified 2026-10-28)

**How 1.1.0 shipped, by hand** (`active/release-1.1.md`):

1. Merge the feature PRs.
2. QA on an integration checkout (main plus the open PRs): `ios:device` on the iPhone, Android on the emulator.
3. Bump PR #91 sets `MARKETING_VERSION` in `apps/ios/project.yml` and `versionName` in `apps/android/app/build.gradle.kts`.
4. Push `release/1.1` and tag `v1.1.0`.
5. `mise run landing:deploy`, which runs `vercel deploy --prod` of the whole checkout. It needed one retry.
6. `mise run ios:archive` from a tag worktree. It uploaded build 396 and sent the dSYMs to Sentry.
7. App Store Connect UI: add the build to the TestFlight group, create the version, paste What's New, set phased release, submit.

**Pain points from that release:**

- The notes were copied by hand between `release-1.1.md`, `assets/app-store/listing.md`, App Store Connect and TestFlight.
- There is no build gate on PRs.
- A worktree under `/tmp` was deleted in the middle of an archive.
- `Localizable.xcstrings` conflicts on every pair of PRs that add strings.
- Landing deploys ship whatever checkout they run from.
- Every App Store Connect step is a UI click.

**Repo and GitHub facts:**

- `mihaicrisan04/busu-cluj` is **private**. `main` is not protected and has no rulesets.
- The environments `dev` and `production` exist. `production` has only a branch policy. Environment secrets and branch policies on a private repo need GitHub Pro or above, so Mihai's account is on Pro.
- **Required reviewers and wait timers on environments are public-repo only** below Enterprise. A "click to approve" gate inside GitHub is not available, so the gate is who triggers the run: a tag push or a `workflow_dispatch`, done only on Mihai's go. That is how prod backend deploys already work.
- Actions allowance: Pro includes $18 of compute a month. That is about 3,000 Linux minutes or about 290 macOS minutes. Over the allowance, Linux is $0.006/min and macOS $0.062/min.
- **Self-hosted runners are free.** The $0.002/min platform fee announced for March 2026 was postponed and has not taken effect.
- Volume: 45 PRs merged since 2026-10-01, 113 commits. Two store versions in five days, but expect about 2 a month.

**Workflows today:**

- `backend-deploy.yml`: push to `main` deploys dev; a manual run with `target=prod` deploys the commit dev last ran and moves the `deployed/<env>` tags.
- `infra-deploy.yml`: Dokploy redeploys.
- GitGuardian checks PRs.
- No CI for the apps or JS.

**iOS:**

- `ExportOptions.plist` uses automatic signing and `destination: upload`. Build number = `git rev-list --count HEAD`.
- **Signing trap** (memory `ios-distribution-signing`): cloud-managed signing NFD-decomposes the "Ş" in the team name, so uploads only work with the **local** Apple Distribution cert on Mihai's Mac. Xcode Cloud is out. A CI keychain would need a `.p12` export of that cert, which is untested.
- There is a unit test target, `apps/ios/Tests`, with 6 suites.

**Android:**

- `versionCode` = commit count. `android:bundle` needs `keystore.properties`.
- The Play Console is still blocked (`review/google-play-release.md`). A personal account also needs the 12-tester, 14-day closed test.
- The Mapbox Maven repo needs no token. Strings are split per feature: `values{,-ro}/strings_*.xml`.

**Landing:**

- Astro on Vercel, deployed only by CLI. There is no `.vercel` link in worktrees and no Git integration.
- `status.json` (the forced update and maintenance switch) ships **with the landing deploy**.
- The apex `busu-cluj.app` 308-redirects to `www.`.
- The build needs `PUBLIC_CONVEX_URL`.

**Backend:** memory `convex-codegen-touches-selfhost` says `convex codegen` stages indexes on the deployment, so CI must **not** run codegen as a "freshness" check. The old plan proposed one; it's dropped.

## How others ship (researched 2026-10-28)

### t3code

Local checkout `/Users/mihai/dev/personal/t3code`. Read `docs/operations/release.md` and `.github/workflows/`.

- **CI:** `ci.yml` runs on Blacksmith runners (`blacksmith-8vcpu-ubuntu-2404`; pingdotgg is an org). A `changes` job filters by path, so each job runs only when its paths changed.
- **Nightly is the release candidate.** A scheduled run checks every 30 minutes whether `main` has new commits and builds a nightly if it does. A stable release builds **the commit of the latest nightly**, not `main` HEAD: "verify the nightly, then promote it." Merges that land during verification never leak into stable. A hand-pushed `vX.Y.Z` tag still works for cherry-picked hotfixes.
- **`channel=preview`** runs the whole release flow on an unmerged branch for maintainers only. The `preview:mac` / `preview:web` labels are one-shot: the workflow removes the label once the build is done.
- **Mobile** (`mobile-eas-production.yml`, Expo/EAS):
  - Every merge to `main` builds iOS **TestFlight prereleases on a future version** (`3.0.0`). The TestFlight train therefore never collides with the App Store version.
  - The App Store release is a manual dispatch with the version. The workflow commits that version, then builds and uploads. The submit is clicked in App Store Connect.
  - Native-change PRs get labelled and merged as a batch.
- **Generated notes** are pinned to the previous tag in the same channel. The `pr-size` labels come from `pr-size.yml`.

### Other products

Bluesky, Wikipedia iOS, Element X, Thunderbird Android, Pocket Casts and Signal; the workflow files were read on 2026-10-28.

- **Every merge to `main` reaches internal testers automatically:**
  - Wikipedia uploads an "alpha" to TestFlight and tags it `alphas/N` (`v2_deploy_alpha.yml`);
  - Bluesky publishes to a testflight channel;
  - Element and Thunderbird ship nightlies and dailies.
- **Build once, promote.** The store submission picks an existing TestFlight or Play build and never rebuilds. Wikipedia's `v2_submit_appstore` has "submit for review" as a default-off checkbox; Thunderbird uploads as a Play draft.
- **One manual workflow per release step:** cut, beta, submit, wrap-up. Each checks the release is in a sane state before any slow work (Wikipedia, Thunderbird).
- **Build numbers derived from repo state that never collide.** Wikipedia uses the highest tag + 1. Element Android uses date-encoded `versionCode`s. Uploads run one at a time (`concurrency`, no cancelling).
- **The only human gate is the store submission.** Everything before it is automatic.
- **Phased or staged rollout by default.** Pocket Casts sets `phased_release: true`. Thunderbird starts at 10–30% and raises it after a 24 h check of crashes and reviews.
- **Store notes are curated per language and validated for length.** They live in `fastlane/metadata/<locale>/` or a separate repo. The dev changelog comes from PR titles or labels via `.github/release.yml`.
- **CI fails when the manifest or permissions change** (Element Android diffs `aapt dump`). For Busu that is the "Public copy" rule: a new permission has to touch the privacy policy.
- **Translations come in as a scheduled bot PR** from Crowdin, Weblate or Localazy. That's how they avoid string conflicts. Busu's strings are written by Mihai inside feature PRs, so the merge driver (D7) is the equivalent fix.
- **Overkill here:** Thunderbird's three-branch train, Pocket Casts' code-freeze ceremony, Bluesky's OTA fingerprints and Signal's reproducible builds.

### Third-party runners

Checked on 2026-10-28 against the pricing pages.

- **Most cheap providers need a GitHub organization:** Blacksmith (3,000 free min/month), Depot (7-day trial, then $20/month), WarpBuild, and GitHub's own larger runners. Busu is on a personal account. Moving to an org would also leave Mihai's Pro allowance behind.
- **macOS is no cheaper anywhere:**
  - Blacksmith, Depot and WarpBuild charge about $0.08/min, Namespace $0.06 ($0.04 prepaid), against GitHub's $0.062;
  - Tenki is about $0.04–0.16, depending on cores, with a one-off $100 credit.
  - The only gain is speed: M4 instead of GitHub's M1.
- **Gone:** BuildJet stopped running jobs on 2026-03-31. Cirrus CI shut down on 2026-06-01.
- **Outside GitHub Actions:**
  - Codemagic gives 500 free M2 minutes a month on personal accounts.
  - Xcode Cloud gives 25 free hours a month with the membership. Its cloud signing only breaks *distribution*, so it could run PR build-and-test. It would be one more system to run.

Estimated monthly cost for Busu's load: ~600 Linux minutes; ~510 macOS minutes for PR builds and releases; ~450 more with a nightly.

| Setup | Without nightly | With nightly |
|---|---|---|
| All GitHub-hosted | ≈ $17 | ≈ $45 (less if it only builds when `main` moved) |
| Linux GitHub-hosted + macOS on Namespace | ≈ $31 | ≈ $58 |
| Linux GitHub-hosted + self-hosted Mac | **$0** | **$0** |

## Target shape

```
PR ──► CI (js · android · strings parity · ios on the Mac runner) ──► squash to main
main ──► backend dev deploy (exists) · landing prod deploy · nightly TestFlight build (internal)
release PR "chore(release): 1.2.0"  = release notes file (+ version, unless D5-bold)      ◄─ Mihai merges
tag v1.2.0                          ──► release.yml: reuse the QA'd TestFlight build (or archive),
                                        What to Test, GitHub Release, Android AAB (Play later)   ◄─ Mihai's go
backend prod deploy (if backend changed since deployed/prod)                                  ◄─ Mihai's go
release:submit  ──► App Store version, What's New RO/EN, phased 7 days, attach build, submit  ◄─ Mihai's go
approved ──► release (manual or auto) ──► changelog marked released, minVersion if needed, plans archived
```

## Decided (Mihai, 2026-10-28)

- **Free only until Busu makes money.** A paid provider is worth it only if the difference is night and day. Nothing found so far clears that bar.
- **D1: A.** The MacBook Pro is the runner.
- **D3: A**, `asc` + an App Store Connect API key.
- **D6: yes**, release notes in one file.
- **The `release` skill: yes.**
- **D7: dropped.** A merge driver is extra machinery for a conflict an agent resolves per key in a minute. Revisit only if it keeps biting.
- **Picked by the agent, open to change:**
  - D2 as listed;
  - D4-A: landing from a GitHub Action (Vercel Hobby, free);
  - **D5 (Mihai, 2026-10-28): the version stays in the source files, and `main` moves to the next version right after each cut** (`chore(release): main moves to x.(y+1).0`). That fixes the closed-train problem for nightlies without git-derived versions. The release PR carries only the notes;
  - D8-B: tag-driven + nightly, submit and release stay gates.

## Decisions for Mihai

Each decision has a safe option and a bold one. Effort: XS < ½ day, S ≈ ½–1 day, M ≈ 1–3 days, L > 3 days.

### D1. Where iOS CI and release builds run

| Option | Effort | Risk | Notes |
|---|---|---|---|
| **A. Self-hosted runner on Mihai's Mac** (recommended) | S | low–med | Free. The local Distribution cert is already in the keychain, so the Ş trap is avoided. Jobs queue while the Mac sleeps (up to 24 h). Runs as a LaunchAgent with its workspace under `~/actions-runner`, never `/tmp`, and its own DerivedData. |
| B. GitHub-hosted macOS (`macos-26`) | M | med | No dependence on the Mac. About $17/month for PRs + releases, $45 with a nightly. Needs a `.p12` export of the Ş cert into a temporary keychain, which is untested. Third-party Macs cost the same or more and mostly need an org (see research). |
| C. No iOS CI; releases stay local (`mise run release:ios`, run by the agent) | XS | low | What we have today, tidied up. No PR gate for iOS. |

Recommendation: **A**, with B kept as a documented fallback for when Mihai is away from the Mac.

### D2. What CI checks on PRs

All jobs are path-filtered with `dorny/paths-filter`. One `ci` job sums them up and is marked required through branch protection, which Pro allows on private repos.

| Job | Runner | ~min | Worth it? |
|---|---|---|---|
| js: `bun install --frozen-lockfile`, lint, typecheck, backend `vitest`, landing build | ubuntu | 3 | yes |
| android: `assembleDebug` + `testDebugUnitTest` (gradle cache) | ubuntu | 6–10 | yes, when `apps/android/**` changes |
| **strings parity**: every `xcstrings` key has a translated `ro` and `en`; `values/strings_*.xml` and `values-ro/` have the same keys; landing RO/EN pages match. A small bun script | ubuntu | <1 | yes. Turns "both languages" from AGENTS.md into a check |
| swift lint: `swiftformat --lint`, `swiftlint` | Mac runner | 1 | yes, with the iOS job |
| ios: `xcodegen` + `xcodebuild test` on a simulator | Mac runner (D1-A) | 5–8 | yes on A. On B, only behind a `ci:ios` label |
| **permissions diff**: the Info.plist usage strings, entitlements and the Android merged manifest's permissions must match a committed snapshot. A change fails until the snapshot is updated, as a reminder to update the privacy policy and store listing (Element Android does this) | ubuntu / Mac | <1 | yes, cheap |
| pr-size labels | ubuntu | <1 | nice to have |

Linux budget: about 20 PRs × 3 pushes × ~10 min ≈ 600 min a month, well inside the quota.

### D3. Store tooling (everything after the upload)

| Option | Effort | Risk | Notes |
|---|---|---|---|
| **A. `asc` CLI** ([rorkai/App-Store-Connect-CLI](https://github.com/rorkai/App-Store-Connect-CLI), MIT, Go binary, installable with mise/brew) + an ASC **Team API key** (recommended) | S–M | low–med | Covers builds, TestFlight groups, `metadata apply` from files, review submissions. Young and fast-moving. To verify in phase 5: What's New per locale and phased release. |
| B. fastlane (`pilot`, `deliver`, `supply`) | M | low | Battle-tested, and one tool for both stores. Brings a Ruby toolchain and a Gemfile into a bun/mise repo. |
| C. Our own ~200-line bun script against the ASC API | M | med | No dependency. JWT from the `.p8`. Endpoints: `appStoreVersions`, `appStoreVersionLocalizations.whatsNew`, `betaBuildLocalizations.whatsNew`, `betaGroups` builds, `appStoreVersionPhasedReleases`, `reviewSubmissions`. We maintain it ourselves. |

Upload stays `xcodebuild -exportArchive`, which already works, plus `-authenticationKeyPath/-ID/-IssuerID` so it no longer needs the Xcode account session.

For Play, use **Gradle Play Publisher** 4.1.1 (Aug 2026). It's Gradle-native, needs no Ruby, and supports `promoteArtifact`.

Recommendation: **A**. Drop to C for any single call `asc` lacks.

### D4. Landing deploys

| Option | Effort | Risk | Notes |
|---|---|---|---|
| **A. `landing.yml`**: on push to `main` touching `apps/landing/**`, run `vercel pull/build/deploy --prebuilt --prod` (recommended) | S | low | Prod is always `main`, and the deploy only runs after CI passes. Optional preview URL on PRs. |
| B. Vercel Git integration | XS | low | Zero YAML and automatic previews. Builds on every push unless an Ignored Build Step is set, and deploys without waiting for CI. |

Under either option, `landing:deploy` becomes the emergency path: it refuses a dirty tree or a commit that isn't on `origin/main`.

Consequence: a `status.json` change ships by merging a PR, about 2–3 min end to end.

Bold add-on, S effort: an `app-status.yml` `workflow_dispatch` takes maintenance on/off, a message and a minVersion. It commits the change to `main` and deploys, so it's one tap from the GitHub mobile app. It needs a bypass for branch protection, or it opens a PR and auto-merges it.

Side fix, XS: point the apps' status URL at `www.busu-cluj.app` (or make the apex primary) to drop the 308 hop.

### D5. Versioning

| Option | Effort | Risk | Notes |
|---|---|---|---|
| A. Keep the bump PR (`mise run release:bump 1.2.0` edits both files) and commit-count builds (safe) | XS | low | A CI check fails `release.yml` if the tag ≠ `MARKETING_VERSION` ≠ `versionName`. **But:** once 1.2.0 is approved, App Store Connect refuses new 1.2.0 uploads. Nightlies from `main` then need `main` moved to 1.3.0 right after the cut, which is a second PR per release. |
| **B. Version comes from git** (bold, recommended if nightlies are adopted) | S | low–med | The tag `vX.Y.Z` is the version. Untagged `main` builds as the next minor (latest `v*` tag + 1). One `scripts/version.sh` feeds `MARKETING_VERSION=` on every iOS `xcodebuild` line (all of them go through mise tasks) and Gradle (`providers.exec`, like `commitCount`). No bump PR, no drift, and the closed-train problem goes away. The release PR then carries only the notes. Watch-out: Xcode-IDE builds see a placeholder version; set it high (`99.0.0`) so the update-required gate never trips in debug. |

**Build numbers: keep the commit count** on both platforms. It already works and it ties every build to its source.

- iOS build numbers only need to be unique within a version, so hotfixes on `release/x.y` are fine.
- Android `versionCode` must rise globally. Upload to Play only from tags, never nightlies, and the commit count rises except for a hotfix on an *older* line after a newer release. Document that and don't do it.

### D6. Release notes as code

**One file per version**, `releases/1.2.0.yml` at the repo root, loaded by the landing as an Astro data collection and validated by zod (`apps/landing/src/content.config.ts`, formatting shared in `apps/landing/src/release-notes.ts`):

```yaml
version: 1.2.0
released: ~            # date set when it goes live; the changelog hides unreleased versions
platforms: [ios, android]
notes:
  ro: ["Apasă pe butonul de localizare …", "…"]
  en: ["Tap the location button …", "…"]
play: { ro: "…", en: "…" }   # optional; required by the schema when a language's notes exceed 500 chars
testers: { en: "Ask about the locate zoom feel …" }   # TestFlight What to Test extras
```

Consumers:

- `busu-cluj.app/changelog` and `/en/changelog`, a new landing page in both languages.
- App Store What's New (≤ 4000 chars).
- TestFlight What to Test.
- Play release notes. The **500-char limit** matters: the 1.1 RO notes are ~700 chars.
- The GitHub Release body. Store notes come from this file; the PR list comes from `--generate-notes`.
- Later, the in-app "What's new" sheet (`backlog/v2-features.md`), which bundles this file at build time.

`mise run release:notes 1.2.0 [appstore|play|testflight|github] [ro|en]` prints any of these.

The agent drafts the file from `git log vPREV..main` and the PR bodies, in Mihai's voice (memory `romanian-copy-voice`), and Mihai edits it in the release PR.

`listing.md` keeps the listing copy only. The "Version x.y release" sections move into these files. 1.0 and 1.1 get migrated.

Alternative considered: notes generated purely from conventional PR titles. Rejected for store copy, because titles are dev-voice. They stay good enough for the GitHub Release.

### D7. `Localizable.xcstrings` conflicts

| Option | Effort | Risk | Notes |
|---|---|---|---|
| **A. A git merge driver** (recommended) | S | low | `scripts/git/merge-xcstrings.ts` turns the 1.1 three-way per-key JSON merge into a driver. `.gitattributes` gets `*.xcstrings merge=xcstrings`, and `worktree:setup` runs `git config merge.xcstrings.driver …` (shared `.git/config`, so every worktree gets it). Real conflicts (the same key edited both sides) still stop the merge. Only local merges and rebases use the driver; GitHub's "update branch" button doesn't. Agents merge `main` locally anyway. |
| B. Split the catalog per feature (`Map.xcstrings`, …), like Android's `strings_*.xml` | M–L | med | Fewer conflicts, and the layout matches Android. Touches every `Text`/`String(localized:)` with `table:`. Not worth it for conflicts alone. |

### D8. How far the automation goes

| Option | Effort | Risk |
|---|---|---|
| A. Local scripts + `release` skill: the agent runs `mise run release:*` on the Mac; no tag-driven CI (safe) | S | low |
| **B. Tag-driven `release.yml` + nightly TestFlight + `release` skill as the conductor** (recommended) | M–L total | med |
| C. Fully hands-off: tag → upload → auto-submit → auto-release after approval | +S on B | high: one bad tag ships to users. **No**: submit and release stay explicit gates. |

## Release flow once built (what the `release` skill runs)

`.claude/skills/release/SKILL.md`, with the steps as `mise run release:*` tasks so a human can run them too. ⛔ marks Mihai's go.

1. **`release:status`**: commits and PRs since the last tag, whether the notes file exists, and the backend diff `deployed/prod..main -- packages/backend` (non-empty means a prod deploy is needed before submit). It also shows the latest TestFlight build for `main` and its QA state.
2. **Release PR** `chore(release): 1.2.0 notes`: the notes file, drafted by the agent; `main` already carries 1.2.0. Mihai edits it.
3. **QA** on the nightly or on-demand TestFlight build of that merge commit. Debug-only checks go through `ios:device`. The QA checklist lives in `release-x.y.md`, which shrinks to scope + QA + log.
4. ⛔ **Tag**: `git tag v1.2.0 <sha>`, plus `release/1.2` at the same commit (hotfixes only).
5. **`release.yml` on the tag**:
   - verify (version, notes file, CI green on the commit);
   - **iOS**: if App Store Connect already has the build `commitCount` for 1.2.0 (the nightly Mihai QA'd), reuse it; otherwise archive and upload;
   - set What to Test from the file and add the build to the internal group;
   - Sentry release + `set-commits`;
   - **Android**: signed AAB as an artifact (Play internal once phase 10 lands);
   - **GitHub Release** with the notes.
6. ⛔ **Backend prod** if step 1 flagged it: `gh workflow run backend-deploy.yml -f target=prod -f ref=v1.2.0`. This must finish before the submit.
7. ⛔ **`release:submit`**: creates the App Store version, sets What's New RO/EN, phased release 7 days, attaches the build, submits for review. Play is the same through GPP, once access exists.
8. ⛔ **After approval**: release (manual, or automatic if chosen at submit), then the follow-ups:
   - the agent sets `released:` in the notes file, and the changelog deploys with the landing;
   - bump `minVersion` in `status.json` if the release needs it;
   - move shipped plans, update the `release-track-status` memory.

**Hotfix:** fix on `main` → `git cherry-pick -x` onto `release/x.y` → notes file `x.y.z.yml` → tag `vx.y.z` → steps 5–8. The hotfix branch bumps its own patch version (`release:bump x.y.z`).

## Implementation phases (each one PR, in order)

1. ✅ **#93 — PR CI + the Mac runner** (runner `mihais-macbook-pro` registered 2026-10-28, `~/actions-runner`, LaunchAgent; `.path` puts mise shims first, `.env` trusts `~/actions-runner/_work`). Swift lint stays out until a format pass and a SwiftLint config: `ci.yml` with js, android, strings parity and permissions on ubuntu, and ios + swift lint on the `busu-mac` runner, behind one `ci` gate; then branch protection on `main` requiring `ci`. Pin `bun` in mise to `packageManager` (1.3.14). *S, low.*
2. ~~xcstrings merge driver~~ (dropped, D7).
3. ✅ **#94 — Release notes as code** (D6): collection + schema, `release:notes`, the changelog page in RO and EN, migrating 1.0/1.1, slimming `listing.md`. *M, low.*
4. ✅ **#95 — `release` skill v0** + `release:status` / `release:bump`, using local scripts. Update `busu-cluj-conventions` → Releases, plus a `release-x.y.md` template. 1.2 can ship on this alone. *S, low.*
5. ✅ **#97 — App Store Connect API** (team key `busu-release` FG6L2LRHNA created 2026-10-28, keychain profile `busu`; GitHub secrets turned out unnecessary because the release jobs run on the Mac): Team key with the App Manager role (1Password `busu` + a GitHub env secret); `ios:archive` uploads with the key; `asc` in mise; `release:testflight` and `release:submit`; verify the What's New and phased-release calls. *M, med.*
6. ~~Mac runner + iOS CI~~ (folded into phase 1).
7. ✅ **Versioning** (D5): no git-derived versions; `release:bump` only sets the two version lines, and the skill bumps `main` right after each cut.
8. ✅ **Nightly TestFlight + tag builds** (D8-B), as `ios-testflight.yml` + `mise run release:upload` on the Mac runner. Each upload is tagged `builds/ios/<n>`: **dropped**, because the build number is already the commit count on `main`. The GitHub Release stays a step in the skill. Originally: a cron at 03:00 Europe/Bucharest that builds only if `main` moved since the last nightly, plus `workflow_dispatch`; the tag workflow with build reuse. Each upload is tagged `builds/ios/<n>`, like Wikipedia's `alphas/N`. Optional `preview:ios` label for branch builds, one-shot as in t3code. *M, med.*
9. ✅ **#96 — Landing CD** (D4-A; `VERCEL_TOKEN` secret + `VERCEL_ORG_ID`/`VERCEL_PROJECT_ID` vars in the `production` env; `landing:deploy` now builds locally because `releases/` sits outside `apps/landing`): `landing.yml`, a guard on `landing:deploy`, `app-status` skill + `docs/app-status.md` updated for "status ships on merge", optional `app-status.yml`. *S, low.*
10. **Play** (blocked on the Play Console): GPP, keystore and service-account secrets, internal track from tags, promotion, notes from the file (≤ 500). *M, med.*

Phases 1–4 are independent of each other and cheap. Doing them before 1.2 removes most of the pain from this release. 5–9 can follow over the next release cycle.

## Secrets (names only; values in 1Password `busu`, never in git)

| Name | Where | Used by |
|---|---|---|
| `ASC_KEY_ID`, `ASC_ISSUER_ID`, `ASC_KEY_P8` | GitHub env `release` + `~/.appstoreconnect/private_keys/` locally | upload, `asc` |
| `SENTRY_AUTH_TOKEN` | GitHub env `release` (the Mac runner can use `~/.sentryclirc`) | dSYMs, R8 mapping, Sentry releases |
| `VERCEL_TOKEN`, `VERCEL_ORG_ID`, `VERCEL_PROJECT_ID` | GitHub env `production` | landing deploy |
| `PUBLIC_CONVEX_URL` | repo variable | landing build |
| `MAPBOX_ACCESS_TOKEN` | repo secret | Android release build (debug tolerates a blank one) |
| `ANDROID_KEYSTORE_B64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, `PLAY_SERVICE_ACCOUNT_JSON` | GitHub env `release` | phase 10 |

Environment branch policies keep `release` to `v*` tags and `production` to `main`.

## Risks and edge cases

- **The Mac runner executes PR code with Mihai's keychain.** That's fine for a private, single-author repo. If the repo ever goes public or takes outside PRs, PR jobs must move to hosted runners first.
- **Build reuse on the tag.** A nightly and a tag build of the same commit share a build number, so a second upload would be rejected as a redundant binary. The workflow must reuse, or skip the upload when the build exists. That's also the point: ship the binary that was QA'd.
- **Whether ASC requires build numbers to *increase* within a version.** If it does, `preview:ios` branch builds (whose commit count can be lower than `main`'s) need `max(main, branch)` or a `.run` suffix. Verify on the first preview build.
- **Notes drift.** `listing.md`, `release-x.y.md` and App Store Connect must stop holding notes, or the duplication comes back. The schema fails CI on missing languages and over-long Play text.
- **Changelog before approval.** An unreleased version stays hidden (`released: ~`) until step 8, so the website never announces a version users can't get.
- **Backend ordering.** Apps reach users only after the prod deploy. `release:status` flags it, and `release:submit` refuses while `deployed/prod` is behind the tag's backend diff.
- **Without required reviewers,** a mistaken tag push starts an upload. That's harmless: it only reaches TestFlight internal. Submit and release are separate, explicit steps.
- **Mac asleep:** release jobs wait. `release:status` shows queued jobs.

## Open questions for Mihai

1. D1–D8: pick an option for each (the recommendations are marked).
2. Should nightly TestFlight go to the internal group only (auto-distribute), or also to a small external group (each new version needs beta review)?
3. Should the Mac stay awake/plugged in as a runner (`pmset`, or Amphetamine), or are queued jobs fine?
4. Submit with **manual** release (Mihai taps release after approval) or automatic + phased? 1.1 left it open.
5. Should phases 1–4 go in before 1.2, or 1.2 ship the current way?
6. Archive `review/ci-cd-release-flow.md` into `docs/shipped/` as superseded, or delete it?

## Testing plan

- **CI:** open one PR each touching only docs, only landing, only Android, and only iOS. The right jobs run or skip and `ci` is green. Break lint, a missing RO string and an Android key once each to see them fail.
- **Merge driver:** replay the 1.1 conflict (two branches each adding keys). It merges clean, and a same-key edit still conflicts.
- **Notes:** `release:notes 1.1.0 appstore ro` matches what was pasted into App Store Connect for 1.1. The changelog page renders in RO and EN, and unreleased versions are hidden.
- **ASC:** a dry run on 1.1.0: set the What to Test of build 396, read back the version's What's New, and don't submit.
- **`release.yml`:** first run on a `v1.1.1-rc.1` tag marked prerelease, or via `workflow_dispatch` with `dry_run`. It should reuse the existing build, skip the submit, and draft the GitHub Release.
- **Landing CD:** a no-op change to `apps/landing` deploys from `main`; `curl -sI https://www.busu-cluj.app/status.json` shows the new deploy.

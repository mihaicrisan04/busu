# CI/CD and release flow

> **Status:** in-review (branching done; CI needs a deeper investigation before any phase starts) · **Updated:** 2026-10-26

## Goal

Every PR is checked automatically, every merge produces something testable, and a store release is a version bump plus a tag instead of a laptop ritual. Modeled on t3code's flow (`/Users/mihai/dev/personal/t3code`, `.github/workflows/ci.yml`, `release.yml`, `docs/operations/release.md`), scaled down to one maintainer and native apps. Replaces `backlog/ci-checks.md`.

## Context

- No `.github/workflows` today. PR template added 2026-10-26 (`.github/pull_request_template.md`); conventional PR titles adopted the same day (`busu-cluj-conventions`).
- Repo is **private**: GitHub Free gives 2,000 Actions minutes/month and macOS minutes count 10×, so ~200 macOS minutes, about 20 iOS builds. iOS jobs must be path-filtered, opt-in, or on a self-hosted Mac.
- Releases today are manual: `mise run ios:archive` (local Apple Distribution cert, build number = `git rev-list --count HEAD`, dSYMs to Sentry), `mise run android:bundle` (needs local `keystore.properties`), `mise run landing:deploy` (Vercel CLI), Convex via `packages/backend/selfhost/env.sh prod bunx convex deploy`. Versions are hard-coded: `MARKETING_VERSION` in `apps/ios/project.yml`, `versionName` in `apps/android/app/build.gradle.kts`.
- Signing trap (memory `ios-distribution-signing`): Xcode **cloud-managed** signing breaks on the "Ş" in the team name. CI must use a manually imported Apple Distribution `.p12` + App Store profile, which is the same local-signing path that works today. Xcode Cloud is out for the same reason.
- Backend is self-hosted Convex on Hetzner/Dokploy (`active/self-hosted-convex-migration.md`); prod deploy needs `CONVEX_SELF_HOSTED_URL` + admin key. Prod deploys need explicit approval (AGENTS.md safety rules).
- Build-time secrets CI would need (names only): `MAPBOX_ACCESS_TOKEN` (android `local.properties`), `PUBLIC_CONVEX_URL` (landing), Android upload keystore, App Store Connect API key, Apple Distribution `.p12` + profile, Sentry auth token, Convex prod admin key.

## Decided 2026-10-26 — trunk-based with release branches

Like t3code (`release/mobile-1.4` there): `main` is the only work branch, every PR squash-merges into it, releases live on `release/x.y` branches and `vx.y.z` tags. Written into `busu-cluj-conventions` and AGENTS.md. PR bodies end with the model/harness line (this repo opts in).

### Migration (done 2026-10-26 except the last step)

1. ✅ Final `develop` → `main` sync, PR #76 (merge commit `a73d8a4`).
2. ✅ Open PR #74 retargeted to `main`.
3. ✅ Repo settings: squash only, squash commit = PR title + body, branches auto-delete on merge. Default branch was already `main`.
4. ✅ `release/1.0` pushed from tag `v1.0.0` (27724ff) for 1.0.x hotfixes.
5. ⏳ Delete `develop` once Mihai confirms.

Nothing deployed from branches before or after: app environments come from the build configuration (iOS Debug → `api.dev.busu-cluj.app`, Release → `api.busu-cluj.app`; Android `debug` gets the `.dev` suffix and dev URL), landing prod deploys go through the Vercel CLI (no Git link), Convex through `selfhost/env.sh`.

Next store version: per the conventions a release cut from `main` is `x.y.0`, so the next submission is 1.1.0, unless it's a hotfix cherry-picked onto `release/1.0`.

## Decision — where CI runs (keep it cheap)

**Needs a dedicated investigation before phase 1** (Mihai, 2026-10-26): real GitHub Free quota and macOS multiplier for this private repo, whether the self-hosted platform fee actually shipped, Bitrise/Codemagic/Cirrus free tiers, and the measured duration of each job (`ios:build`, `android:build`+tests, js lint/typecheck) to turn that into monthly cost. Keep it on the cheap end. What's known so far:

- Private repos on GitHub Free get a monthly minute quota; macOS minutes are billed at a large multiplier (historically 10×), so hosted iOS builds eat it quickly. Linux jobs (js, android) are cheap.
- GitHub announced a ~$0.002/min platform charge for self-hosted runners on private repos from March 2026 (~2 cents per 10-minute iOS build), and up to 39% cuts on hosted runner prices from January 2026.
- Public repos get Actions free, including macOS.

Options, cheapest first:

- **A. Self-hosted runner on Mihai's Mac for iOS, hosted Linux for the rest (recommended).** Near-free; local Distribution cert already works. Builds only run while the Mac is awake.
- **B. Path-filtered hosted macOS, iOS job only on release tags + a `ci:ios` label.** No machine to keep awake; spends quota only when asked.
- **C. Make the repo public.** Unlimited free minutes; a product/IP decision, not a CI one.
- **D. Third-party mobile CI (Bitrise, Codemagic free tiers).** Another vendor to configure; only if A and B fall short.

## Phases (each a PR, in order)

### 1. CI checks — S effort, low risk

`.github/workflows/ci.yml` on `pull_request`, with a `changes` job (`dorny/paths-filter`) so jobs only run for what the PR touched, and a final `check` job that passes when every job passed or was skipped (the one required status check, as in t3code).

- **js** (ubuntu): `oven-sh/setup-bun` pinned to `packageManager` (bun 1.3.14; also pin mise's `bun = "latest"` to match) → `bun install --frozen-lockfile` → `bun run lint` → `bun run typecheck` → landing build. Paths: `apps/landing/**`, `apps/store-shots/**`, `packages/backend/**`, root configs.
- **android** (ubuntu): temurin 21 + `gradle/actions/setup-gradle` → `./gradlew :app:assembleDebug :app:testDebugUnitTest`. Mapbox token from secret written into `local.properties`. Paths: `apps/android/**`.
- **ios** (per decision 2): `xcodegen generate` → `xcodebuild build -scheme Busu -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO` + swiftlint. Paths: `apps/ios/**`.
- **backend freshness**: fail if `convex codegen` changes committed `_generated`.
- **pr-size** labels (`size:XS`–`XXL`, t3code's `.github/workflows/pr-size.yml` thresholds), cheap and useful for keeping PRs small.

### 2. Landing CD — S effort, low risk

Connect `apps/landing` to Vercel's Git integration: preview URL on every PR touching it, production on merge to `main`. Retire `mise run landing:deploy` (or keep it as a manual escape hatch).

### 3. iOS "nightly" to TestFlight — M effort, medium risk (signing)

`.github/workflows/ios-testflight.yml` on push to `main` (paths `apps/ios/**`), plus `workflow_dispatch` and a `preview:ios` PR label (t3code's `preview:mac` idea: one-shot label, removed after the build) for testing a branch on a real phone before merging.

- `actions/checkout` with `fetch-depth: 0` (build number = commit count).
- Import `.p12` into a temporary keychain + install the App Store profile; switch `project.yml` Release to manual signing for CI only (`CODE_SIGN_STYLE=Manual` override on the xcodebuild line, not in the file).
- Archive + export with `ExportOptions.plist`, upload with `xcrun altool`/`notarytool`-style App Store Connect API key (`.p8` secret), not an Apple ID password.
- dSYMs to Sentry with `SENTRY_AUTH_TOKEN`.
- Reuse the script: move the body of `mise run ios:archive` into `apps/ios/scripts/archive.sh` so local and CI run the same thing.

### 4. Android internal track — M effort, medium risk

Blocked on the Play Console account (`review/google-play-release.md`, phase 0). Same trigger shape as iOS: `./gradlew bundleRelease` with the keystore from secrets, upload to the **internal** track with Gradle Play Publisher or `r0adkll/upload-google-play` (service-account JSON secret), R8 mapping to Sentry.

### 5. Backend deploy behind an approval gate — S effort, medium risk (prod)

`.github/workflows/backend-deploy.yml` on push to `main` (paths `packages/backend/**`), running `bunx convex deploy` against the self-hosted prod URL. The job uses a GitHub **environment** `production` with Mihai as required reviewer, so every prod deploy still needs his click, which keeps the AGENTS.md rule intact. Admin key lives only in that environment's secrets.

### 6. Release workflow — M effort, low risk

- `chore(release): x.y.z` PR bumps `MARKETING_VERSION` and `versionName` together (a `mise run release:bump x.y.z` task does both).
- After merge, cut `release/x.y` and push tag `vx.y.0`; hotfixes are cherry-picked onto the branch and tagged `vx.y.z` (see `busu-cluj-conventions`).
- Pushing tag `vx.y.z` runs `release.yml`: builds that exact commit, uploads iOS to App Store Connect and Android to Play production (draft / staged rollout), and publishes a **GitHub Release** with generated notes. With squash merges and conventional titles, the generated notes are already a readable changelog; `.github/release.yml` can group them by label later.
- Store submission (What's New, phased release, "Submit for Review") stays a manual click in App Store Connect / Play Console. Automating that is a later step (fastlane `deliver`) and not worth it yet.

## Risks and open questions

- **Android `versionCode` on release branches.** It's `git rev-list --count HEAD`; a hotfix tagged on `release/x.y` can count lower than builds already uploaded from `main` to the internal track, and Play requires codes to only go up. iOS is fine (build numbers only need to be unique per version). Fix before phase 4: e.g. derive from `github.run_number`, or reserve a range (`major*1_000_000 + count`).

- Distribution `.p12` export from the keychain: the CN contains "Ş"; verify the imported identity signs and `codesign --verify --strict` passes in CI before trusting it (first run of phase 3).
- Self-hosted runner security if the repo ever goes public or takes outside PRs: switch PR jobs to hosted runners then.
- Is a TestFlight build on every iOS merge too much noise? Alternative: nightly cron that builds only if `main` moved (t3code's nightly model).
- Mihai: where CI runs (above), and whether phase 5 is wanted at all or backend deploys stay manual.

## Testing plan

- Phase 1: open a PR touching each app and one touching only docs; confirm the right jobs run/skip and `check` goes green; break lint on purpose once to see it fail.
- Phase 3: first run via `workflow_dispatch`; build appears in TestFlight with the expected build number; Sentry shows the dSYMs.
- Phase 5: a no-op backend change asks for approval, deploys after it, and the apps keep working against `api.busu-cluj.app`.
- Phase 6: dry run with a `v1.0.1-rc.1` tag marked prerelease before the real 1.0.1.

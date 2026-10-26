# Google Play release — Busu Cluj Android 1.0

> **Status:** in-review (blocked on Mihai: Play Console account + testers) · **Updated:** 2026-10-23

## Goal

Ship `apps/android` (package `com.mihaicrisan.busucluj`, v1.0.0) on Google Play. It should match the iOS release: same feature set (see `active/android-ios-release-parity.md`) and the same v1 decisions (free, no accounts, consented PostHog + Sentry, RO + EN, worldwide). This plan sits next to `review/app-store-release-checklist.md` and replaces section D of `review/android-parity-and-release.md`.

## Already done (verified 2026-10-23)

- **Release build:**
  - R8 is on.
  - `mise run android:bundle` produces a signed AAB, or refuses to run when `keystore.properties` is missing.
  - The Sentry Gradle plugin uploads the R8 mapping on release builds. Verified: `UPLOADED … (Proguard mapping)` landed in `busu-android`.
  - The `versionCode` is the commit count, the same scheme as the iOS build number (359 at `0d9ac3e`).
- **Play technical requirements:**
  - `targetSdk 36` meets the requirement that applies to new apps and updates from 2026-08-31.
  - Every native library is 16 KB page aligned. Checked with `zipalign -c -P 16` and `llvm-objdump` (`align 2**14`), including the new `libsentry*.so`.
  - Release builds use `api.busu-cluj.app` and `ENVIRONMENT=production`. A release build fails if the Mapbox token is missing.
- **App icon:** the adaptive icon with a monochrome layer, and a separate dev icon colour.
- **Live pages:** privacy, terms and help, in RO and EN. The privacy policy already covers PostHog and Sentry.

## Phase 0 — account & testers (Mihai, has lead time)

- [ ] **Play Console developer account.** The fee is $25, once. You have to verify your identity with a government ID, an address and a phone number.
  - **Personal accounts created after 2023-11-13** must run a **closed test with at least 12 testers opted in for 14 consecutive days** before they can apply for production access. Google then reviews the application, which typically takes a few days.
  - **Organization accounts** (they need a D-U-N-S number, so a legal entity) are exempt from that test.
  - An existing personal account created before 2023-11-13 is also exempt.
- [ ] **12+ testers for 14 days** (personal account only). Use a Google Group or an email list of Gmail accounts, collect the opt-ins through the testing link, and keep everyone opted in for the whole 14 days. The `/android` waitlist on busu-cluj.app is a natural source. Plan the timeline from day 0 of the closed test: day 14 is the earliest you can apply, and production follows Google's review.
- [ ] **Upload key:** run `keytool` locally and keep the keystore and its passwords in 1Password. `keystore.properties` points at the keystore and is gitignored. Enrol in **Play App Signing** so Google holds the app signing key and a lost upload key can be reset.

## Phase 1 — store listing (RO primary, EN)

- [ ] **Text:**
  - title: max 30 characters, "Busu Cluj"
  - short description: max 80 characters, new; iOS has no equivalent field
  - full description: max 4000 characters
  - Reuse the copy from `assets/app-store/listing.md`, minus anything iOS-specific: Live Activities, "App Store" and the leave-home Friday reminder (Android sends it at 07:30).
  - Add a line saying the app is **unofficial**, not affiliated with CTP Cluj-Napoca. That covers Play's impersonation / government-affiliation policy.
- [ ] **Graphics:**
  - 512×512 icon, 32-bit PNG
  - 1024×500 feature graphic
  - 2–8 phone screenshots, 9:16, at least 1080px on the short side
  - Extend `apps/store-shots` with an Android frame. It already composes the iOS set with Playwright; feed it emulator captures.
- [ ] Category **Maps & Navigation**, contact email `crisanmihai2004@gmail.com`, website `https://busu-cluj.app`, privacy policy URL.

## Phase 2 — Play Console declarations

- [ ] **Data safety:**
  - **Collected:**
    - App activity → app interactions (PostHog)
    - App info & performance → crash logs and diagnostics (Sentry)
    - Device or other IDs → the random install id
  - Purposes: analytics, plus app functionality for crash fixing. The data is **not shared**: PostHog and Sentry act as processors. It's **encrypted in transit**. **Collection is optional**, because the user opts in during onboarding and can turn it off in Settings.
  - **Location is not collected.** It's used on device only for the map and never leaves the phone.
  - There's no account, so there's nothing to delete.
- [ ] **Content rating (IARC):** answer no to everything → PEGI 3 / Everyone.
- [ ] **Target audience:** 13+, to stay out of the Families policy. **Ads:** none. **App access:** everything works without signing in.
- [ ] **Permissions:**
  - foreground location: no special declaration needed
  - `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `INTERNET`
  - no exact alarms and no background location
- [ ] **Government apps / news / financial features:** none of these apply. Ticket buying hands off to the SMS app or 24pay, with no payments inside the app.

## Phase 3 — testing tracks

- [ ] **Internal testing:** upload the first AAB from `mise run android:bundle` and check the Play pre-launch report (crawler crashes, accessibility, 16 KB).
- [ ] **Real-device pass** on Mihai's Android phone:
  - haptics
  - sheet drag
  - the location prompt
  - the Friday notification tap (it only fires 05:00–12:00 on Fridays; a debug trigger would help)
  - the 24pay and SMS handoff
  - RO and EN, light and dark
- [ ] **Closed test:** 12+ testers × 14 days (personal account only). Updates during the test are fine; the clock is per tester's opt-in.
- [ ] **Production:** staged rollout of 20% → 100%, available worldwide like iOS.

## Phase 4 — launch

- [ ] Point the landing `/android` waitlist page at the Play listing, and email the waitlist (the draft needs Mihai's OK before it goes out).
- [ ] Release PR `develop` → `main`, then tag. One tag can cover both stores, or the Android build gets its own tag, e.g. `android-v1.0.0`. **Decide.**

## Decisions

- **2026-10-23:** **new personal account**, so the 12-tester × 14-day closed test applies. Testers will be Wolfpack colleagues, friends & family, and the `/android` waitlist. The waitlist invite is drafted with `write-as-me` and needs Mihai's OK before sending.

## Open questions (Mihai)

1. Tagging: one release tag for both stores, or a separate Android tag?

## Sources

- [App testing requirements for new personal developer accounts](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en)
- [Target API level requirements](https://developer.android.com/google/play/requirements/target-sdk)
- [Android developer verification rollout](https://android-developers.googleblog.com/2026/03/android-developer-verification-rolling-out-to-all-developers.html)

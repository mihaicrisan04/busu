# iOS next submission (1.0.1) — store-side checklist

> **Status:** needs-shaping · **Updated:** 2026-10-26

Things to change in App Store Connect when the first update is submitted. None of them block anything today. The code-side fixes are in `ios-post-release-ui-bugs.md`.

## Contact email → mihai@busu-cluj.app

Since 2026-10-26 the public contact is the Resend inbox `mihai@busu-cluj.app` (`review/email-resend.md`). The app's Settings feedback switched in PR #74 and ships with this build. `crisanmihai2004@gmail.com` keeps working, so nothing breaks in the meantime.

- **Apps → Busu Cluj → new version page (left sidebar under "iOS App") → App Review Information → Contact Information → Email.** Only reviewers see it. It's per version, so the live 1.0 entry can't be edited. Also fill in the phone number, which `assets/app-store/listing.md` still marks "fill in".
- **TestFlight → Test Information → Beta App Information → Feedback Email** (testers see this) and **Beta App Review Information → Email**.
- Support URL is `https://busu-cluj.app/help`, which already shows the new address. No change needed.

## Also for this submission

- From 1.0.1 on, phased release is available: use the 7-day rollout (`review/app-store-release-checklist.md`, Phase 6).
- What's New: honest, specific notes in RO + EN (no "bug fixes and improvements").
- `SKStoreReviewController` prompt after a positive moment (post-launch item from the release checklist).

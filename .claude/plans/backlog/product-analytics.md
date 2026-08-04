# Product analytics — PostHog (deferred past v1)

> **Status:** deferred — ships with the Pro/customization update, not v1 (decided 2026-08-02) · **Updated:** 2026-08-02

## Goal

Minimal PostHog integration for retention and usage. Deliberately a *stub*:
core usage + retention only — feature-engagement, reliability, and
Friday-funnel events are explicitly deferred until there's a reason to look
at them.

## Decisions

- **2026-08-02: no analytics in v1.** v1 ships completely clean — best
  possible privacy story ("Data Not Collected" labels if location stays
  on-device), zero extra review surface, no SDK audit. Launch-week signal
  comes from App Store Connect metrics + TestFlight. PostHog lands with the
  **Pro/customization update** (see `monetization.md` roadmap) — that update
  reworks labels/privacy anyway (IAP, trader flip), so the analytics label
  change rides along instead of dirtying v1.
- **PostHog over alternatives** (2026-08-01), anonymous mode. Rejected:
  TelemetryDeck (privacy posture is nice but weaker funnels, and no feature
  flags — PostHog flags are a free future kill-switch, e.g. the hardcoded
  Vinerea Verde policy in `ios-friday-free-tickets-notification.md`).
- **Scope: core usage + retention only.** DAU/WAU, D1/D7/D30 retention,
  onboarding completion, sessions/user. Nothing else in v1.
- **Anonymous events only** — no person profiles, no identify calls, no session
  replay, nothing linked to identity. Cheaper (anonymous events bill ~4× lower)
  and keeps the App Store privacy story simple.

## Configuration (for the implementation plan)

- SDK: `posthog-ios` via SPM.
- **EU cloud**: host `https://eu.i.posthog.com` (GDPR data residency).
- `personProfiles: .never` — anonymous events only.
- Application lifecycle autocapture ON (free `Application Opened / Installed /
  Updated / Backgrounded` events → DAU + retention with zero custom code).
- Session replay OFF, screen-view autocapture: decide at implementation
  (SwiftUI screen autocapture is noisy; likely off, revisit if needed).
- API key is a public write-only key — fine embedded in the app; keep it out of
  git anyway via xcconfig/Info.plist substitution for tidiness.

## Event set (v1 — keep it this small)

| Event | Source | Answers |
|---|---|---|
| `Application Installed / Opened` | autocapture | DAU, D1/D7/D30 retention, sessions |
| `onboarding_completed` | manual | activation rate (install → onboarded) |

That's it. One manual event. Deferred (listed so they don't sneak in):
feature engagement (route/stop/favourites/search), reliability (API errors,
cold start), Friday-reminder funnel.

## App Store / privacy implications (for the Pro-update submission)

- **Nutrition labels**: Usage Data → Product Interaction, **not linked to
  identity**, not used for tracking. No ATT prompt (no cross-app tracking, no
  ad SDKs).
- **Privacy policy** (busu-cluj.app/privacy) must name PostHog, what's
  collected (anonymous usage events, EU-hosted), and retention.
- **Privacy manifest**: verify `posthog-ios` bundles its own
  `PrivacyInfo.xcprivacy` (it should as of 3.x) — check in the Xcode
  Organizer aggregate privacy report before submission.
- **GDPR posture**: anonymous, no-profile events without a consent banner is
  the standard pragmatic indie posture. Recommended anyway: a Settings toggle
  "Share anonymous usage stats" (default on) wired to
  `PostHogSDK.shared.optOut()` — cheap goodwill, honest, and future-proof.

## Open questions

- Screen-view autocapture on or off for SwiftUI?
- Ship the opt-out toggle in v1 Settings, or add in 1.0.x?

## Refs

- ties to: `review/app-store-release-checklist.md` (nutrition labels, privacy
  manifest, privacy policy), `docs/shipped/ios-onboarding.md` (where
  `onboarding_completed` fires)

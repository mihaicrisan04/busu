# User auth — deliberately deferred (decision record)

> **Status:** needs-shaping (parked by product decision 2026-07-31) · **Updated:** 2026-07-31

## Decision (2026-07-31)

**No user accounts for v1.** The mocked "Sign in — Soon" row was removed from
`SettingsView` (branch `mihai/de-mock-account-section`). The app stays fully
anonymous, keyed by the install's device UUID (`favorites`, `userPreferences`).

## Why — nothing on the release path needs identity

- **Monetization**: going native StoreKit 2 — entitlements are tied to the
  Apple ID (`Transaction.currentEntitlements`), restore is automatic,
  zero backend accounts needed. Only external payments (Polar/Stripe) would
  need accounts, and that path was rejected.
- **Cross-device sync**: payload is a list of route IDs + a couple toggles —
  iCloud key-value store / CloudKit solves it natively, free, no sign-in
  screen (~a day of work if ever wanted; not required for release).
- **Backend personalization**: none exists — all queries serve anonymous
  public transit data.
- **Notifications**: need a push token, not an account.
- **Admin dashboard**: needs *admin* auth only — a separate, tiny concern.

Costs avoided: App Store 5.1.1 mandatory in-app account deletion + extra
review scrutiny, sign-in/merge/sign-out/token surface area, worse privacy
label.

## If revisited later

Trigger: a concrete feature that requires server-side identity (community
features, non-Apple payments, admin-visible profiles). The full implementation
plan (Clerk Apple+Google, anonymous-first merge, `ownerId` keying, authed
Convex mutations via `ctx.auth.getUserIdentity()`) was drafted 2026-07-31 —
recover it from git history: `.claude/plans/review/ios-clerk-auth-profile.md`.

- `auth.config.ts` stays scaffolded in the repo (harmless).
- `userPreferences.clerkUserId` field + `by_clerk_user` index stay reserved
  in the schema.

## Refs

- https://clerk.com/docs/ios/reference/native-mobile/integrations/convex
- https://docs.convex.dev/auth/clerk
- `.claude/docs/stack-decisions.md`

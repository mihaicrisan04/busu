# Monetization

> **Status:** needs-decision (strategy researched 2026-07-23; payment rail decided 2026-07-31: **native StoreKit 2**, not Polar/Stripe — no user accounts needed, entitlements ride the Apple ID; see backlog/clerk-auth-deferred.md) · **Updated:** 2026-07-31

## Goal

Pick and ship the monetization model. Constraint: this is a hard space — Google
Maps (free transit directions) and CTP Cluj (free schedules) sit next door, so
paid value must be the live vehicle map, the UX, and convenience features, never
basic information access.

## Market research (2026-07-23, full report in conversation)

- **Nobody has built a real consumer business on transit subscriptions.**
  Transit's Royale ($4.99/mo / $24.99/yr) survives by keeping the core —
  including favourites — generously free and gating only power/cosmetic extras.
  Citymapper's paywall failed into a fire-sale to Via (all premium features made
  free after). Moovit is ads + B2B data, consumer app is a funnel.
- **Time-interval free access (Mihai's draft): rejected by research.** No
  precedent anywhere; reads as crippleware to users and App Review; fails at the
  exact moment of need (bus at 22:15 → degraded app → uninstall).
- **A 2-favourite cap is too stingy** — commuters need 3-4 lines; a punitive cap
  drives 1-star reviews. If capping, 4-5 free feels generous while still
  upselling power users.
- **Realistic revenue**: low thousands €/yr at best (Cluj metro ~400k, few
  thousand actives, 2-5% conversion). Frame as covering Convex + coffee and a
  supporter relationship, not a business.
- **Romanian anchors**: Spotify 26 RON/mo, Netflix 31-58 RON/mo — a monthly sub
  for a one-city utility is a hard sell against those.

## Recommended model (to confirm)

**One-time "Pro" unlock, ~30-50 RON (~€6-10), StoreKit 2.**

- Free forever: live map, schedules, alerts, up to **4-5 favourites**.
- Pro: unlimited favourites, home-screen widgets, Live Activities ("bus is 2
  stops away"), arrival push alerts, themes/alt icons.
- Optional later: cheap yearly supporter tier (~50-80 RON/yr) alongside, for
  people who want to keep contributing — cosmetics + goodwill, à la Royale.
- No ads, ever (negligible revenue at this scale, kills the premium feel).

## Implementation notes (from earlier research, still valid)

- StoreKit 2 in-app; consider RevenueCat for receipts/webhooks → Convex.
- `entitlements` table in Convex as single source of truth (also fed by Polar
  webhooks if web checkout ever happens — probably skip for v1).
- Convex has official components: `@convex-dev/polar`, Stripe component.
- **Favourites today are local SwiftData only** — the Convex `favorites` table
  exists but is unwired (found 2026-07-23 during the favourites-bug diagnosis).
  Entitlement-capped favourites work fine locally; wire sync when Clerk lands.
- Ties to the release track: choosing trader vs non-trader for the **EU DSA
  declaration** flips the moment monetization ships (trader = address+phone
  published on the EU product page). Shipping v1 free + non-trader, adding Pro
  in an update after switching to trader, is a valid sequencing.

## To decide (Mihai)

1. Confirm: drop time-interval gating? (strongly recommended)
2. Free favourites cap: 4? 5? unlimited-free-with-Pro-for-widgets instead?
3. One-time Pro vs supporter subscription vs both — and the price point.
4. Ship v1 fully free (non-trader DSA) and add Pro later, or launch with Pro?

## Refs

`.claude/docs/stack-decisions.md` · convex.dev/components (polar, stripe) ·
blog.transitapp.com/sustainable-for-the-long-haul · Citymapper/Via coverage ·
`app-store-release-checklist.md`

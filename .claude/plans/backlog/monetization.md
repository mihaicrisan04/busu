# Monetization

> **Status:** needs-shaping (strategy **decided** 2026-08-01; implementation plan for the Pro update not yet drafted) · **Updated:** 2026-08-01

## Decision (2026-08-01, confirmed by Mihai)

**Launch fully free; add a one-time Pro unlock in a later update.** This
supersedes the earlier open questions (all four resolved below).

- **v1 ships fully free** — no IAP SKUs, no gates anywhere, **unlimited
  favourites**, non-trader DSA declaration. Rationale: you can't convert users
  you don't have; a zero-IAP first submission is the smoothest App Review path;
  and the Pro features aren't built yet anyway.
- **Time-interval gating: dropped.** No precedent, reads as crippleware, fails
  at the exact moment of need.
- **Favourites: free and unlimited, forever.** A 1–2 cap bites the median
  commuter — the person who 1-stars, not the person who pays; a generous cap
  converts nobody. Either way favourites are not the revenue lever. Pro is
  purely additive; nobody can feel robbed of a widget they never had.
- **Pro = one-time unlock, 29.99 RON (~€6), StoreKit 2 non-consumable.**
  Impulse-buy territory against Romanian anchors (Spotify 26 RON/mo). Price can
  rise later — grandfather early buyers (free goodwill marketing). No
  subscription as the primary vehicle: a monthly sub for a one-city utility is
  dead next to those anchors, and one-time converts at multiples of tip-jar or
  sub rates in this category.
- **Pro contents** (all additive, none exist today): home-screen widgets (next
  departures at favourite stops), themes / alt icons / extra bus-pin styles;
  then Live Activities ("bus is 2 stops away") and arrival push alerts as they
  land — those two are the real conversion drivers.
- **Supporter yearly (~49.99 RON/yr, includes Pro entitlements + a cosmetic
  badge): later, only if demand shows.** Don't launch two SKUs at once —
  choice paralysis and extra review surface for zero revenue.
- **No ads, ever** — negligible revenue at this scale, kills the premium feel.
- **Revenue framing:** hundreds to low-thousands €/yr — the app pays for its
  servers and coffee. That *is* the win condition for a one-person one-city
  app; every precedent (Citymapper) says squeezing harder kills the app.

## Roadmap

1. **v1 (now):** fully free, non-trader DSA, zero monetization work.
2. **Pro update:** flip DSA to trader + sign the Paid Applications Agreement
   (banking/tax verification has days-to-weeks lead time — start early), build
   widgets + cosmetics, ship the one-time Pro at 29.99 RON. Entitlement check
   is on-device `Transaction.currentEntitlements` — no accounts, no backend.
   Advertise Live Activities/alerts as "coming to Pro". **PostHog analytics
   lands in this update too** (deferred from v1, 2026-08-02 —
   `backlog/product-analytics.md`): the labels/privacy rework it needs rides
   along with the IAP + trader changes.
3. **After:** Live Activities + arrival push alerts land into Pro. This is the
   real work — needs APNs push infra driven from Convex.
4. **Optional later:** supporter yearly, only if people ask to give more.

## Market research (2026-07-23, kept for the record)

- **Nobody has built a real consumer business on transit subscriptions.**
  Transit's Royale ($4.99/mo / $24.99/yr) survives by keeping the core —
  including favourites — generously free and gating only power/cosmetic extras.
  Citymapper's paywall gated core routing, failed into a fire-sale to Via (all
  premium features made free after). Moovit is ads + B2B data.
- **Closest working analogy: indie weather apps** (CARROT etc.) — one-utility
  apps where free covers the basics and payment unlocks widgets, notifications,
  cosmetics. That model demonstrably converts because paid features are
  additive conveniences, not withheld information.
- **Realistic numbers**: Cluj metro ~400k, a few thousand actives at best,
  2–5% conversion → low thousands €/yr ceiling.
- **Romanian anchors**: Spotify 26 RON/mo, Netflix 31–58 RON/mo.

## Implementation notes (for the future Pro-update plan)

- StoreKit 2 in-app, non-consumable product; `Transaction.currentEntitlements`
  on-device is the source of truth — no RevenueCat/backend needed at this
  scale (revisit only if web checkout or cross-platform ever matters; Convex
  has `@convex-dev/polar` + a Stripe component).
- **Favourites are local SwiftData** — the Convex `favorites` table exists but
  is unwired. Irrelevant to monetization now that favourites are uncapped.
- Cosmetics foundation already shipped: `bus-pin-style-setting.md` — extra pin
  styles are a cheap Pro line-item.
- DSA trader flip + Paid Applications Agreement are the release-side
  prerequisites — tracked in `../review/app-store-release-checklist.md`
  (Phase 0).

## Refs

`.claude/docs/stack-decisions.md` · `backlog/clerk-auth-deferred.md` (why no
accounts are needed for entitlements) · `review/app-store-release-checklist.md`
· blog.transitapp.com/sustainable-for-the-long-haul · Citymapper/Via coverage

# Monetization — Polar vs Stripe vs StoreKit

> **Status:** needs-shaping (decision doc) · **Updated:** 2026-06-12

## Research so far (June 2026)

- Convex has **official components for both**: `@convex-dev/polar` and a Stripe component (https://www.convex.dev/components) — webhook sync into Convex tables, type-safe subscription state, reactive entitlement updates on clients.
- **Polar** = merchant of record: handles EU VAT/global tax (we're RO-based, this is real money/time), customer portal, simple pricing models. Best fit for indie single-product subscriptions.
- **Stripe** = payment processor: maximum control (dunning, trials, per-seat), but tax compliance is ours.
- **The iOS constraint is the actual decision driver**: digital features unlocked in-app generally must use StoreKit 2 (or RevenueCat as a wrapper) per App Store rules. US allows external purchase links post-Epic; EU has DMA alternative terms; both add UX friction and review risk.

## Likely shape (to validate)

- in-app subscription via **StoreKit 2** (consider RevenueCat for receipts/webhooks → Convex)
- web checkout via **Polar** for people who land from the landing page
- one `entitlements` table in Convex as the single source of truth, fed by both webhook streams

## To decide first

- what is actually premium? (ideas: arrival predictions, widgets/live activities, offline schedules, multi-city) — pricing follows from that
- is web checkout even worth it for v1, or StoreKit-only first?

## Refs

`.claude/docs/stack-decisions.md` · https://www.convex.dev/components/polar · https://www.convex.dev/components/stripe

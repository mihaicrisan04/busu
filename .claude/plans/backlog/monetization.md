# Monetization

> **Status:** needs-shaping (strategy **decided** 2026-08-01; widget design sketched 2026-10-28, Pro-update plan not yet drafted) · **Updated:** 2026-10-28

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
   Advertise Live Activities/alerts as "coming to Pro". ~~PostHog analytics
   lands in this update too~~ — moved into v1 on 2026-10-18
   (`active/product-analytics.md`), so the labels rework already happened.
3. **After:** Live Activities + arrival push alerts land into Pro. This is the
   real work — needs APNs push infra driven from Convex.
4. **Optional later:** supporter yearly, only if people ask to give more.

## Widgets — how they'd work (sketch, 2026-10-28)

The headline Pro feature. Nothing exists yet on either platform: `apps/ios/project.yml` has one `application` target, no extension, no App Group.

**What the data can honestly show.** Timetables are terminal departures only (ctpcj.ro CSVs: `LocalSchedule.inDepartures`/`outDepartures`). Live positions come from Tranzy. So:

- "Next departures of line X from its terminal": exact, fully offline, computed from the local timetable.
- "Next buses at stop S": live ETA when the widget last refreshed, otherwise a schedule estimate (terminal time + stop offset from `stop_times`). The UI must mark which one it is (live dot vs clock glyph), the same way the app does.

**Widget kinds** (start with the first two):

1. **Line, small/medium.** A favourite line + direction, next 3 departures from the terminal. Configured with an `AppIntentConfiguration` whose line picker lists favourites first. Interactive "swap direction" button (iOS 17 `Button(intent:)`).
2. **Stop, medium.** A chosen station, next arrivals for every line, live when fresh.
3. **Lock screen / StandBy accessories** (circular + rectangular): "35 · 4 min". Cheap once 1 and 2 exist.
4. **Later: Live Activity** for a tracked bus ("2 stops away"). Needs APNs push from Convex, which is the big step in the roadmap.

**Refresh model.** WidgetKit gives roughly 40–70 reloads a day. Schedule widgets don't need any: the timeline provider emits one entry per upcoming departure for the next few hours, all from local data. Stop widgets fetch live arrivals in `getTimeline` (one Convex HTTP query) and fall back to schedule entries, with the policy at about 15 minutes. The app also calls `WidgetCenter.reloadAllTimelines()` on foreground and when favourites change.

**Plumbing (iOS).**

- New `BusuWidgets` app-extension target in `project.yml`, plus an App Group (`group.app.busu...`) on both targets.
- Move the SwiftData store into the App Group container (`ModelConfiguration(groupContainer:)` in `BusuApp.swift:27`) so the widget reads favourites, routes, stops and schedules directly. This is a one-time store-location migration for existing installs: copy the old store on first launch, or let the sync rebuild it. Favourites are local-only, so they must be copied, not resynced.
- Pull the pure model and schedule code the widget needs (`Schedule`, `ServiceDay`, `Countdown`, `RouteMatching`, palette) into a shared framework target, or compile those files into both targets. A shared framework is cleaner once there are more than about 5 files.
- **Gating:** the widget checks `Transaction.currentEntitlements` itself (StoreKit 2 works inside extensions). Without Pro it renders a "Busu Pro" placeholder that deep-links to the paywall. It stays in the gallery so people can find it.

**Android.** Glance `GlanceAppWidget` with the same two kinds, reading the app's local DB, refreshed through `WorkManager` plus `updateAll()` on foreground. Pro on Android means **Play Billing** (one-time in-app product), which this plan hasn't covered yet: it was StoreKit-only. Decide the Android price and whether a purchase should carry across platforms. Without accounts it can't, which is acceptable.

**Effort / risk.** Line widget on iOS: medium, about 3–4 days including the App Group migration, which is the riskiest step because it touches every existing install's store. Stop widget: about +2 days. Android parity: about 3–4 days plus Play Billing. Paywall + StoreKit products + trader/DSA flip: about 2 days of code, plus Apple's banking/tax lead time. **Start the Paid Applications Agreement now. It is the long pole and costs nothing.**

**Open questions for Mihai:** ship widgets in Pro from day one, or a free "line" widget with Pro-only stop and lock-screen widgets (a taste that sells the rest)? Android Pro at the same time, or iOS first?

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

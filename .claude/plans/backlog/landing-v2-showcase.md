# Landing v2 — post-release showcase

> **Status:** needs-shaping · blocked-on-brand-kit-approval + iOS release date · **Updated:** 2026-08-04

## Goal

On iOS release day, the landing flips from waitlist-capture to app-showcase:
App Store badge instead of the waitlist as primary CTA, real product imagery,
and a visible path to the `/android` waitlist for Android visitors. Until that
day the current page ships unchanged — the waitlist is the only pre-launch
conversion and every signup is a launch-day notification.

## Constraints (Mihai, 2026-08-04)

- The generated `assets/brand-kit` landing imagery is **not approved** — do not
  build v2 around it. Only the app icon is usable today. Direction stays
  minimal, like the current page.
- Verified 2026-08-04: the current page already matches `docs/design.md`
  exactly (tokens in `src/styles/global.css` — purples, spacing, radii,
  rounded type). "Make it respect the design system" is a non-item; the open
  questions are copy and imagery, not tokens.

## Ideas to shape (from 2026-08-04 discussion)

- Swap hero waitlist → App Store badge (+ QR on desktop?); keep a low-key
  mailing-list capture somewhere?
- Link `/android` from the main page — decided 2026-08-04: an "Android coming"
  **badge** added at iOS release, linking to the (already-live, deliberately
  unlinked) `/android` waitlist page. Until then `/android` stays unlinked.
- Copy pass: from "coming soon" voice to "get it now" voice; feature-true
  statements (live map, departures, schedules, favourites, Vinerea Verde).
- More pictures: real app screenshots (the PhoneHand mask-bake pipeline is
  documented in `PhoneHand.astro`) rather than generated artwork; possibly a
  second phone/screens section.
- `og.jpg` refresh (brand-kit `landing-social.png` is 1200×630 — pending the
  same approval).
- Footer: "App Store coming soon" text → real store link.
- Release-day choreography: build v2 on a branch, verify on a Vercel preview,
  merge when the app is Pending Developer Release → press Release → verify
  live page.

## Marketing context (decided direction, 2026-08-04)

Primary acquisition target: **students** (~70–100k in Cluj; push planned for
late Sep–Oct 2026 university-year start via faculty/dorm groups, student orgs,
r/cluj, QR posters). Landing itself stays audience-neutral; the student angle
lives in campaigns. Students skew Android → the `/android` waitlist
(`../active/landing-android-waitlist.md`) is the safety net until the Play
Store release. Monetization framing: students are distribution, not revenue —
see `monetization.md`.

## Refs

`../active/landing-android-waitlist.md` · `../active/landing-terms-help-pages.md`
· `../review/app-store-release-checklist.md` · `app-assets.md` (asset approval
gate) · `docs/design.md`

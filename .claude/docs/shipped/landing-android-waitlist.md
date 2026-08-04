# Landing: /android waitlist page

> **Status:** shipped 2026-08-04 · **Updated:** 2026-08-04

## Shipped record

- PR #23 merged to develop; landing deployed via `vercel --prod` and Convex
  backend deployed to prod (both 2026-08-04, explicitly approved). Verified:
  `/android` + `/en/android` live, prod `waitlist:join` accepts
  `platform: "android"` and stays backward compatible with platform-less
  callers.
- Nav + footer wordmark renamed "Busu" → "Busu Cluj" site-wide in the same PR.
- The page is deliberately **unlinked** from the main page — it stays that way
  until an "Android coming" badge is added at iOS release
  (`../../plans/backlog/landing-v2-showcase.md`).
- Still open: phone mock uses the iPhone frame + iOS map screenshot as a
  stand-in — Mihai generates an Android device frame / screenshot later
  (one-image swap; mask-bake commands documented in `PhoneHand.astro`).

## Goal

A standalone `/android` page (RO + EN) with its own waitlist, so Android owners
hitting the site become a Play-Store-launch mailing list. The Android app is in
active development on `mihai/android-app`. The main landing page stays exactly
as it is for now (decided 2026-08-04) — the new page is unlinked from the main
page until the post-release landing update.

## Context

- Waitlist today: `apps/landing/src/components/WaitlistForm.astro` posts
  `{ path: "waitlist:join", args: { email, locale } }` to
  `${PUBLIC_CONVEX_URL}/api/mutation`; backend
  `packages/backend/convex/waitlist.ts` (`join` mutation, dedupe via
  `by_email` index), table `waitlist { email, locale }` in
  `packages/backend/convex/schema.ts`. `convex/_generated` is committed.
- Parallax hand: `apps/landing/src/components/PhoneHand.astro` — hand +
  `phone-frame` + pre-masked `screen-map` images from `public/`, scroll-driven
  via `animation-timeline: view()`. The component documents the ImageMagick
  mask-bake commands for swapping screenshots.
- Copy: `src/i18n.ts`. Design: `docs/design.md` — minimal, flat, rounded,
  purple accent. **Constraint (Mihai, 2026-08-04): do not use any
  `assets/brand-kit` imagery (not approved); keep the current minimal style.**

## Approach

**Backend** — add `platform: v.optional(v.union(v.literal("ios"),
v.literal("android")))` to the `waitlist` table; missing = `"ios"` (existing
rows untouched, no migration). `join` gains an optional `platform` arg
defaulting to `"ios"`. Dedupe becomes per-(email, platform): keep the single
`by_email` index, `.collect()` the (≤2) rows for the email and compare
`row.platform ?? "ios"` — no second index needed at this scale. Existing main
page keeps working unchanged (defaults to ios).

**Frontend** — `/android` + `/en/android` pages composed from the existing
pieces: minimal hero ("Busu for Android is coming" tone, RO default), the
existing `WaitlistForm` extended with an optional `platform` prop passed
through to the mutation, the `PhoneHand` parallax reused. Separate
`localStorage` key (`busu-waitlist-joined-android`) so joining one list doesn't
hide the other's form.

**Phone mock**: reuse the existing iPhone frame + hand + current masked map
screenshot as a stand-in. Mihai will supply either an Android device frame
sized like the iPhone one, or an Android screenshot to bake into the current
frame (mask-bake commands are documented in `PhoneHand.astro`). Structure the
page so swapping that one image is trivial.

Rejected: separate `waitlist_android` table (splits a trivially small dataset,
double the code); `(email, platform)` compound index (unneeded at this size).

## Steps

1. Schema + `waitlist.ts` change, `bunx convex codegen` refresh.
2. `WaitlistForm.astro`: optional `platform` prop + storage-key suffix.
3. `android` string block in `i18n.ts` (RO + EN).
4. `src/pages/android.astro` + `src/pages/en/android.astro`.
5. Build + `mise run check`; screenshot the page (hero + phone section) for
   review.

## Edge cases / risks

- Old clients (deployed main page) call `join` without `platform` — must keep
  working (optional arg, default ios).
- `_generated` refresh needs a Convex dev deployment configured; never touch
  prod.
- hreflang/canonical parity with other routes; `trailingSlash: true`.

## Needs Mihai

- Real Android screenshot (or Android frame asset) to replace the iOS stand-in.
- Decide when/where to link `/android` from the main page (deferred to
  `../backlog/landing-v2-showcase.md`).

## Testing

Local preview: join the android waitlist → row in Convex dev dashboard with
`platform: "android"`; main-page form still returns `joined/already_joined`;
same email can join both lists. `bun run build` + `mise run check` green.

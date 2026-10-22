# Landing: terms + help pages

> **Status:** shipped 2026-08-04 · **Updated:** 2026-08-04

## Shipped record

- PR #22 merged to develop; deployed to prod via `vercel --prod` same day —
  `/terms`, `/help` + `/en/` variants live on busu-cluj.app (verified 200 +
  correct copy).
- Copy voice pass included: maker speaks first-person singular everywhere
  ("scrie-mi", "revin", "Ce colectez"), "Busu e gratuită", "reminder-ul" not
  "memento-ul" (RO + EN sweep, commit `012746b`).
- `AppLinks.linksLive = true` flipped in `SettingsView.swift` 2026-08-04
  (rides with the in-flight iOS WIP commit); stale comments cleaned up.
- Still open (tracked in `../../plans/review/app-store-release-checklist.md`):
  Mihai's read-through of the drafted legal copy. Support email resolved
  2026-09-25: `crisanmihai2004@gmail.com` everywhere (`support@busu-cluj.app`
  bounces, domain has no MX).

## Goal

Add `/terms` and `/help` (RO + EN) to the landing so the iOS Settings rows stop
being "Soon" placeholder pills (2.1 rejection risk — see
`../review/app-store-release-checklist.md` Phase 1) and the App Store support
URL (`busu-cluj.app/help`) resolves.

## Context

- `apps/landing` — Astro 5 + Tailwind 4, static, i18n `ro` (default, unprefixed)
  + `en`, `trailingSlash: true` (vercel.json).
- Pattern to copy: `src/pages/privacy.astro` + `src/pages/en/privacy.astro`,
  both thin wrappers over `src/components/PrivacyPage.astro`; all copy in
  `src/i18n.ts` (`strings.ro` / `strings.en`).
- Layout: `src/layouts/Base.astro` (canonical + hreflang + OG). Footer link to
  privacy lives in `src/components/Footer.astro`.
- iOS side: `AppLinks` (with `linksLive = false`) defines the exact URLs the
  Settings rows open — verify the new routes match those URLs exactly
  (including trailing slash handling).
- Design contract: `docs/design.md` — rounded type, purple accent, flat & calm.
  Match the privacy page's visual treatment; no new tokens.

## Approach

Static content pages in the exact privacy-page mold — a shared
`TermsPage.astro` / `HelpPage.astro` component each, copy in `i18n.ts`, four
new routes: `/terms`, `/en/terms`, `/help`, `/en/help`.

Content (draft, Mihai reviews before it's considered final):

- **Terms**: independent app, not affiliated with CTP Cluj-Napoca; data via the
  official Tranzy open-data platform; informational only — no guarantee of
  accuracy of real-time/schedule data; no accounts, app provided as-is, free;
  liability limitation; changes to terms; contact email; effective date.
- **Help**: short FAQ (live vehicles source + refresh; schedules source;
  favourites are on-device; location — what it's used for, how to
  enable/disable; Vinerea Verde reminder explained) + contact section reusing
  `CONTACT_EMAIL`.

Rejected alternative: markdown-content collection — overkill for two pages in
two locales; the repo pattern is components + `i18n.ts`.

## Steps

1. Add `terms` + `help` string blocks to `src/i18n.ts` (RO first, EN mirror).
2. `TermsPage.astro` + `HelpPage.astro` components modeled on
   `PrivacyPage.astro`.
3. Four route files wrapping them.
4. Footer: add Terms + Help links next to Privacy (both locales).
5. Verify against iOS `AppLinks` URLs.
6. `bun run build` in `apps/landing` + `mise run check`.

## Edge cases / risks

- hreflang/canonical must be correct on the new routes (copy Base.astro usage
  from privacy pages).
- Legal copy is a draft by Claude — **Mihai must read and approve** before the
  App Store submission references it.

## Follow-up (separate change, after prod deploy)

Flip `AppLinks.linksLive = true` in the iOS app **only after** the pages are
live on busu-cluj.app, then verify all three Settings rows open.

## Testing

`bun run build` output clean; preview the four routes locally in both locales;
`mise run check` green.

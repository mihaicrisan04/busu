# Landing page v1 — joi.software-style

> **Status:** shipped (PR #7 merge pending) · **Updated:** 2026-07-10

**Approved decisions (2026-07-09):** Astro (speed-first) instead of the Next.js stub · functional email waitlist backed by Convex · bilingual RO/EN from the start · laurel row uses stand-in badges until real social proof exists.

## Goal

Turn the placeholder in `apps/landing` into a real landing page for Busu Cluj, closely modeled on https://joi.software/ — a minimal, typography-driven one-pager whose centerpiece is a photographic hand holding an iPhone with a real app screenshot on the screen.

No Linear ticket yet (branch is `mihai/landing-page`; rename to `mihai/bus-XXX-landing-page` once the ticket exists).

## Reference research — joi.software

Full-page + section screenshots captured in scratchpad (`joi/joi-section-00..04.png`). The page is only ~5 viewports tall, light-only, almost entirely typography:

1. **Hero** — centered on white: small bold app-name label, huge 3-line headline (~80–90px, SF-Pro-like, tight tracking) with small inline icons embedded *inside* the sentence (app-icon glyph, ⚡ bolt, brain), black pill CTA "Download for iOS" with Apple logo, and two grey "Featured by Apple" laurels under it.
2. **Hand + phone visual** — a full-width, rounded-corner (~40px) container holding a photographic dark-silhouette hand gripping an iPhone. The phone screen shows the app UI. Scroll-driven: phone scales/translates subtly as you scroll into it.
3. **Statement sections** — three sequential giant-type paragraphs (same scale as hero headline, one thought each): what the app is → how it integrates/syncs → the design philosophy. Text appears with a scroll-linked reveal (fade/rise as it enters the viewport).
4. **Final CTA** — the same black pill button, alone, centered.
5. **Footer** — tiny grey: logo, `App Store · Contact · X · Privacy policy`, and a "Crafted in Amsterdam and Lisbon" sign-off.
6. **Sticky nav** — a floating pill bar (logo left; Contact / X links + black CTA right) that slides in after you scroll past the hero.

## Assets (already downloaded)

| Asset | Where | Notes |
|---|---|---|
| `hand.avif` | `~/Downloads/` | 1670×2835, alpha — the *same* hand silhouette joi uses; phone screen area is a transparent cutout, fingers/thumb overlap the frame edges |
| `phone-redscreen.avif` | `~/Downloads/` | 823×1663, alpha — iPhone frame whose screen is flat red (chroma placeholder) — our screenshot replaces the red |
| app screenshots | `~/Downloads/` | `map-dots.PNG`, `map-dots-close-up.PNG`, `search-view.PNG`, `3-route-overview.PNG`, `31-in-progress-route.PNG` — all 1170×2532 (iPhone 19.5:9) |
| 3-phone hero render | `/Users/mihai/dev/personal/mihaicrisan.com/media-staging/busu-cluj/hero.png` | 2400×1600 lavender-gradient composite — not needed for v1, possible OG image |

**Compositing approach** (CSS layers, back → front, inside the rounded container):

1. app screenshot (`3-route-overview`), pre-masked to the exact screen shape using the red channel of the frame asset as an antialiased alpha mask, overscanned 7px into the bezel so the red-key blend ring can't show
2. phone frame (`phone-redscreen` → red keyed out + residual red neutralized with ImageMagick)
3. hand png on top — fingers naturally wrap in front of the frame
4. `.stage-fade` overlay: backdrop blur masked to the container bottom (same trick joi uses) so the wrist dissolves instead of hard-cropping

Layer geometry (measured off joi's live DOM + the red bbox) lives in `.phone-stage` in `global.css`; the exact mask-bake commands to swap screenshots are in a comment in `PhoneHand.astro`.

## Page structure (ASCII)

```
┌────────────────────────────────────────────────────────────────┐
│  (sticky pill nav — appears after scrolling past the hero)     │
│  ╭──────────────────────────────────────────────────────────╮  │
│  │ Busu            Contact   GitHub      [ Download for iOS] │  │
│  ╰──────────────────────────────────────────────────────────╯  │
├────────────────────────────────────────────────────────────────┤
│                                                                │
│                          Busu Cluj                             │  ← small bold label
│                                                                │
│              Every [🚌] bus in Cluj,                           │  ← huge headline,
│             live [⚡] on your map,                              │    inline icon glyphs
│              right [📍] when you need it                       │    (app-icon, bolt, pin)
│                                                                │
│                   [  Download for iOS ]                       │  ← black pill CTA
│                                                                │
│         🌿 live GTFS data 🌿    🌿 built for Cluj 🌿            │  ← laurel-style badges
│                                                                │
├────────────────────────────────────────────────────────────────┤
│ ╭────────────────────────────────────────────────────────────╮ │
│ │                    (rounded container)                     │ │
│ │                     ┌───────────┐                          │ │
│ │                     │ ○         │                          │ │
│ │                     │  ┌─────┐  │  ← iPhone frame,         │ │
│ │                     │  │ app │  │    real screenshot       │ │
│ │                ╭────┤  │scrn │  ├────╮                     │ │
│ │                │ 🖐 │  │     │  │ 👍 │  ← hand silhouette   │ │
│ │                │    │  └─────┘  │    │    wraps the phone  │ │
│ │                ╰────┴───────────┴────╯                     │ │
│ ╰────────────────────────────────────────────────────────────╯ │
├────────────────────────────────────────────────────────────────┤
│                                                                │
│          Busu shows every bus, tram and                        │  ← statement 1
│          trolleybus in Cluj-Napoca moving                      │    (giant type,
│          live on the map — real positions,                     │    scroll reveal)
│          not guesses.                                          │
│                                                                │
│          Pick your line, see every stop on                     │  ← statement 2
│          the route, and know exactly where                     │
│          your bus is — powered by the same                     │
│          live data the city runs on.                           │
│                                                                │
│          Built native for iPhone — fast,                       │  ← statement 3
│          simple, and designed for how you                      │
│          actually ride.                                        │
│                                                                │
├────────────────────────────────────────────────────────────────┤
│                   [  Download for iOS ]                       │  ← final CTA
├────────────────────────────────────────────────────────────────┤
│                          Busu                                  │
│        App Store · Contact · GitHub · Privacy policy           │  ← tiny grey footer
│                  Crafted in Cluj-Napoca                        │
└────────────────────────────────────────────────────────────────┘
```

## Content (draft copy — review with Mihai)

- **Label:** `Busu Cluj`
- **Headline:** `Every [bus] bus in Cluj, [bolt] live on your map` — inline glyphs rendered as small rounded-square icons matching the app-icon style, purple accent. RO: `Fiecare [bus] autobuz din Cluj, [bolt] live pe hartă`.
- **CTA:** email waitlist — joi-style black pill form (email input + `Join the waitlist` / `Intră pe listă` button). Nav + final CTA scroll to it. Swap for App Store pill at launch.
- **Laurel row (stand-in until real social proof):** `Live GTFS data` + `Built for Cluj-Napoca` in the same grey laurel style.
- **Bilingual RO/EN:** Astro built-in i18n — `/` Romanian (primary audience), `/en` English; small language toggle in nav + footer; `hreflang` alternates in head. All copy lives in one `src/i18n.ts` dict.
- **Statement 1 (what):** "Busu shows every bus, tram and trolleybus in Cluj-Napoca moving live on the map — real positions, not guesses."
- **Statement 2 (how):** "Pick your line, see every stop on the route, and know exactly where your bus is — powered by the same live data the city runs on."
- **Statement 3 (why):** "Built native for iPhone — fast, simple, and designed for how you actually ride."
- **Footer:** `App Store · Contact · GitHub · Privacy policy` + `Crafted in Cluj-Napoca`
- **Hero phone screenshot:** `map-dots-close-up.PNG` (live vehicle dots = the core promise). Others available for later sections/OG.

## Design tokens

- **Layout/feel:** white page, near-black `#111` type, one accent — Busu purple (from the app, ~`#6D5BD0` family; confirm exact token against the iOS design system) used only for inline glyphs and small details. Light-only, like joi.
- **Type:** rounded system stack (`ui-rounded` / SF Pro Rounded per Mihai's preference — joi uses straight SF but rounded matches the app's identity), heavy weights, tight leading (~1.05) and tracking for the giant headlines; clamp-based sizes (~`clamp(2.5rem, 7vw, 6rem)`).
- **Motion:** scroll-linked reveals on statements, subtle phone scale/parallax in the hero visual, nav pill slide-in. Prefer CSS scroll-driven animations / IntersectionObserver; add `motion` (framer-motion) only if needed.

## Approach & alternatives

- **Rebuild `apps/landing` as Astro** (replacing the untouched Next.js stub) — user wants maximum speed; the page is ~99% static typography with one interactive island (waitlist form), which is exactly Astro's sweet spot. Zero JS shipped except the tiny waitlist + scroll-animation scripts. Tailwind 4 via `@tailwindcss/vite`. Keeps the `@busu/landing` package name and turbo wiring (`dev`/`build`/`typecheck` scripts).
- **CSS-layered hero composite** over a pre-baked single image — chosen for screenshot swappability + parallax (see Assets). Rejected: baking one PNG (inflexible), rendering live DOM inside the phone like joi possibly does (huge effort, screenshots are already great).
- **Waitlist = Convex, functional in v1**: `waitlist` table + public `join` mutation in `packages/backend` (email validation + dedupe by email, store locale). The form is a small vanilla-JS island using `ConvexHttpClient` from `convex/browser` with `PUBLIC_CONVEX_URL` — no React needed.

## Implementation steps (commit-sized)

1. **Astro scaffold:** replace Next stub in `apps/landing` with Astro + Tailwind 4 + i18n (`/` RO, `/en` EN), turbo/bun wiring intact.
2. **Assets:** ImageMagick prep — key out red in the phone frame, convert/resize hand + frame + `map-dots-close-up` into `apps/landing/public/` (avif + fallbacks); document layer geometry (screen bounds within frame) in a comment.
3. **Convex waitlist:** schema table + `waitlist.join` mutation (validate, dedupe), codegen committed.
4. **Foundation:** global CSS tokens (colors, rounded type stack, headline clamp scale), base layout with metadata/OG/hreflang, favicon, i18n dict.
5. **Hero section:** label + inline-icon headline + waitlist pill form + laurel row.
6. **Hand-phone visual:** rounded container, 3-layer composite, scroll parallax.
7. **Statements:** three giant-type blocks with scroll-linked reveal.
8. **Nav + final CTA + footer:** sticky pill nav (appears post-hero) with language toggle, closing waitlist CTA, footer.
9. **Polish:** responsive pass (mobile headline scale, hand visual crop), reduced-motion fallbacks, lighthouse sanity, `bun run lint` + `typecheck`.

Load the `frontend-design` skill before step 4, and the `convex` skill before step 3.

## Follow-ups (post-launch)

- **Connect the GitHub repo to the Vercel project** (`busu-cluj` under mihai-crisans-projects) so pushes auto-deploy — set Root Directory to `apps/landing` in project settings. Until then deploys are manual: `vercel deploy --prod` from `apps/landing`.
- ~~Attach busu-cluj.app~~ done 2026-07-10 — apex redirects to www.busu-cluj.app, but canonicals/OG point at the non-www apex; either make apex primary in Vercel domain settings or switch `site` in astro.config.mjs to www.
- Linear ticket skipped (free plan team limit) — create BUS team + ticket when upgrading.

## Shipped state (2026-07-10)

- Live at busu-cluj.app (+ busu-cluj.vercel.app) · PR #7 · Convex prod (pleasant-bobcat-422) has schema + waitlist:join; CLERK_JWT_ISSUER_DOMAIN set to the same placeholder as dev.
- 2026-07-10 redeploy: prod blur fix (backdrop-filter lost in minification), copy pass, custom laurel + Icons8 vehicle glyphs, mobile headline wrap fixes, hand-parallax animation-range minifier fix.
- Watch out: lightningcss minification has twice produced dev-vs-prod visual bugs (dropped `backdrop-filter` when a `-webkit-` duplicate was authored; corrupted `animation-range: entry 0% exit 100%`). If prod looks subtly different from dev, diff `dist/_astro/*.css` against the source first.

## Testing plan

- `bun dev` → visual pass at 390px / 768px / 1440px widths (aside browser screenshots), both locales.
- Waitlist round-trip: submit email on dev deployment → row visible in Convex dashboard/data; duplicate email handled gracefully.
- Verify scroll animations degrade with `prefers-reduced-motion`.
- `bun run lint`, `bun run typecheck`, `astro build` clean.

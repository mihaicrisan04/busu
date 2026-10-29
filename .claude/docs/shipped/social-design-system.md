# Social design system — one carousel, every platform

> **Status:** shipped (#99); the next layouts are BUSU-24 · **Archived:** 2026-10-29 (last updated 2026-10-28)

## Goal

Write a post once and publish it everywhere: Instagram, TikTok, Threads, Facebook and X. Agents
should be able to make posts in the Papanca style, adapted to the Busu brand, without re-deriving the
rules each time. That takes three things: a family of skills (what to say, how it looks, how it ships), a
renderer that turns one post manifest into every platform's files, and a home for the output.

## Decisions already made (2026-10-28)

- Type stays **SF Pro Rounded** everywhere. No serif accent.
- Master size is **1080×1440 (3:4)**, the size Papanca posts at. Their slides scrape as 1080×1440, so
  Instagram accepts it, even though Meta's API docs only list 4:5 to 1.91:1.
- The call to action stays **"link în bio"** for now. A comment-keyword DM automation comes later.
- Skills cover **social media**, not just Instagram. The same carousel goes to TikTok and the rest.
- **No LinkedIn**: it won't reach Cluj commuters.
- Renderer: rename `apps/store-shots` → `apps/composer` (approved). Slide handle: `@busucluj` (approved).

## Context

- Research (local, gitignored): `.claude/scratch/marketing/papanca/RESEARCH.md`. It holds 25 Papanca posts
  and 2 highlights, with the visual system, content pillars, copy rules and a playbook.
- Brand contract: `docs/design.md` (purples, SF Pro Rounded, flat, no glows). iOS idioms:
  `.claude/docs/design-ios.md`.
- Existing renderer: `apps/store-shots` (Playwright WebKit). It does HTML template → PNG, a manifest in
  `src/slides.ts`, a local server with preview, font-load and image-decode asserts, and alpha
  flattening. It's the same pipeline social needs.
- Screens: `assets/app-store/raw/{ro,en}/{light,dark}/` (90 real captures, index in `INDEX.md`). Glyphs:
  `apps/landing/public/glyph-{bus,tram}.png`. Icon: `apps/landing/public/icon.png`.
- Ad-hoc work so far:
  - `assets/instagram/01..10/` (untracked story experiments)
  - `~/Desktop/busu-launch/` (X/Threads assets, the carousel PNGs)
  - the Paper file "Busu Cluj", page "Instagram" (7-slide carousel at 1080×1350)
- Skills live in `.agents/skills/<name>/SKILL.md`, symlinked from `.claude/skills/<name>`.

## Approach

### 1. Skill family (`.agents/skills/`, symlinked into `.claude/skills/`)

| Skill | Owns | Triggers on |
|---|---|---|
| `busu-design` (router) | Points at `docs/design.md` and routes by surface: iOS → `design-ios.md` + `mobile-ios-design`, web → landing tokens, social → the two below | any design work in the repo |
| `busu-social-content` | what to post and say: pillars, format catalog, hooks, slide recipes, RO/EN voice, captions per platform, weekly mix, the call to action | "post", "carousel", "caption", "what should I post", TikTok/Threads/X copy |
| `busu-social-design` | how it looks and ships: canvas and grid, type scale, colour, components, platform adaptation and safe zones, renderer usage, export and QA | building or rendering slides, stories, resizing for a platform |

Each skill keeps its SKILL.md short and moves detail into `references/`:

```
busu-social-content/
  SKILL.md                 workflow: brief → hook → slide recipe → caption set
  references/formats.md    framework, tier list, reverse psychology, countdown, meme ladder,
                           identity/photo, product (4 apps), founder story; each with slide-by-slide recipe
  references/captions.md   caption formula + per-platform differences (length, hashtags, link handling)
  references/inspiration.md distilled Papanca principles (no images; raw research stays local)
busu-social-design/
  SKILL.md                 layout rules + "render it" commands + QA checklist
  references/platforms.md  sizes, max items, safe zones, file types per platform (table below)
  references/components.md cover, setup, content, number, chart, list, CTA, footer — with exact px
```

Why three skills instead of one: content and visuals change at different rates and get loaded for
different asks. "Write me 5 hooks" shouldn't pull in pixel specs, and "make this a TikTok" shouldn't pull in
the format catalog. The router keeps a single entry point, so nobody has to guess which skill to load.

Rejected:
- **One `busu-instagram` skill:** it's tied to one platform, and the user explicitly said no.
- **A skill per platform:** the rules are 90% shared. Platform differences are a table in `platforms.md`
  and a config entry in the renderer, not a separate skill.

### 2. Renderer: one manifest → every platform

Social goes into the existing composer, because it reuses server, preview, asserts and fonts instead of a
second Playwright setup.

- **Recommended (M, low risk):** rename `apps/store-shots` → `apps/composer`, with `src/store/` (today's
  code) and `src/social/`. The shared pipeline moves to `src/core/`. `mise run store:render` keeps working,
  and `social:render` / `social:preview` are added.
- **Safe alternative (S):** add `src/social/` inside `apps/store-shots` without renaming. Cheaper, but the
  name lies.
- **Bold alternative (L):** a manifest-driven generator, where an agent writes `posts/<slug>.ts` from a
  brief and the renderer also builds the caption files and a contact sheet for review. That's the
  recommended option plus caption output and a sheet, so do it as step 6 rather than up front.

A post manifest (`apps/composer/src/social/posts/2026-10-30-vinerea-verde.ts`):

```ts
export default post({
  slug: "2026-10-30-vinerea-verde",
  locales: ["ro"],                       // en optional
  platforms: ["instagram", "tiktok", "threads", "facebook", "x", "linkedin"],
  slides: [
    { layout: "cover", hook: { ro: "Vinerea, transportul e gratuit." }, object: "glyph-bus" },
    { layout: "setup", lines: { ro: ["…", "…"] } },
    { layout: "content", title: { ro: "…" }, body: { ro: ["…"] }, screen: "raw/ro/light/08-vinerea-verde.png" },
    { layout: "cta" },
  ],
  caption: { ro: "…" },                  // base caption; platform rules adapt it
});
```

The platforms are config (`src/social/platforms.ts`), per CLAUDE.md "build for options". Adding one means
adding an entry, not new code paths:

| Platform | Canvas | Max | Adaptation | Output |
|---|---|---|---|---|
| Instagram feed | 1080×1440 | 20 | master | JPG |
| Threads / Facebook | 1080×1440 | 20 / 10 | master | JPG |
| TikTok photo | 1080×1920 | 35 | master 1440 box set high; the bottom ~330 px (caption) and the right ~120 px (action rail) stay clear; the footer moves into the box | JPG |
| X | 1080×1440 | 4 | cover + 3 picked slides (`xPick` in the manifest), or the cover alone | JPG |
| Stories (IG/TikTok) | 1080×1920 | — | their own layouts (`story-*`); top 250 / bottom 340 kept clear | PNG |

Output goes to `assets/social/<slug>/<platform>/<locale>/NN.jpg`, plus `caption.<platform>.<locale>.txt` and
`sheet.jpg`. It's committed like `assets/app-store`; total size is checked in step 7.

Paper stays the place for **exploring** a new template. Once a template is approved, it's ported to a
renderer layout so daily posts come out of the manifest. Papanca posts daily on one locked template, and
that only works from code.

### 3. Visual system for social (goes in `components.md`)

These come from the research and the brand:
- White ground, 88 px margins, text column about 600 px.
- Display: SF Pro Rounded Heavy, 96–120 px on covers and 64–72 px on inner slides, -0.035em tracking.
- Body: SF Pro Rounded Medium, 30–32 px, one thought per line.
- Accent is trolleybus purple `#6D44B8`. Charts use the mode purples plus black. One accent moment per slide.
- Visuals: one per slide, centered low. Options are a phone with a real screenshot, a bus/tram glyph, a
  big number (min, lei, line no.) or a flat chart.
- Footer: `@busucluj` at bottom-left, `→` at bottom-right, on every slide except the cover and CTA.
- CTA slide: a tailored line, "link în bio" large, and the phone rising from the bottom edge.
- Dark variant for identity posts: a real Cluj night photo darkened about 40%, with small white text.

## Implementation steps (commit-sized)

1. **Skills skeleton:** `busu-design` router, `busu-social-content` and `busu-social-design`, each with
   SKILL.md plus the reference files filled in from the research. Symlinks go in `.claude/skills/`, and the
   CLAUDE.md skills table gets 3 rows.
2. **Composer rename:** `apps/store-shots` → `apps/composer`, `src/core` extracted, store output
   byte-identical. Verify with `mise run store:render` and a diff of the PNGs.
3. **Social layouts:** `cover`, `setup`, `content`, `number`, `list`, `chart-week`, `cta` at 1080×1440,
   with a preview server route.
4. **Platform adapters:** TikTok 9:16 placement, X picker, JPG export.
5. **First real post:** rebuild last night's intro carousel as a manifest at 1080×1440 and render it for
   all platforms. Compare against the Paper version.
6. **Captions + contact sheet:** per-platform caption files from the base caption, and `sheet.jpg` for
   review.
7. **Housekeeping:** decide on `assets/instagram/01..10` (move the keepers under `assets/social/`, delete the
   rest) and check the repo size of committed JPGs.

## Risks and open questions

- 3:4 on Instagram is accepted in practice but not in the official API docs. That only matters if we later
  post through the API. Manual posting is fine.
- TikTok photo mode crops and letterboxes non-9:16 images inconsistently, so we always ship the 9:16
  variant to TikTok.
- X limits a post to 4 images. Carousels become a thread or a cover-only post, and that choice belongs in
  the manifest.
- Asset weight: about 10 JPGs × 6 platforms per post adds up in git. JPG at quality 85 should be fine;
  revisit if it isn't.

## Testing

- `mise run store:render` output is unchanged after the rename (diff the PNGs).
- Run `social:render` on the intro post. Check sizes with `sips` per platform, read every image, and
  check TikTok safe zones against a UI overlay mask in preview.
- `mise run check` (lint + typecheck) passes.
- Do a manual test post of one carousel to a private or close-friends account on Instagram and TikTok
  before the first public one.

## Progress (2026-10-28, branch `mihai/social-composer`)

- [x] 1. Skills: `busu-design`, `busu-social-content`, `busu-social-design` in `.agents/skills/` with references, symlinked, AGENTS.md table updated.
- [x] 2. `apps/store-shots` → `apps/composer` with `src/core`, `src/store`, `src/social`. `mise run store:render` re-renders `assets/app-store` byte-identical (0 image changes).
- [x] 3. Layouts `cover`, `setup`, `content`, `number`, `list`, `cta`, tones `light`/`brand`/`dark`, preview at `/social`.
- [x] 4. Frames `feed` 1080×1440 and `tiktok` 1080×1920; platforms config with X picks and caption limits.
- [x] 5. First post `2026-10-intro` (RO + EN) rendered for every platform.
- [x] 6. `captions.md` per locale (link resolved per platform, short form over the limit) and `sheet.jpg`.
- [ ] 7. Housekeeping: `assets/instagram/01..10` (untracked) keep or delete. Rendered output is gitignored (`assets/social/`), so repo weight isn't a concern.
- [ ] Next: story layouts (1080×1920, IG/TikTok), a `photo` layout for dark identity posts, a `chart-week` layout, and a test post on a private account.

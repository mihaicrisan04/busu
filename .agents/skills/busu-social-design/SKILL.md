---
name: busu-social-design
description: Build and QA Busu social post manifests, layouts and platform renders.
---

# Busu social: design and shipping

Write a post once as a manifest; the composer renders every platform from it. Copy comes from `busu-social-content`. The brand contract is `docs/design.md`.

## Make a post

1. Create `apps/composer/src/social/posts/<yyyy-mm-dd>-<slug>.ts` with `post({...})`, and add it at the top of `posts/index.ts`. Copy the shape of `2026-10-intro.ts`.
2. Preview while editing: `mise run store:preview`, then open `http://localhost:4329/social/<slug>/ro`. It shows every slide in both frames and reloads on save.
3. Render: `SLUG=<slug> mise run social:render`. Output goes to `assets/social/<slug>/<locale>/` (gitignored, reproducible from the manifest):
   - `feed/NN.jpg` (1080×1440): Instagram, Threads, Facebook, and X's picks
   - `tiktok/NN.jpg` (1080×1920): TikTok
   - `captions.md`: the caption per platform and which files to attach
   - `sheet.jpg`: a contact sheet of both frames
4. QA (below), then show Mihai `sheet.jpg` and `captions.md`. He posts.

## Layout

Use the Slide type in `apps/composer/src/social/post.ts` and `references/components.md` for layouts and fields. One visual per slide. Set phones to bleed, full or bare and tones to light, brand or dark.

## Rules

- The master is **1080×1440 (3:4)**. Platforms differ by frame and config (`frames`, `platforms` in `post.ts`), never by forked layouts. A new platform is a new entry in that config.
- Type is SF Pro Rounded only: Heavy (800) for hooks, titles and numbers; Medium (500) for body. Tight tracking on large type. Never bold body text.
- Minimal: a short title and the visual. White ground, 88 px margins, body column ≤ 760 px, generous empty space. One accent moment per slide.
- Every inner slide carries the footer (`@busucluj` bottom-left, `→` bottom-right). The TikTok frame drops it: TikTok has its own dots.
- Real screens only, from `assets/app-store/raw/` (see its `INDEX.md`). Never mock app UI.
- Flat: no gradients, glows or decorative shadows; the phone frame keeps its soft neutral shadow (`docs/design.md`).
- A new layout is added to `layouts.ts` (CSS + HTML in one place) and documented in `components.md`. Explore it in Paper first if it's a new look.

## QA checklist

- Read every rendered image, not just the sheet: no clipped text, no orphan word on the last line of a title, no text over the phone.
- TikTok: nothing important in the bottom 330 px (the caption) or in the right 120 px between y 800 and 1600 (the action rail). See `references/platforms.md`.
- The hook reads at thumbnail size: shrink the sheet and check that cover 01 still reads.
- RO diacritics render (ă, â, î, ș, ț); `assertReady` fails the render if the font didn't load.
- `captions.md`: X and Threads fit their limits (the render throws if not); `{link}` resolved correctly.
- `mise run check` passes after any composer code change.

References: `references/platforms.md` (sizes, limits, safe zones), `references/components.md` (exact specs per layout).

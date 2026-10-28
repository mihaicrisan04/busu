---
name: busu-social-design
description: How Busu Cluj social posts look and ship. Layouts at 1080×1440, the TikTok 9:16 frame, type and colour rules, the post manifest in apps/composer/src/social/posts, rendering every platform with mise run social:render, and the QA checklist. Use when building, laying out, resizing or rendering a carousel, slide or post for Instagram, TikTok, Threads, Facebook or X, or when changing the social layouts.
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

## Layouts (`src/social/post.ts` → `Slide`)

| Layout | Use | Fields |
|---|---|---|
| `cover` | slide 1, the grid thumbnail; a "swipe →" pill instead of the footer | `hook`, `sub?` "(subline)", `visual?` |
| `setup` | a few plain lines of context for a guide (rarely needed; never poetic lead-ins) | `lines[]` |
| `content` | one idea per slide | `kicker?` "01 · …", `title`, `body?[]`, `visual?` |
| `number` | a big number that is the point | `title?`, `value`, `unit?`, `caption?` |
| `list` | 3–5 short items with purple bullets | `title`, `items[]` |
| `cta` | the last slide; no footer | `lead`, `keyword?` (default "link în bio"), `visual?` (default the bu/su icon) |
| `meme` | a lowercase deadpan one-liner over a visual | `line`, `visual?` |
| `end` | the meme closer: one line + the icon, no link | `line` |

Visuals: `phone` (a real screen from `assets/app-store/raw/`, rising off the bottom), `glyph` (bus or tram), `icon` (bu/su), `image` (a cutout under `assets/`). There's one visual per slide. No made-up UI widgets (a fake "35 · 2 min" badge was tried and rejected): if it's app UI, use a real screen.

Phone style per post (`phones`): `bleed` (default; 620 px phone rising off the bottom edge), `full` (the whole phone fits under the title), `bare` (the screen without a frame, soft shadow). Variants of one post spread it: `post({ ...intro, slug: "…-full", phones: "full" })`.

Tones: `light` (default, white), `brand` (trolleybus purple; the CTA), `dark` (ink; identity posts). Pixel specs are in `references/components.md`.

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

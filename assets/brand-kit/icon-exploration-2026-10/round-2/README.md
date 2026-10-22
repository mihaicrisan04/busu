# Round 02 — bu / su, Big B, Little local

> **Status:** ready for feedback; no winner · **Updated:** 2026-10-22

[Interactive comparison](review.html) · [PNG overview](contact-sheet.png) · [Round 1](../round-1/README.md)

![Round 02 overview](contact-sheet.png)

Mihai selected the three families from round 1. This round gives each three variations; it changes weight, proportion, colour, and group construction while keeping the small-size checks explicit.

| Variant | Change | Layer split |
|---|---|---|
| [A1 · Bold stack](A1-bold-stack/NOTES.md) | Black weight; 34 px row gap; both rows white | Two rows |
| [A2 · Soft stack](A2-soft-stack/NOTES.md) | Heavy weight; open counters; rows offset by ±12 px | Four separate letters |
| [A3 · Lavender stack](A3-lavender-stack/NOTES.md) | Exactly A1 geometry; purple type on lavender | Two rows |
| [B1 · Upright black](B1-upright-black/NOTES.md) | Upright Black B, 620 px tall | One letter |
| [B2 · Soft lean](B2-soft-lean/NOTES.md) | Heavy B, 590 px tall, −7° lean | One letter |
| [B3 · Two-tone B](B3-two-tone-b/NOTES.md) | Bespoke wider B; pill counters; lavender lower lobe | Two lobes |
| [C1 · Wide local](C1-wide-local/NOTES.md) | 588 × 516 body; panoramic window; bumper removed | One body with apertures |
| [C2 · Tall local](C2-tall-local/NOTES.md) | 500 × 612 body; tall windscreen; lavender bumper | Body + bumper |
| [C3 · Two-tone local](C3-two-tone-local/NOTES.md) | 564 × 520 body; lavender lower deck | Lower deck + upper cabin |

Open the self-contained `review.html` offline or use the inline T3 page. Each family has its original round-1 reference. Default/dark/mono controls change every main image, small check, and reference together. Dark/mono thumbnails stay visible for comparison. The 60/32 px checks are always visible; expand 180/120 checks per card or use the global control. Shortlisting is local to the page session.

## Files

Every variation includes separately saved `foreground-N.svg` files, a `NOTES.md` with exact fill and background recipes, three flat composite SVGs for rendering, and 15 PNG exports (default/dark/tinted × 1024/180/120/60/32). Each `size-strip.png` has three labelled appearance rows at actual sizes. Import **only** the foreground SVGs; set the canvas colour in Icon Composer.

All foreground files are 1024 × 1024 and stay inside the conservative 176–848 inset. They contain paths with flat solid fills and transparent margins, without masks, strokes, fonts, raster content, or lighting effects. Counters/windows/lamps are true apertures. B3 and C3 use adjacent group edges; native material treatment at those seams remains a design check.

The baseline palette matches round 1. A3 intentionally reverses the field: default `#D0C2F7` / `#4B2E83`, dark `#4B2E83` / `#D0C2F7`, mono `#E0E0E0` / `#303030` (background / type). These are flat appearance studies, not final Icon Composer materials or rendered system tinting.

## Regenerate and verify

Requires Python 3, `rsvg-convert`, ImageMagick 7, and macOS's rounded system font for sheet labels. The cached font outlines import without a font dependency. Black and Heavy were extracted with CoreText; the bespoke B3 uses explicit geometric paths.

```sh
python3 assets/brand-kit/icon-exploration-2026-10/round-2/tools/generate.py
python3 assets/brand-kit/icon-exploration-2026-10/round-2/tools/verify.py
```

`tools/outline-type.swift` refreshes the cached Black/Heavy paths if needed. Regeneration overwrites round 2 only. The page embeds round-1 reference PNGs; those source assets remain unchanged.

See [VALIDATION.md](VALIDATION.md) for checks. Tell the thread the variant IDs to develop next; combinations are welcome. Final Composer assembly instructions and app integration follow a chosen winner.

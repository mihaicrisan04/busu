# Busu Cluj — app icon exploration

> **Status:** round 1 ready for feedback; no selection · **Updated:** 2026-10-22

Rounder, bolder, chunkier directions for Busu, designed as flat layered sources for Apple's Icon Composer. The current F route mark and all earlier assets remain unchanged.

## Rounds

| Round | Review | Status |
|---|---|---|
| [01](round-1/README.md) | [Interactive contact sheet](round-1/review.html) · [PNG overview](round-1/contact-sheet.png) | Ten directions; awaiting Mihai's 2–3 picks |

Open `round-1/review.html` in a browser. It is self-contained, with embedded previews and no server or network dependency. You can toggle the approximate system crop, focus the default appearance, shortlist concepts, and filter to the shortlist. Selections stay in the page session; tell the thread the concept numbers to carry them into the next round.

Each concept has individually saved `foreground-N.svg` layers, a solid background recipe, exact dark/mono fill mappings in `NOTES.md`, three appearance composites, and all five raster sizes. **Import foreground files only.** The `preview-*.svg` files are square composites for rendering, not Composer layers. The system supplies its own mask and native lighting.

## Brand and preparation

- Background: default trolleybus purple `#6D44B8`; dark neutral `#131316`; mono/tinted neutral `#242424`.
- Main foreground: default white; dark trolleybus purple `#BCA6F0`; mono white. Secondary lavender `#D0C2F7` becomes gray `#B8B8B8` in mono. Dark ink maps to the background neutral in dark/mono.
- SF Pro Rounded Black lettering is converted to paths. The cached vector outlines require no installed font when importing the SVGs.
- All foreground art is within the conservative **176–848** inset on the 1024 canvas; no exported mask, shadow, gradient, glow, fake glass, or raster layer.
- Preview corner crops are CSS-only approximations. PNG exports remain opaque, unmasked squares; foreground SVGs have transparent surrounding space.
- These are source-geometry and legibility checks. Native Liquid Glass, clear appearances, final grid alignment, and material tuning will be reviewed in Icon Composer once directions are shortlisted.

The source setup follows Apple's [Create icons with Icon Composer](https://developer.apple.com/videos/play/wwdc2025/361/): shared 1024 canvas, separate numbered flat SVG layers, outlined type, background set in Composer, and no exported icon mask. Brand references are [`docs/design.md`](../../../docs/design.md) and the existing brand kit/archive.

## Next

Mihai picks 2–3 directions. Round 2 will compare weight, proportions, color pairings, and layer splits without overwriting round 1. Once a winner is selected, prepare the final SVG set and `ICON-COMPOSER.md`. App integration, push, and a PR need an explicit request.

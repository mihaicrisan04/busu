# Busu Cluj — app icon exploration

> **Status:** selected — original bu / su; native production/dev icons integrated · **Updated:** 2026-10-22

Rounder, bolder, chunkier directions for Busu, designed as flat layered sources for Apple's Icon Composer. The historical F route mark and earlier exploration assets are preserved.

## Selected icon

Mihai chose the **original round-1 bu / su**. Start with the [final source pack](final/busu-block/README.md) and [Icon Composer guide](final/busu-block/ICON-COMPOSER.md). Its flat SVGs and previews remain exact copies of round 1. The production/dev icons are integrated into iOS and [Android](final/android/README.md), and the [live website](https://busu-cluj.app) uses the new mark; see [integration notes](final/NATIVE-INTEGRATION.md).

## Rounds

| Round | Review | Status |
|---|---|---|
| [01](round-1/README.md) | [Interactive contact sheet](round-1/review.html) · [PNG overview](round-1/contact-sheet.png) | Winner: original 05 bu / su |
| [02](round-2/README.md) | [Interactive comparison](round-2/review.html) · [PNG overview](round-2/contact-sheet.png) | Nine variations; retained for comparison |

The review HTML files remain self-contained and available for historical comparison. The final pack is the handoff source for the selected design.

Each concept has individually saved `foreground-N.svg` layers, a solid background recipe, exact dark/mono fill mappings in `NOTES.md`, three appearance composites, and all five raster sizes. **Import foreground files only.** The `preview-*.svg` files are square composites for rendering, not Composer layers. The system supplies its own mask and native lighting.

## Brand and preparation

- Baseline background: default trolleybus purple `#6D44B8`; dark neutral `#131316`; mono/tinted neutral `#242424`.
- Baseline foreground: default white; dark trolleybus purple `#BCA6F0`; mono white. Secondary lavender `#D0C2F7` becomes gray `#B8B8B8` in mono. Dark ink maps to the background neutral in dark/mono.
- A3 in round 2 compares a lavender field with deep-purple lettering; its appearance recipes are documented separately.
- SF Pro Rounded Black and Heavy lettering is converted to paths. B3 in round 2 is a bespoke rounded monogram. The cached vector outlines require no installed font when importing the SVGs.
- All foreground art is within the conservative **176–848** inset on the 1024 canvas; no exported mask, shadow, gradient, glow, fake glass, or raster layer.
- Preview corner crops are CSS-only approximations. PNG exports remain opaque, unmasked squares; foreground SVGs have transparent surrounding space.
- These are source-geometry and legibility checks. Native documents and all appearance exports now exist; see the integration notes for runtime checks and remaining validation limits.

The source setup follows Apple's [Create icons with Icon Composer](https://developer.apple.com/videos/play/wwdc2025/361/): shared 1024 canvas, separate numbered flat SVG layers, outlined type, background set in Composer, and no exported icon mask. Brand references are [`docs/design.md`](../../../docs/design.md) and the existing brand kit/archive.

## Next

Open the production or teal dev `.icon` document to tune native materials, then run the export script documented in the Composer guide to refresh iOS, Android and web assets. The landing was deployed on 2026-10-22. Push and a PR remain separate requested actions. Both exploration rounds are preserved.

Mihai confirmed native iPhone glass stays, while web and Android use flat
artwork. The [web export guide](final/WEB-ICONS.md) covers the circular Android
landing icon, complete favicons and corrected production deployment.

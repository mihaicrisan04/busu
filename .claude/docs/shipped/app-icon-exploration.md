# App icon exploration

> **Status:** complete — selected source handoff · **Updated:** 2026-10-22

## Goal

Explore a rounder, bolder, more playful icon for Busu Cluj with Mihai. The user has authorized round 1, subsequent feedback-driven rounds, and one local commit per round. Mihai selected the original round-1 bu / su. Push, PR, and app integration remain separate user decisions.

## Context

- Brand contract: `docs/design.md`; platform references: `.claude/docs/design-system.md`, `.claude/docs/design-ios.md`, landing style tokens.
- Current asset: `apps/ios/Sources/Resources/Assets.xcassets/AppIcon.appiconset`; dev counterpart reviewed as reference only.
- Existing pack: `assets/brand-kit/`; previous exploration: `assets/archive/2026-08-02-logo-exploration/`.
- Related release work remains in `app-assets.md`; its app-icon selection now points to bu / su, while the supporting F asset family remains unchanged.

## Approach

Make ten genuinely different directions, including heavy rounded lettering, front and side vehicles, one-bend route, marker hybrid, stacked wordmark, trolley poles, a rounded seal, top-down fleet, and a movement marker. Preserve the canonical trolleybus-purple background across round 1 to compare silhouettes. Earlier thin double-loop B refinements are deliberately not repeated.

Use exact flat vector paths. Each concept gets up to four foreground SVG groups on a shared 1024 canvas, plus a documented solid background. Keep foreground within a conservative 176–848 inset, without exporting a mask. Export default, dark, and mono/tinted flat previews at 1024/180/120/60/32. These are design checks, not Icon Composer lighting renders.

## Steps

1. Round 1: review references, draw ten directions, export layers and previews, document appearance mappings, publish one HTML contact sheet, visually verify and commit locally.
2. Round 1 complete and locally committed as `cfe55f3`. Mihai selected bu / su, Big B, and Little local. Round 2 develops nine variants: A1–A3 wordmarks, B1–B3 initials, C1–C3 bus fronts. Preserve round 1, publish a family comparison with baseline references, verify and commit locally, then await variant feedback.
3. Complete: Mihai selected the original round-1 `05-busu-block`, preserving its geometry, Black weight, and white/lavender palette. The final source pack at `assets/brand-kit/icon-exploration-2026-10/final/busu-block/` contains exact source copies, preview copies, checksums, an appearance recipe, and `ICON-COMPOSER.md`. No app integration was performed.

## Risks and open decisions

- Vehicle/pin symbols trade immediate comprehension against distinctiveness; lettering trades ownership against category recognition.
- Shape and grayscale previews do not prove native Liquid Glass behavior. The selected direction must be checked in Icon Composer with its official grid and all appearances.
- Native glass can crowd narrow counters; keep windows as true cutouts and auxiliary detail broad.
- Mihai chose original round-1 bu / su after the round-2 comparison. Geometry, colour pairing, and the two-row split are selected. The guide recommends initial native material settings; native Composer review remains a separate follow-up.

## Validation

Inspect every concept at large and actual small sizes. Check SVG XML, dimensions, path-only flat fills, transparent foreground margins, no text/strokes/effects/raster/masks, group counts, and documented dark/mono mappings. Compare PNG exports with layer recompositions. Preview the self-contained HTML at desktop and narrow widths with T3 `html_preview`, then publish with `html_render`. Audit git scope, then commit the round. No iOS or JS application code changes are needed.

## Completion evidence

All 18 copied SVG/PNG files match the selected original byte-for-byte. The appearance recipe matches its round-1 manifest, and all 15 final PNGs match independent recompositions of the final SVGs. See the final pack’s `VALIDATION.md`. This plan completes exploration and the source handoff; `.icon` assembly/native material review and app integration remain outside the completed scope.

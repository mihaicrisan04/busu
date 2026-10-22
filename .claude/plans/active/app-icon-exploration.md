# App icon exploration

> **Status:** in-progress · **Updated:** 2026-10-22

## Goal

Explore a rounder, bolder, more playful icon for Busu Cluj with Mihai. The user has authorized round 1, subsequent feedback-driven rounds, and one local commit per round. Push, PR, final selection, and app integration remain separate user decisions.

## Context

- Brand contract: `docs/design.md`; platform references: `.claude/docs/design-system.md`, `.claude/docs/design-ios.md`, landing style tokens.
- Current asset: `apps/ios/Sources/Resources/Assets.xcassets/AppIcon.appiconset`; dev counterpart reviewed as reference only.
- Existing pack: `assets/brand-kit/`; previous exploration: `assets/archive/2026-08-02-logo-exploration/`.
- Related release work remains in `app-assets.md`; its previous F selection is being reconsidered, not silently replaced.

## Approach

Make ten genuinely different directions, including heavy rounded lettering, front and side vehicles, one-bend route, marker hybrid, stacked wordmark, trolley poles, a rounded seal, top-down fleet, and a movement marker. Preserve the canonical trolleybus-purple background across round 1 to compare silhouettes. Earlier thin double-loop B refinements are deliberately not repeated.

Use exact flat vector paths. Each concept gets up to four foreground SVG groups on a shared 1024 canvas, plus a documented solid background. Keep foreground within a conservative 176–848 inset, without exporting a mask. Export default, dark, and mono/tinted flat previews at 1024/180/120/60/32. These are design checks, not Icon Composer lighting renders.

## Steps

1. Round 1: review references, draw ten directions, export layers and previews, document appearance mappings, publish one HTML contact sheet, visually verify and commit locally.
2. Round 1 complete and locally committed as `cfe55f3`. Mihai selected bu / su, Big B, and Little local. Round 2 develops nine variants: A1–A3 wordmarks, B1–B3 initials, C1–C3 bus fronts. Preserve round 1, publish a family comparison with baseline references, verify and commit locally, then await variant feedback.
3. Once Mihai selects a winner, prepare the final layers and `ICON-COMPOSER.md`, with assembly and appearance settings. Do not integrate into the app without a request.

## Risks and open decisions

- Vehicle/pin symbols trade immediate comprehension against distinctiveness; lettering trades ownership against category recognition.
- Shape and grayscale previews do not prove native Liquid Glass behavior. The selected direction must be checked in Icon Composer with its official grid and all appearances.
- Native glass can crowd narrow counters; keep windows as true cutouts and auxiliary detail broad.
- Mihai shortlisted bu / su, Big B, and Little local on 2026-10-22. Round 2 has three variants per family; final proportions, color pairings, layer split, and material treatment still await feedback.

## Validation

Inspect every concept at large and actual small sizes. Check SVG XML, dimensions, path-only flat fills, transparent foreground margins, no text/strokes/effects/raster/masks, group counts, and documented dark/mono mappings. Compare PNG exports with layer recompositions. Preview the self-contained HTML at desktop and narrow widths with T3 `html_preview`, then publish with `html_render`. Audit git scope, then commit the round. No iOS or JS application code changes are needed.

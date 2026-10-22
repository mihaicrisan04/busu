# Round 01 validation — 2026-10-22

## Vector and raster exports

`tools/verify.py` parses each saved foreground SVG, renders its alpha bounds, independently recomposes every appearance from the saved import layers and manifest color recipes, and compares those pixels with every PNG export.

```text
PASS: 10 concepts; 18 path-only 1024 SVG foreground groups; all artwork inside 176–848 safe inset.
PASS: all 150 appearance/size PNGs are exact recompositions of saved layers and manifest fills.
PASS: all preview PNGs are opaque squares; all 50 mono/tinted exports are grayscale.
PASS: no font, stroke, mask, filter, gradient, raster, or effect in any foreground SVG.
```

Every concept uses 1–3 foreground groups, below the requested approximate four-group limit. Each source preserves the full canvas. Per-concept size strips contain three labeled appearance rows at actual 180/120/60/32 pixels. A labeled default overview is included as `contact-sheet.png`.

The inset is a conservative working boundary, not an official template reproduced here. Final optical alignment and native lighting must be checked against Composer's actual grid once shortlisted.

## Visual and HTML review

- Viewed the live app-icon asset, dev counterpart, current brand-kit theme sheet, and August contact sheets for batches 01/02/03/04/06. Read the canonical brand docs, app-assets plan, archive notes, and landing tokens.
- Inspected the full default overview, per-concept rendered SVG bounds, a three-appearance size strip, and HTML previews. Resolved the wordmark's initial line overlap and the route layer intruding into its stop aperture.
- T3 `html_preview`, **728 px dark**: ten cards, 70 loaded images, no broken images, no horizontal overflow. Full content height 4864 px.
- T3 `html_preview`, **360 px light**: ten cards, 70 loaded images, no broken images, no horizontal overflow. Full content height 9171 px. Actual-size images wrap rather than shrink.
- A separate light preview exposed the final two cards, which were beyond the tall screenshot's capture limit, for visual inspection.
- Exercised shortlist selection and labels, filtering, default-only focus, corner-crop toggle, and opening/closing every size check inside the preview. All assertions passed; the published page starts with an empty shortlist.

```text
PASS: shortlist, label, filter, default focus, mask toggle, and size disclosure controls
```

## Repository checks

`mise run check` initially could not find Biome because this worktree had no dependencies installed. Ran `bun install --frozen-lockfile`, without changing manifests or lockfiles, then reran the required check:

```text
Checked 55 files in 16ms. No fixes applied.
Tasks: 2 successful, 2 total
Cached: 2 cached, 2 total
```

The two workspace typechecks were Turbo cache hits, replaying successful backend/landing results. The new HTML's inline interaction code was exercised separately as described above.

No iOS app code, asset catalog, `project.yml`, backend, landing, or dependency source changes are included. No native build was needed for this asset-only round. No final `.icon` file or native Liquid Glass/clear appearance verification is claimed. Those checks belong to the shortlisted/final direction in Icon Composer.

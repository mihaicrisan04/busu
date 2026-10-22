# Round 02 validation — 2026-10-22

## Export checks

`tools/verify.py` parses the saved SVG layers, verifies their structure and rendered alpha bounds, independently builds appearance composites from those layers and `manifest.json`, and compares every PNG at every requested size.

```text
PASS: 9 variants; 17 path-only 1024 SVG foreground groups; all artwork inside 176–848 safe inset.
PASS: all 135 appearance/size PNGs are exact recompositions of saved layers and manifest fills.
PASS: all preview PNGs are opaque squares; all 45 mono/tinted exports are grayscale.
PASS: no font, stroke, mask, filter, gradient, raster, or effect in any foreground SVG.
```

Groups per variation: 1–4. A1 and A3 have identical geometry and layer order; only fill/background recipes differ. The safe inset is a conservative working boundary, not an official Apple template reproduced here. Native grid alignment, materials, and the B3/C3 seams still need Composer inspection.

## Visual and interaction review

Aligned C3’s flat group join to an integer pixel boundary to remove an antialiasing seam. Viewed the default 3 × 3 contact sheet and the desktop/narrow HTML previews. Each family includes the selected round-1 reference. The page shows dark/mono thumbnails, literal 60/32 px images, and expandable 180/120 px images.

- Desktop preview: 728 px wide, dark page theme; nine cards, no horizontal overflow.
- Narrow preview: 360 px wide, light page theme; nine cards, no horizontal overflow, including with the large checks expanded.
- All 210 image elements loaded, including the hidden appearance-source pool used for switching. That pool keeps both the offline file and T3's inlined page self-contained.
- Exercised every default/dark/mono source change and awaited image decoding, plus shortlist selection/reset, filtering, square/rounded crop, and expanded size checks.

```text
PASS: default/dark/mono images, shortlist, filter, crop, expanded sizes, narrow layout
```

An initial T3 transport check found appearance URLs inside data attributes were not inlined. Replaced those URLs with references to preloaded image elements; all theme switches then passed without resource errors. The published page starts in default with an empty shortlist.

## Repository checks

```text
mise run check
Checked 55 files in 24ms. No fixes applied.
Tasks: 2 successful, 2 total
Cached: 2 cached, 2 total
```

Workspace typechecks were Turbo cache hits; the new inline HTML interaction code was checked separately through the preview. No iOS source, app asset catalog, project configuration, landing/backend code, or dependencies were changed. Round-1 files remain unchanged. No final native `.icon` or Liquid Glass verification is claimed.

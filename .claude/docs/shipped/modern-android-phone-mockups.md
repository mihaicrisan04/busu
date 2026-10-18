# Modern Android phone mockups

> **Status:** shipped · **Updated:** 2026-08-04

## Goal

Add a second Android mockup family with a current flagship silhouette and much
thinner bezels, while preserving the existing Pixel-style frame and previews.
Keep every result as exploratory repo assets outside the shipping landing app.

## Context

- The first set lives at `assets/landing-mocks/android-phone/` and intentionally
  remains unchanged.
- Six temporary 1080 × 2400 screenshots live in
  `/Users/mihai/Downloads/busu-android-screens/`.
- Samsung announced the Galaxy S26 family in February 2026. Its current front
  silhouette has a centered punch-hole, slimmer body, unified rounded corners,
  and close-to-edge display.

## Approach

Try a current browser-based Galaxy S26/S26+ mockup generator first and retain an
export only if its usage terms, transparency, geometry, and resolution are
appropriate. Otherwise generate an unbranded Galaxy S26-inspired thin-bezel
frame, remove its chroma key locally, and use deterministic screenshot
composition as with the existing set.

Downloaded or generated results go in a new sibling folder so the older set
stays available for direct comparison.

## Implementation

1. Verify the latest flagship design against Samsung's official 2026 pages.
2. Inspect available transparent S26 mockup generators and export one locally
   when suitable.
3. Create the new frame and six screenshot composites under
   `assets/landing-mocks/android-phone-modern/`.
4. Add a comparison contact sheet and document source, prompt, geometry, and
   screenshot replacement workflow.
5. Validate alpha, dimensions, and repeatability; run targeted lint and repo
   typechecking.

## Risks and edge cases

- Online generators may provide exports without clear reuse language or may
  rasterize a background instead of preserving alpha.
- The S26+ recommends 1470 × 3120 (9:19), while the development captures are
  1080 × 2400 (9:20); center cropping must not hide important edge UI.
- Very thin generated bezels can expose screenshot pixels outside rounded
  corners unless the compositor clips the screen precisely.

## Testing

- Visually compare the old and modern sets at the same scale.
- Confirm transparent corners, centered camera overlay, and six correctly
  ordered previews.
- Re-run the local compositor from the Downloads screenshots.
- Run targeted Biome checking and `bun run typecheck`; report unrelated global
  lint blockers separately.

## Result

- Preserved the original Pixel-style family unchanged.
- Added six transparent Galaxy S26+ finished composites using Imagy's
  front-facing Graphite mockup, without redistributing its raw device artwork.
- Added a separate repo-owned ultra-thin frame, six previews, a contact sheet,
  a reproducible Bun compositor, and the exact final generation prompt.
- Added a same-screenshot, same-height comparison across all three frames.

## Verification

- `bunx biome check assets/landing-mocks/android-phone/compose.mjs assets/landing-mocks/android-phone-modern/thin-frame/compose.mjs` passes.
- `bun run typecheck` passes for the landing and backend workspaces.
- Recomposition from `/Users/mihai/Downloads/busu-android-screens/` byte-matches
  all six reusable-frame previews.
- Thirteen finished frame/previews have the expected dimensions, transparent
  outer corners, and alpha channels; the generated camera center is opaque.
- `mise run check` remains blocked by eight pre-existing
  `lint/a11y/noSvgWithoutTitle` errors in `assets/brand-kit/in-app-icons/*.svg`.

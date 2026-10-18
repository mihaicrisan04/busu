# Android phone mockups

> **Status:** shipped · **Updated:** 2026-08-04

## Goal

Create a reusable, front-facing Android phone frame for landing-page exploration
and use the current Android development screenshots as temporary inserts. Keep
all outputs out of the shipping landing bundle until the app screenshots and
landing direction are approved.

## Context

- The current hero layers `screen-map` behind `phone-frame` and `hand` in
  `apps/landing/src/components/PhoneHand.astro`.
- The current frame is iPhone-shaped and sized for a 764 × 1640 screen mask.
- Six temporary Android screenshots are available in
  `/Users/mihai/Downloads/busu-android-screens/` at 1080 × 2400.
- Exploratory visual assets belong under `assets/`; `docs/design.md` requires a
  flat, calm presentation without gradients, glow, or decorative texture.

## Approach

Generate a clean, head-on Pixel-style obsidian frame with no branding, extract
it to transparency, then build deterministic preview composites from the
temporary screenshots. Preserve the empty frame separately so future final
screenshots can be swapped without regenerating the device art.

An internet-downloaded frame was considered, but a new unbranded frame avoids
unclear reuse rights and keeps the exact screen geometry under project control.

## Implementation

1. Generate and inspect the empty frame source on a flat chroma-key background.
2. Remove the key color, crop and normalize the frame.
3. Composite representative Android screenshots and make a contact sheet.
4. Document screen geometry and the replacement workflow under `assets/`.
5. Verify image dimensions, alpha, visual fit, and repository checks.

## Risks and edge cases

- Generated perspective or uneven bezels would make screenshot replacement
  unreliable; reject those outputs.
- The centered camera cutout must sit over the screenshot rather than becoming
  a transparent hole.
- The current screenshots are development-only and must not be wired into
  `apps/landing/public`.

## Testing

- Inspect the empty frame and representative composites at full resolution.
- Confirm transparent corners and a transparent screen opening.
- Confirm all six 1080 × 2400 screenshots fit the same geometry.
- Run `mise run check` because the plan and asset documentation are committed
  alongside the monorepo, even though no shipping code is changed.

## Verification result

- Generated six full-size previews and a contact sheet from the current
  1080 × 2400 Android captures.
- Confirmed the 725 × 1486 frame has transparent outer corners and screen
  opening, with the centered camera remaining opaque.
- The compositor reran successfully and targeted Biome checking passed.
- `bun run typecheck` passed for both workspaces.
- `mise run check` remains blocked by eight pre-existing
  `lint/a11y/noSvgWithoutTitle` errors under
  `assets/brand-kit/in-app-icons/`; those unrelated files were not changed.

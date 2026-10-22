# Modern Android phone mockups

> **Status:** thin frame shipped on `/android` (2026-09-25); S26+ set stays exploratory · **Updated:** 2026-09-25

This sibling set keeps the original `../android-phone/` mocks untouched and
tests two much more current thin-bezel directions.

## What to review

- `comparison.png` — original frame, sourced Galaxy S26+ frame, and reusable
  generated thin frame at the same scale
- `s26plus-contact-sheet.png` — six finished Galaxy S26+ mockups
- `s26plus-finished/` — full-resolution transparent S26+ mockups
- `thin-frame/contact-sheet.png` — six mocks using the repo-owned reusable frame
- `thin-frame/thin-frame.png` — empty transparent frame for future screenshots

## Sourced Galaxy S26+ set

The finished S26+ composites use the front-facing Graphite hardware art from
[Imagy's Android Mockup Generator](https://imagy.app/android-mockup/). Imagy
describes the tool as free, local-only, and capable of transparent PNG exports.
Its terms say users retain ownership of images they create, while the platform
itself may not be copied or redistributed. For that reason only the six finished
mockups are stored here; Imagy's raw device, mask, and shadow assets are not.

The 1080 × 2400 development screenshots are center-cropped slightly to fit the
S26+ tool's recommended 1470 × 3120 screen ratio.

## Design reference

Samsung announced the Galaxy S26 family in February 2026. Its official
[design story](https://design.samsung.com/global/contents/view/galaxy-s26)
describes a slimmer body and a unified rounded silhouette across the lineup.
The official [S26 product page](https://www.samsung.com/uk/smartphones/galaxy-s26/)
shows the centered punch-hole and near-edge display used as the reference here.

The reusable thin frame is baked into the `/android` landing screens (recipe in
`assets/screenshots/README.md`); the S26+ composites are not used.

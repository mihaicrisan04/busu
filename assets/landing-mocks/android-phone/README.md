# Android phone mockups

> **Status:** exploratory, not wired into the landing page · **Updated:** 2026-08-04

This folder contains a reusable, unbranded Pixel-style Android phone frame and
temporary composites made from the current development screenshots. The frame
is intentionally separate from the screenshots so the app UI can change
without regenerating the device hardware.

## Review files

- `contact-sheet.png` — all six current screenshots in the frame
- `previews/` — full-size transparent PNG mocks
- `pixel-style-frame.png` — empty transparent frame for future screenshots

The current preview order is launch, clean map, route sheet, first vehicle
state, second vehicle state, and schedules.

## Swap in newer screenshots

Screenshots should be portrait PNG/JPEG/WebP files at a 9:20 aspect ratio. Run:

```bash
bun assets/landing-mocks/android-phone/compose.mjs /path/to/screenshots
```

The reusable screen box inside the 725 × 1486 frame is:

- left: 41 px
- top: 31 px
- width: 638 px
- height: 1418 px
- corner radius: 58 px

The compositor fills that box exactly and places the hardware on top, including
the centered camera cutout.

## Source and prompt

`sources/pixel-style-frame-chroma.png` is the built-in image-generation output.
`sources/pixel-style-frame-extracted.png` is the locally keyed intermediate.
The final frame was widened slightly and tightly cropped so its opening matches
the 1080 × 2400 Android captures without visible distortion.

Final generation prompt:

> Edit the previous generated Android phone frame. Change only the phone and
> screen proportions: make the usable green display opening exactly 20:9
> portrait, suitable for an undistorted 1080 × 2400 screenshot. Make the overall
> phone slightly wider and a little shorter to look like a real Pixel 9 Pro.
> Keep the exact straight-on centered front view, obsidian/graphite hardware,
> symmetric thin bezel, restrained highlights, side buttons, and a perfectly
> circular centered black punch-hole camera. Keep the outer background and
> inner display opening flat solid #00ff00. No content, logo, text, watermark,
> perspective, tilt, iPhone notch, Dynamic Island, or home indicator.

The design uses current Pixel front-view cues but does not copy or ship a
third-party mockup, avoiding unclear asset reuse rights.

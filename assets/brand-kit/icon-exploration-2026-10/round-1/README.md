# Round 01 — broad directions

> **Status:** ready for design feedback · **Updated:** 2026-10-22

[Open the interactive review](review.html) · [PNG overview](contact-sheet.png)

![Round 01 overview](contact-sheet.png)

| # | Direction | What it explores | Main design risk |
|---|---|---|---|
| [01](01-big-b/NOTES.md) | Big B | SF Pro Rounded Black; heavy, slightly leaning monogram | Weak category cue |
| [02](02-little-local/NOTES.md) | Little local | Squat bus front; windscreen and two lamp cutouts | Familiar category symbol |
| [03](03-one-bend/NOTES.md) | One bend | One fat elbow with one oversized stop | L/pipe reading |
| [04](04-here-bus/NOTES.md) | Here, bus | Bus cabin with offset map-marker pointer | Speech-bubble reading |
| [05](05-busu-block/NOTES.md) | bu / su | Whole name in a two-line rounded word block | Letter density at 32 px |
| [06](06-trolley-crown/NOTES.md) | Trolley crown | Thick paired collector poles and a broad cabin | Tram/antenna ambiguity |
| [07](07-busu-seal/NOTES.md) | Busu seal | Soft scalloped stamp, bouncing lowercase b | Lifestyle-brand association |
| [08](08-sidekick/NOTES.md) | Sidekick | Wide side-profile bus, two windows, two wheels | Small horizontal silhouette |
| [09](09-three-together/NOTES.md) | Three together | Three top-down vehicle capsules as a live fleet | Complexity at tiny sizes |
| [10](10-go-stop/NOTES.md) | Go stop | Bearing arrow with a punched stop aperture | Generic navigation association |

This round deliberately steps away from the thin double-loop route/B studies in the August archive. Bus-front and marker ideas revisit requested metaphors with much simpler vector construction; they do not reuse the earlier raster art. All concepts share the same purple canvas so color does not bias the first silhouette comparison.

## Files per direction

- `foreground-1.svg` … `foreground-3.svg`: separately saved importable groups, 1024 × 1024 with transparent margins. Use original coordinates and scale.
- `NOTES.md`: intent, tradeoff, layer order, solid background, and exact default/dark/mono fill mapping.
- `preview-{default,dark,tinted}.svg`: **flattened review composites only**; do not import these as foreground groups.
- `preview-{appearance}-{1024,180,120,60,32}.png`: 15 opaque, unmasked flat PNGs per concept.
- `size-strip.png`: actual-pixel 180/120/60/32 rows, ordered default, dark, tinted. Labels and neutral backing are part of the review sheet only.

`manifest.json` records layer/fill recipes. `review.html` embeds its own images for portable, offline review; it shows all appearances, approximate corner crops, and actual-size checks. Local shortlist selections do not send messages or alter files.

## Regeneration

Requires Python 3, `rsvg-convert`, ImageMagick 7, and macOS's SF rounded font for review labels. No JS dependencies are added.

```sh
python3 assets/brand-kit/icon-exploration-2026-10/round-1/tools/generate.py
```

This overwrites round 1 exports; use a new round folder for design iterations. Typography is cached in `tools/type-outlines.json`, originally extracted from `.AppleSystemUIFontRounded-Black` using `tools/outline-type.swift`. To refresh it on macOS:

```sh
swift assets/brand-kit/icon-exploration-2026-10/round-1/tools/outline-type.swift > assets/brand-kit/icon-exploration-2026-10/round-1/tools/type-outlines.json
```

Verify the saved layer recipes and all raster exports:

```sh
python3 assets/brand-kit/icon-exploration-2026-10/round-1/tools/verify.py
```

See [VALIDATION.md](VALIDATION.md) for export and review checks. No `.icon` document, native material claim, or final selection is included at this stage.

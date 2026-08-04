# Batch 02 — minimal route ribbons

> **Status:** ready-for-review · **Updated:** 2026-08-02

Batch 02 narrows around the strongest idea from batch 01: a transit route that
quietly forms the Busu initial. The goal is less illustration and more symbol.

## Constraints

- one primary gesture
- one or two stop nodes maximum
- solid colors only; no gradients, shadows, texture, or depth
- no literal bus, pin, street map, lettering, or route number
- must remain recognizable at 60 px and plausible at 32 px
- full-bleed square source; iOS supplies the final corner mask

## Directions

1. `ribbon-a-single-line.png` — one continuous B-shaped route with two terminals
2. `ribbon-b-negative-space.png` — the route appears as a white cutout in purple
3. `ribbon-c-lowercase-loop.png` — a softer lowercase-b construction
4. `ribbon-d-two-mode-merge.png` — two solid purple paths merging into one mark
5. `ribbon-e-live-notch.png` — an ultra-simple route B with one motion notch
6. `ribbon-f-interchange.png` — one interchange joining two branch loops

## Contact sheets

Icons are ordered A–F, left-to-right and top-to-bottom:

![Minimal route-ribbon directions](contact-sheet-icons.png)

The scale test shows 160 px, 60 px, and 32 px rows:

![Minimal route-ribbon scale test](size-test-icons.png)

## Initial read

| Direction | What works | What breaks |
|---|---|---|
| A — single line | Reads as a route first and preserves the soft double loop. | The second dot disconnected from the route, and the silhouette starts to resemble a lowercase letter. |
| B — negative space | Strongest icon presence, highest contrast, and clearest at 32 px. | Still reads as a B before it reads as transit; needs a more ownable central route gesture. |
| C — lowercase loop | Extremely clean and friendly. | Reads as a musical note or generic lowercase b. |
| D — two-mode merge | The two routes hint at mode convergence. | Becomes the number 3 at every scale; the generated colors blended instead of staying solid. |
| E — live notch | The small cut suggests direction and survives scaling. | Also reads as 3, and the notch leans toward fast-forward symbolism. |
| F — interchange | One node and two branches are mechanically simple. | Too typographic and close to existing B/Bitcoin-like monograms. |

The strongest next direction is **B**, rebuilt with the full-bleed reverse-field
contrast from this batch but a subtler route/interchange gesture from batch 01.
This batch also confirms that the final candidate should be redrawn as clean
vector geometry with exact solid tokens; the generated gradients are useful for
shape exploration but violate the production brand contract.

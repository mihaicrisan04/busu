# Batch 01 review

> **Status:** ready-for-review · **Updated:** 2026-08-02

This is a deliberately broad first pass. The PNGs are visual hypotheses, not
production artwork. Nothing in this folder is wired into the app.

## Contact sheets

Icons, ordered A–D from top-left:

![Icon directions A through D](contact-sheet-icons.png)

Supporting illustrations, live city then ride flow:

![Supporting illustration directions](contact-sheet-illustrations.png)

## Review order

1. Open `size-test-icons.png` first. The top row is 180 px and the bottom row is
   60 px, ordered A–D.
2. Use `contact-sheet-icons.png` to compare full-size construction.
3. Open individual 1024 × 1024 icon PNGs only after choosing a promising
   silhouette.
4. Use `contact-sheet-illustrations.png` to judge illustration language, not
   icon direction.

## Initial read

| Direction | What works | What needs another pass |
|---|---|---|
| A — friendly front | Warm, unmistakably transit, connects to the current onboarding placeholder. | Most conventional; small route squiggle and vehicle details weaken at tiny sizes. |
| B — route ribbon | Strongest small-size silhouette; connects the Busu initial to route geometry without a literal vehicle. | The B is currently too explicit and geometrically stiff; next pass should make it feel more like a route discovered in negative space. |
| C — live pin | Fastest product comprehension and very strong at tiny sizes. | Category-generic location-pin risk; needs one ownable Busu gesture and a less ordinary backdrop. |
| D — three-mode network | Suggests modes converging and has playful motion. | The generation missed the exact three-path/color constraint and starts to resemble accessibility/media symbols. Treat as a metaphor seed, not a candidate. |

The current recommendation is to iterate **B and C**, with one more controlled A
variant as a personality benchmark. D should pause unless its network idea is
rebuilt with much stricter geometry.

## Supporting artwork read

- `illustration-live-city.png` has a useful Cluj-shaped story: river, hills,
  vehicles, and routes. It is too dimensional and softly graded for the final
  brand system, but it is a good composition reference for a flatter redraw.
- `illustration-ride-flow.png` is clear and extremely reusable across onboarding
  and landing crops. Its individual pin/calendar/star/clock symbols are generic,
  so a selected icon language should be pushed back into them later.

## Files

- `icon-a-friendly-front.png` through `icon-d-three-mode-network.png` — normalized
  1024 × 1024 review masters.
- `sources/` — untouched 1254 × 1254 built-in generation outputs.
- `illustration-live-city.png`, `illustration-ride-flow.png` — supporting visual
  seeds.
- `contact-sheet-icons.png`, `contact-sheet-illustrations.png` — quick visual
  comparisons.
- `size-test-icons.png` — 180 px and 60 px raster tests.
- `prompts.md` — creative brief and the exact prompt set.

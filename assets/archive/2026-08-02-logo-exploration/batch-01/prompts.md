# Batch 01 — broad directions

> **Status:** generated · **Updated:** 2026-08-02

This batch explores four intentionally different icon metaphors before choosing
a visual system. Supporting artwork is kept secondary to the icon search.

## Icon directions

1. `icon-a-friendly-front.png` — evolve the current friendly front-facing bus
   placeholder into a bold, ownable face.
2. `icon-b-route-ribbon.png` — a route line folding into a subtle B, with stop
   dots and no literal vehicle.
3. `icon-c-live-pin.png` — merge a live vehicle marker, windshield, and location
   pin into one silhouette.
4. `icon-d-three-mode-network.png` — three mode-purple paths joining into a
   compact network symbol.

## Supporting directions

1. `illustration-live-city.png` — a playful live-network view of Cluj for
   onboarding or a landing feature section.
2. `illustration-ride-flow.png` — a wider editorial scene connecting map,
   timetable, favourite route, and arrival countdown motifs.

## Exact generation prompts

All six images used the built-in image generation tool. Generated sources were
copied into this project; icon review masters were then normalized to 1024 px.

### A — friendly front

```text
Use case: logo-brand
Asset type: exploratory iOS app icon master for Busu Cluj, a live public-transport tracker for Cluj-Napoca
Primary request: Create a single friendly front-facing city bus symbol with a distinctive face-like personality, evolved from a simple white bus front. It should feel playful, confident, and immediately readable as public transport, not childish.
Scene/backdrop: full-bleed square field using a restrained two-tone composition of #6D44B8 and #4B2E83; no inset icon tile and no baked rounded outer corners
Subject: one centered white bus-front silhouette with a wide windshield, two tiny warm-yellow headlights, two dark wheels, and one subtle route-line detail
Style/medium: crisp flat vector-like brand artwork, strong silhouette, rounded geometry, minimal shapes
Composition/framing: centered, generous safe area, fills about 68 percent of the canvas, designed to remain clear at 40 pixels
Color palette: #4B2E83, #6D44B8, white, tiny #FFD666 accent only
Constraints: exact 1:1 square composition; one symbol only; no words, letters, route numbers, mockup, phone, border, bevel, glass, or shadow; no transparency; preserve a simple silhouette suitable for default, dark, and tinted variants
Avoid: gradients, glossy 3D, photorealism, excessive vehicle detail, smiling mouth, eyes, mascots, generic stock-icon appearance, watermark
```

### B — route ribbon

```text
Use case: logo-brand
Asset type: exploratory iOS app icon master for Busu Cluj, a live public-transport tracker for Cluj-Napoca
Primary request: Create an ownable abstract transit-route ribbon that folds into a subtle lowercase or uppercase B silhouette without looking like typography first. The path should suggest a route on a map and live movement.
Scene/backdrop: full-bleed warm off-white or very pale lavender square field; no inset tile and no baked rounded outer corners
Subject: one thick continuous rounded route line in #4B2E83 and #6D44B8, forming two clean lobes with exactly three round stop nodes; a small forward notch or arrow may imply live motion
Style/medium: crisp flat vector-like logo, bold geometric negative space, friendly rounded construction, Swiss transit clarity with playful warmth
Composition/framing: centered, nearly symmetrical but lively, large simple silhouette with wide spacing, legible at 40 pixels
Color palette: #4B2E83, #6D44B8, #9173D6, warm off-white; no other colors
Constraints: exact 1:1 square composition; no literal vehicle; no words, separate letter glyph, route numbers, mockup, border, shadows, transparency, or baked rounded outer corners
Avoid: infinity symbol, paperclip, location pin, maze, generic monogram, gradients, 3D, glow, excessive nodes, fine lines, watermark
```

### C — live pin

```text
Use case: logo-brand
Asset type: exploratory iOS app icon master for Busu Cluj, a live public-transport tracker for Cluj-Napoca
Primary request: Fuse a live map vehicle marker, a location pin, and a bus windshield into one compact distinctive silhouette. It must read first as a live transit vehicle and only second as a pin.
Scene/backdrop: full-bleed #4B2E83 square field with one large #9173D6 geometric area for depth; no inset tile and no baked rounded outer corners
Subject: one centered white marker silhouette with a rounded rectangular windshield cutout and a small triangular pointer integrated into its base; one tiny stop dot may accompany it
Style/medium: crisp flat vector-like brand mark, chunky rounded geometry, minimal and high contrast
Composition/framing: centered, bold, fills about 65 percent of the canvas, safe margins, clear at notification size
Color palette: #4B2E83, #9173D6, white only
Constraints: exact 1:1 square composition; one main symbol; no text, letters, route numbers, streets, map screenshot, mockup, border, shadows, transparency, or baked rounded outer corners
Avoid: generic Google Maps pin, shield, chat bubble, glossy 3D, gradients, glow, tiny details, watermark
```

### D — three-mode network

```text
Use case: logo-brand
Asset type: exploratory iOS app icon master for Busu Cluj, a live public-transport tracker for Cluj-Napoca
Primary request: Create a compact abstract network symbol from exactly three thick rounded transit paths representing tram, trolleybus, and bus. The three paths should converge into a memorable central interchange, with subtle forward motion and a friendly character.
Scene/backdrop: full-bleed near-white square field; no inset tile and no baked rounded outer corners
Subject: three bold curved paths in #4B2E83, #6D44B8, and #9173D6, each ending in one round terminal dot, interlocking without visual clutter around a clean central negative-space shape
Style/medium: crisp flat vector-like logo, bold rounded geometry, simple and balanced, playful but mature
Composition/framing: centered, large silhouette, very few shapes, strong negative space, readable at 40 pixels
Color palette: exactly #4B2E83, #6D44B8, #9173D6, near-white
Constraints: exact 1:1 square composition; exactly three paths and three terminal dots; no words, letters, route numbers, vehicles, location pin, mockup, border, shadow, transparency, or baked rounded outer corners
Avoid: recycling symbol, propeller, flower, Celtic knot, metro-map complexity, gradients, 3D, glow, thin lines, watermark
```

### Live city illustration

```text
Use case: illustration-story
Asset type: reusable square onboarding or landing-page feature illustration for Busu Cluj
Primary request: Show Cluj-Napoca as a friendly live transit network seen from a gently tilted top-down view, with buses, one tram, and one trolleybus visibly moving along purple routes.
Scene/backdrop: simplified Cluj city geometry with the Someșul Mic river as one soft blue curve, a compact street grid, small green park shapes, and a subtle hill edge; evoke the city without copying a real map or drawing detailed landmarks
Subject: exactly three chunky white transit vehicles, each on a different thick rounded purple route; circular stop nodes and tiny directional notches make the network feel live
Style/medium: clean flat editorial vector-like illustration, rounded geometry, tactile paper-cut clarity without texture or 3D
Composition/framing: one cohesive central scene inside a square, generous calm margins, suitable behind or above onboarding copy, no UI screenshots
Color palette: #4B2E83, #6D44B8, #9173D6, warm off-white, restrained pale blue river, restrained pale green parks
Lighting/mood: bright, calm, optimistic, useful rather than decorative
Constraints: no words, labels, numbers, logos, phone frame, people, cast shadows, glow, glass, detailed buildings, or watermark
Avoid: gradients, photorealism, isometric 3D, dense map detail, neon colors, generic futuristic smart-city imagery
```

### Ride-flow illustration

```text
Use case: illustration-story
Asset type: reusable wide-feeling onboarding or landing-page editorial illustration for Busu Cluj
Primary request: Create a single visual journey from finding a vehicle live, to checking its timetable, to favoriting a route, to seeing a short arrival countdown. Express these four moments through connected symbols rather than a literal app screenshot.
Scene/backdrop: warm off-white flat background with a thick purple route flowing horizontally in a soft S curve
Subject: four large rounded stations integrated into the route: a live vehicle marker, a small timetable grid made only of simple blocks, a warm-yellow favorite star, and a bold circular arrival clock/countdown motif without digits; include one tiny white bus moving between them
Style/medium: crisp flat editorial vector-like illustration matching a premium native iOS app, rounded and friendly, minimal
Composition/framing: panoramic story composed safely within a square canvas so it can crop to landscape or portrait; strong negative space and no text area assumptions
Color palette: #4B2E83, #6D44B8, #9173D6, warm off-white, tiny #FFD666 star accent
Lighting/mood: calm, reassuring, playful, practical
Constraints: no words, numbers, typography, screen mockup, phone, people, location-map brand look, shadow, glass, glow, or watermark
Avoid: gradients, 3D, photorealism, thin lines, busy infographics, decorative confetti, generic corporate illustration style
```

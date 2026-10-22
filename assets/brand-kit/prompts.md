# F brand-kit prompt ledger

All raster concepts were generated with the built-in image generator on
2026-08-02, using `reference/f-selected.png` as Image 1. Source exports are
preserved in `sources/` and normalized deliverables are stored by usage.

## App icons

Every icon prompt locked the F silhouette, two stations, center notch, route
weight, spacing, and large counters. Shared constraints were: square 1024 ×
1024 source, full-bleed field, no baked corner mask, text, new symbols,
typographic B, extra branches, mockup, device, border, or chunkier stroke.

| Output | Requested treatment |
|---|---|
| `ios-default.png` | deep purple `#4B2E83` field, warm off-white `#FFFDF8` route, extremely subtle tonal depth |
| `ios-dark.png` | near-black violet `#17111F` field, lavender `#D0C2F7` route, no glow |
| `ios-tinted.png` | grayscale-only `#D7D7D9` field and charcoal `#242428` route |
| `ios-inverted-light.png` | warm off-white field and deep-purple route |
| `ios-trolleybus.png` | trolleybus purple `#6D44B8` field and warm off-white route |
| `ios-bus-soft.png` | pale lavender `#D0C2F7` field and deep-purple route |

The exact shared instruction was:

```text
Use case: logo-brand.
Asset type: production-oriented iOS app icon, <appearance named above>.
Input images: Image 1 is the selected Busu Cluj F logo and the exact geometry reference.
Primary request: preserve the compact two-loop route, two stations, center notch, proportions, route weight, spacing, and generous counters exactly. Change only the requested theme and refine edge cleanliness.
Composition: centered square artwork with the same scale and safe margin as Image 1.
Constraints: square 1024x1024 source; no baked rounded corners; no text; no new symbols; no conventional font B; no extra route branches; no heavy or chunky stroke; no mockup; no device; no border; no decorative effects.
```

## Onboarding shared light block

```text
Style/medium: minimal flat vector-like editorial illustration for a native iOS onboarding screen; rounded friendly geometry; crisp edges; calm composition; no gradients, glow, 3D, texture, or cast shadows.
Color palette: light theme — soft neutral #F6F6F7 background, deep purple #4B2E83, trolleybus purple #6D44B8, bus purple #9173D6, warm off-white #FFFDF8, tiny system-yellow accent only where requested.
Composition: square 1024x1024 artboard; central visual occupies about 70%; generous outer breathing room for mobile layout.
Constraints: no text, no numbers, no phone frame, no screenshot, no mockup, no baked rounded outer corners, no watermark.
```

## Onboarding shared dark block

```text
Style/medium: minimal flat vector-like editorial illustration for a native iOS onboarding screen; rounded friendly geometry; crisp edges; calm composition; no gradients, glow, 3D, texture, or cast shadows.
Color palette: dark theme — near-black #131316 background, lavender #A78BEA, #BCA6F0, #D0C2F7, and restrained off-white #FFFDF8.
Composition: square 1024x1024 artboard; central visual occupies about 70%; generous outer breathing room for mobile layout.
Constraints: no text, no numbers, no phone frame, no screenshot, no mockup, no baked rounded outer corners, no watermark.
```

Each onboarding prompt used the matching theme block plus one of these exact
requests:

### Welcome

```text
Use case: illustration-story.
Asset type: Busu Cluj onboarding welcome hero, <light or dark> theme.
Input images: Image 1 is the selected F mark and the exact brand-shape reference.
Primary request: feature the F transit-route mark intact at the center as a clean brand emblem. Add only three restrained short route fragments and small station dots behind it to suggest a connected city, without cluttering or touching the logo.
```

### Live vehicles

```text
Use case: illustration-story.
Asset type: Busu Cluj onboarding hero for live vehicles, <light or dark> theme.
Input images: Image 1 is the selected F mark and the route-geometry style reference.
Primary request: create an abstract top-down Cluj transit map made from three softly rounded purple routes with circular stops. Place three small rounded vehicle capsules on the routes, each with a simple bus or tram silhouette but no text or route numbers. Let one route subtly echo the two-loop F shape.
```

### Schedules and favourites

```text
Use case: illustration-story.
Asset type: Busu Cluj onboarding hero for schedules and favourites, <light or dark> theme.
Input images: Image 1 is the selected F mark and the route-geometry style reference.
Primary request: show three clean stacked rounded departure cards connected by one thin two-loop route. Each card uses abstract bars and dots instead of text. Add one small system-yellow favourite star as the only non-purple accent. Include the F center-notch rhythm subtly in one route junction.
```

### Nearby location

```text
Use case: illustration-story.
Asset type: Busu Cluj onboarding hero for nearby location, <light or dark> theme.
Input images: Image 1 is the selected F mark and the route-geometry style reference.
Primary request: show a centered user-location dot with two static soft rings, connected to the nearest circular station on a clean rounded purple route. The route bends into a subtle two-loop F echo, and a tiny vehicle capsule approaches the station. Keep the location metaphor clear without using a generic map-pin silhouette.
```

## Landing shared block

```text
Input images: Image 1 is the selected Busu Cluj F mark and the geometry/style anchor.
Style/medium: premium minimal flat vector-like brand illustration; rounded route geometry; precise circular stops; editorial and calm; no photorealism, no 3D, no glow, no glossy effects, no decorative texture, no fake app UI.
Constraints: no text, no letters other than the abstract F-shaped brand route, no numbers, no watermark, no phone or device frame, no people, no baked rounded outer corners.
```

### Landing hero, light and dark

```text
Use case: ads-marketing.
Asset type: wide landing-page hero artwork, <light or dark> theme.
Primary request: expand the selected F route into an elegant connected transit network crossing the canvas, with sparse rounded branches, station dots, and three tiny bus/tram capsules. Keep the original F mark unmistakable as the main anchor on the right half.
Composition: design a wide 16:9 scene inside the square output, concentrated in the central horizontal band; main F artwork on the right 45%; preserve generous clean negative space on the left for real HTML headline and form.
```

The light hero requested warm off-white `#FFFDF8` with subtle `#F6F6F7` map
blocks and the three light-theme purples. The dark hero requested `#131316`,
barely visible deep-violet blocks, and the three dark-theme lavenders.

### Landing feature tiles

```text
Use case: illustration-story.
Asset type: landing-page feature illustration for <real-time vehicle tracking | schedules and favourites | nearby stops and location>.
Scene/backdrop: soft neutral #F6F6F7.
Color palette: #4B2E83, #6D44B8, #9173D6, off-white; the schedules tile may use one tiny #FFD666 star.
Composition: square tile, visual centered with generous 12% padding.
```

Feature-specific requests were the same concepts as onboarding: three vehicle
capsules on an F-shaped network; three abstract timetable cards with one star;
and a location puck connected to its nearest stop without a generic pin.

### Social artwork

```text
Use case: ads-marketing.
Asset type: social sharing and open-graph brand artwork for Busu Cluj.
Primary request: compose the selected F route mark as a strong left-side emblem while an elegant sparse Cluj transit network flows toward the right, with three route shades, circular stops, and tiny bus/tram capsules. Keep it recognizable at thumbnail size.
Scene/backdrop: deep purple #4B2E83 with restrained tonal depth.
Color palette: warm off-white #FFFDF8 plus #BCA6F0 and #D0C2F7 details.
Composition: design a wide 1200x630 scene inside the central horizontal band of the square output; leave a clean quiet region on the lower right for optional real HTML or post copy, but render no text.
```

# Bus dot theming (system appearance) + SF Rounded labels

> **Status:** shipped · **Updated:** 2026-06-13

## Goal

Make the vehicle dots feel native, like Apple Maps:

1. The dot background respects the system theme — white in light mode, a darker
   gray in dark mode (Apple Maps' default pin background), instead of always white.
2. The route number inside the dot uses the **Apple rounded, bold** font
   (SF Rounded) instead of the default system font.

Map-annotation styling only — distinct from the sheet redesign
(`ios-route-sheet-redesign.md`).

## Context

`apps/ios/Sources/Views/TransitMapView.swift`:

- `VehicleAnnotationView` — single dot. `circleView.backgroundColor = .white`
  (hardcoded); `labelView.font = .systemFont(ofSize: 12, weight: .bold)`.
- `ClusterAnnotationView.createBubble(for:size:)` — cluster member bubbles, same
  hardcoded white bg and `.systemFont(...weight: .bold)` for the route label.
- `setSelected(...)` flips the background to the route color when selected — that
  behavior stays; only the *unselected* background becomes theme-aware.

## Approach

- **Theme-aware background**: replace hardcoded `.white` with a dynamic
  `UIColor` that resolves per `UITraitCollection.userInterfaceStyle` — light →
  white, dark → a dark gray matching Apple Maps (≈ `UIColor.secondarySystemBackground`
  or a tuned `systemGray5/6`; pick by eye against Apple Maps in dark mode). Use
  `UIColor { traits in ... }` so it updates live on appearance change. Apply in
  both `VehicleAnnotationView` and the cluster bubbles.
- **SF Rounded labels**: build a rounded, bold font via
  `UIFont.systemFont(ofSize:weight:.bold)` → `.fontDescriptor.withDesign(.rounded)`
  → `UIFont(descriptor:size:)` (fallback to the plain bold font if the descriptor
  is nil). Apply to `VehicleAnnotationView.labelView` and the cluster bubble
  labels. Keep `adjustsFontSizeToFitWidth`.
- Label/route-number **color** logic (per vehicle type) stays; only font +
  background change. Verify contrast of the type-colored text on the dark
  background (e.g. systemBlue on dark gray) — darken/lighten the text color for
  dark mode if needed.

## Risks / edge cases

- Annotation views are reused (dequeued) — set the dynamic color/font in
  `init`/`configure`, not as a one-off, so reuse keeps the styling.
- Live appearance switch (Settings → dark mode) should restyle existing dots;
  `UIColor` dynamic providers handle the background, but verify the cluster
  bubbles (rebuilt in `configure`) and selected-state colors.
- The selected dot uses the route color as background — ensure the rounded white
  text still reads on it in both themes (unchanged behavior, just confirm).

## Testing plan (manual)

- Light mode: dots white, numbers rounded+bold — unchanged-looking but rounded.
- Dark mode: dots dark gray like Apple Maps, numbers legible.
- Toggle appearance with the app open → dots restyle without needing a relaunch.
- Clusters (+N bubbles) match the single-dot styling in both themes.
- Selected dot still highlights in the route color with white rounded text.

## Outcome (implemented 2026-06-13)

Shipped via `DotStyle` (a small file-scoped helper in `TransitMapView.swift`):
- `DotStyle.background` — dynamic `UIColor` (white / `white:0.20` dark), applied to
  `VehicleAnnotationView`, cluster bubbles, and the unselected-dot reset.
- `DotStyle.roundedFont(size:weight:)` — SF Rounded via `withDesign(.rounded)`,
  `.heavy`, on dot + cluster labels.
- `DotStyle.countBackground` — the cluster `+N` badge, also theme-aware
  (`white:0.56` light / `white:0.32` dark) so it tracks appearance.

Extras folded in beyond the original plan:
- **Selected route's vehicles don't cluster** when zoomed out — a unique
  `clusteringIdentifier` (`"solo-<id>"`) per vehicle while selected; a `nil`
  identifier crashes MapKit's cluster grouping (`key cannot be nil`).
- Route line: thicker active (6.5pt) over a more-visible inactive (0.5α), round joins.
- A direction cue along the line (`ChevronPolylineRenderer`) — **the chevron look
  is being iterated on for a more native feel**, see follow-up.

Verified in light + dark on the simulator (dots, cluster bubbles, `+N` badge).

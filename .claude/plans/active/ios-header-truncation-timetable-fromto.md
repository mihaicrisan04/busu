# iOS: header tail-truncation + timetable from/to swap widget

> **Status:** in-progress (v2 implemented, awaiting Mihai's on-device testing;
> uncommitted on `develop`) · **Updated:** 2026-08-01

## v2 (after first round of testing)

Header truncation approved as-is. From/to block redesigned on feedback (ragged
label column; switcher interrupted "leaves at:" → table flow):

- Inline wrapping sentence via existing `FlowLayout`: "The next ⟨LineChip⟩ from
  ⟨StationPill⟩ to ⟨StationPill⟩ leaves at:" — plain words carry the pills'
  3pt vertical padding so top-aligned flow rows read centred.
- `DirectionSwapHeader` deleted → `Views/Components/StationPill.swift` now holds
  `StationPill` (neutral cardInterior pill) + `SwapDirectionButton` (flat 34pt
  circle, no litCard — flat-buttons rule) placed trailing the "Timetable" title.
- Endpoints now prefer `directionStops[dir].first/.last` (agrees with the stops
  rail; headsign stays header-only); scraped in/out names are the pre-load
  fallback.
- `"from"`/`"to"` aren't auto-extracted (passed through a `LocalizedStringKey`
  helper) — added manually to `Localizable.xcstrings` ("de la"/"spre") plus ro
  for "Swap direction"; survives a build re-sync.

## Goal

Two UI/UX polish items on the route sheet:

1. The nav-bar direction switcher label overlaps the leading `LineNumber` badge
   when the line short name is wide (3–4 chars, e.g. "43B", "100E") *and* the
   headsign is long. Truncate to **15 chars, tail** (not middle — headsigns are
   destination names; "Str. Bucureșt…" reads better than "Str. Bu…urești").
2. The timetable section ("The next [chip] leaves at:") shows no stations. Add
   a **from/to block** with the full origin + destination stop names and a
   **swap button** that flips the direction — same effect as the header menu.

## Context

- `apps/ios/Sources/Views/RouteSheet.swift`
  - toolbar 249–277: leading `LineNumber(size: 28).fixedSize()`, principal =
    headsign switcher (`Menu` + `Picker`, 285–308), *not* a page.
  - `headsignTitleLimit = 16` + `middleTruncated(to:)` at 310–317; label built
    by `headsignLabel(for:interactive:)` 321–344; full string in menu rows.
  - `directionSelection` binding 218–226 flips `currentDirection` + calls
    `onDirectionChange`; `otherDirection`/`allDirections` 234–245;
    `showDirectionMenu = !isLiveBus && otherDirection != nil` (212–214).
  - Content crossfades via `.id(displayDirection)` — both directions preloaded
    by `LineDetailViewModel`, so flipping is instant.
- `apps/ios/Sources/Extensions/String+Truncation.swift` — `middleTruncated`
  has exactly one call site (RouteSheet 316).
- `apps/ios/Sources/Views/TimetableView.swift:22-31` — `LeadInSubtitle { "The
  next" LineChip "leaves at:" }`; receives no station names today.
- From/to data: `PlainSchedule.inStopName`/`outStopName`
  (`Models/Schedule.swift:14-15`), paired per direction as
  `boardStop`/`destination` in `Models/RouteScheduleSummary.swift` (dir 0 =
  in→out, dir 1 = out→in). Fallback: `directionStops[dir].first/.last.stopName`.
- Tokens: `DS.Space`, `DS.Radii.pill`, `DS.Motion.snappy`, `litCard`,
  `Color(.systemGray6)` for neutral chips, `.sensoryFeedback(.selection)`.

## Approach (agreed with Mihai 2026-08-01)

1. **Truncation**: replace `middleTruncated` with a tail `truncated(to:)`
   (prefix, trim trailing whitespace, "…"), limit 15. Keep char-count
   pre-truncation (iOS 26 toolbar quirks: overflowing principal loses taps).
   Add `accessibilityLabel` with the full headsign. Delete `middleTruncated`.
2. **From/to block** under the lead-in sentence, above the day picker:
   - two stacked rows `from [pill] / to [pill]`, swap button trailing,
     vertically centered spanning both rows (flight-search pattern).
   - station pills: `litCard` pill shape, **neutral** `systemGray6` fill,
     `.subheadline.weight(.semibold)`, `.lineLimit(1)` +
     `.minimumScaleFactor(0.85)` — tinted pill stays reserved for line
     identity per `docs/design.md`.
   - swap button: circular flat fill, `arrow.up.arrow.down`, route-colored,
     selection haptic, snappy animation. No navigation — drives the same
     `directionSelection` binding as the header menu.
   - `TimetableView` stays dumb: new props `origin: String?`,
     `destination: String?`, `onSwapDirection: (() -> Void)?`; RouteSheet
     supplies them (schedule in/out names, fallback directionStops
     first/last) and hides swap when `otherDirection == nil` or live bus.

Rejected: width-based `.truncationMode(.tail)` in the nav bar (reopens iOS 26
principal-view bugs); one-line "from X to Y" sentence (constant truncation);
tinted station pills (dilutes chip = line-identity semantic).

## Steps

1. `String+Truncation.swift`: swap `middleTruncated` → `truncated(to:)`;
   RouteSheet limit 16 → 15, tail; a11y label with full headsign.
2. New `DirectionSwapHeader` component (from/to pills + swap button).
3. Wire into `TimetableView` + `RouteSheet`; handle hidden-swap cases.
4. `mise run ios:build` to verify; Mihai tests on simulator/device himself.

## Edge cases / risks

- 15 chars may still overlap for 4-char lines — if so, next lever is a
  short-name-dependent limit (16 for 1–2 chars, 13 for 3–4), not <13 flat.
- Routes with a single direction / live-bus sheets: hide swap button.
- Missing schedule in/out names → fall back to directionStops; both missing →
  hide the whole from/to block.
- Day tab selection must survive a direction flip.

## Testing

- `mise run ios:build` must pass; user runs the app himself (no simulator
  launch — see memory).
- Visual: 4-char line + long headsign in header; from/to block light+dark;
  swap flips content with crossfade and re-highlights polyline from map entry.

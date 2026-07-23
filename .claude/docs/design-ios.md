# Busu design — iOS

iOS-specific half of the design contract. Read `docs/design.md` (repo root)
first for the brand: palette, type voice, spacing/radii/motion rules. This doc
covers the SwiftUI/UIKit idioms and the component catalog. Token sources:
`apps/ios/Sources/Extensions/DesignSystem.swift` (`DS.Space` / `DS.Radii` /
`DS.Motion`), `TransitPalette.swift`, `Views/Card.swift`.

## Typography

- `.fontDesign(.rounded)` is set app-wide in `BusuApp`; `.fontDesign(.default)`
  is a deliberate, flagged exception.
- Navigation-bar titles: UIKit draws them, so `BusuApp.configureNavigationBarFont()`
  sets a global `UINavigationBarAppearance` with rounded large (34/bold) +
  inline (17/semibold) titles.
- Times use `.monospacedDigit()`. Recurring roles: section header `.headline`;
  secondary `.subheadline`/`.caption` + `.foregroundStyle(.secondary)`;
  line numbers `.system(size:_, weight: .bold, design: .rounded)`.

## Colour & surfaces

- Mode purples via `Color.forRouteType(_:)` / `UIColor.forRouteType(_:)` (the
  latter for MapKit). Both are dynamic per trait — never branch on
  `colorScheme` in view bodies for theme colours; use dynamic `UIColor`
  closures (see `cardInterior`, `cardBorder`, `forRouteType`).
- `Color.cardInterior` — content surface (`.secondarySystemGroupedBackground`).
- `Color.cardBorder` — a notch darker than the interior; shows through the
  bevel frame as a soft border.
- System colours in use: `.systemGroupedBackground` (screen),
  `.systemGray6` (pills/chips), `.systemGray4` (inactive dots), `.yellow`
  (favourite star), `.white` (text on coloured badges).
- `litCard(cornerRadius:shadow:)` — the lit-edge rim (white top → clear →
  black bottom; dark 0.18/0.04, light 0.5/0.08; shadow radius 5, y 2,
  black 0.15). For cards/surfaces only — never on buttons.

## Motion & feedback

- `DS.Motion.snappy` for transitions; live numbers get
  `.contentTransition(.numericText(value:))` + `.animation(DS.Motion.snappy, value:)`.
- Haptics: `.sensoryFeedback(.selection, …)` on taps / query changes;
  `.sensoryFeedback(.impact, …)` on close / confirm.

## Component catalog

| Component | File | Use for |
|---|---|---|
| `Card` / `.card()` | `Views/Card.swift` | Bevel container for grouped content. **WIP — not finalised.** |
| Route badge | `Views/RouteSheet.swift` (`header`) | Big line number, white on mode colour, `Radii.badge`. |
| `LineBadge` | `Views/SearchView.swift` (private today) | Tappable line chip in grids/rows. **To be promoted to shared.** |
| `InfoPill` | `Views/RouteSheet.swift` | icon + value + caption pill (`systemGray6`, `Radii.pill`). |
| `StopRow` + rail | `Views/RouteSheet.swift` | Stop timeline with dots + connector in route colour. |
| `DialPad` / `DialKey` | `Views/DialPad.swift` | Phone-style line keypad. |
| Schedule timeline | `Views/ScheduleSection.swift` | 2-column terminal timetable, paged by day, dims past. |
| Empty states | everywhere | `ContentUnavailableView` — never an endless spinner. |

## Open / WIP

- Bevel `Card` redesign (current treatment is provisional).
- Unify route badge (`14`) vs `LineBadge` (`13`) radius on promotion.
- Dark-theme badge text contrast (see caveat in `docs/design.md`).

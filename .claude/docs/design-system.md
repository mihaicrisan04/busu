# Busu design system

The app's visual language in one place, so new UI is consistent with what
exists. Values live in code as the source of truth — this doc explains the
intent and points to them. Tokens: `apps/ios/Sources/Extensions/DesignSystem.swift`
(`DS.Space` / `DS.Radii` / `DS.Motion`). Colours: `TransitPalette.swift` and
`Card.swift`.

> **North-star inspiration: the Transit app** (transitapp.com). We're
> deliberately borrowing its feel — bold rounded type, big colour-coded line
> badges, countdown-first departures, minimal chrome, content-forward. The user
> is collecting concrete references (screens, colours, type, spacing) to fold in;
> until then this doc captures our current idiom and the direction. Treat
> anything below marked _(align to Transit)_ as provisional.

## Principles

- **Native & minimal** — Apple APIs first, no heavy custom chrome.
- **Purple is the identity** — Cluj's colour; every line renders in a shade of
  purple, mode encoded by shade (overriding the feed's per-route colours).
- **Rounded & friendly** — the rounded system font is the default voice.
- **Content-forward** — timetables, lines, and the map are the UI; chrome recedes.

## Typography

- **Rounded-first.** `.fontDesign(.rounded)` is set app-wide in `BusuApp`; prefer
  it everywhere it reads well, **including bold weights** — reach for bold rounded
  freely for emphasis (badges, numbers, headers). _(User preference; exact
  weights/sizes to be tuned visually.)_
- `.fontDesign(.default)` is an **opt-out exception**, not a habit — only for
  dense secondary captions or long names where rounded gets noisy. Flag each use
  as deliberate.
- **Times use `.monospacedDigit()`** so departure columns align.
- **Navigation-bar titles are rounded too** — UIKit draws them, so the app-wide
  `.fontDesign(.rounded)` doesn't reach them; `BusuApp.configureNavigationBarFont()`
  sets a global `UINavigationBarAppearance` with rounded large + inline titles.
- Recurring roles: section header `.headline`; secondary text `.subheadline`/
  `.caption` + `.foregroundStyle(.secondary)`; line/route numbers
  `.system(size:_, weight: .bold, design: .rounded)`.

## Colour

### Mode purples — theme-aware (`TransitPalette`)
Shade encodes mode; the set flips by theme so it stays readable. Tram is the
strongest shade, bus the softest, in both themes. Hexes are tunable starting
points — change them only in `TransitPalette.swift`.

| Mode (routeType) | Light (darker) | Dark (lighter) |
|---|---|---|
| Tram (0) | `#4B2E83` | `#A78BEA` |
| Trolleybus (11) | `#6D44B8` | `#BCA6F0` |
| Bus (3 / default) | `#9173D6` | `#D0C2F7` |

Use via `Color.forRouteType(_:)` / `UIColor.forRouteType(_:)` (the latter for
MapKit overlays). Both resolve dynamically per trait, so light/dark just works.

> **Contrast caveat:** white-on-colour badges (route badge, `LineBadge`) lose
> contrast against the *light* dark-theme purples. Acceptable for accents
> (map dots/lines, rails); revisit badge text colour if it reads poorly.

### Surfaces (`Card.swift`)
- `Color.cardInterior` — content surface: white (light) / ~`#1C1C1E` (dark).
- `Color.cardBorder` — a notch darker than the interior in both themes; shows
  through the bevel frame as a soft border.

### System colours in use
`Color(.systemGroupedBackground)` (screen background), `Color(.systemGray6)`
(pills / inset chips), `Color(.systemGray4)` (inactive dots), `.yellow`
(favourite star), `.white` (text on coloured badges).

## Spacing & radii

Named in `DS.Space` / `DS.Radii` — reference these, don't hardcode.

- **Space:** `xs 4`, `s 8`, `m 12`, `card 14`, `l 16`, `xl 24`.
- **Radii:** `pill 8`, `badge 14`, `card 17`, `cardFrame 21`.

## Motion & feedback

- Animations: **`.snappy`** (`DS.Motion.snappy`) — keep transitions consistent.
- **Changing numbers roll, never blink**: any live numeric text (countdowns,
  ETAs, schedule minutes) gets `.contentTransition(.numericText(value:))` +
  `.animation(DS.Motion.snappy, value:)` so digits roll to the new value.
  (User preference — "the nicest transition ever".)
- **No looping/decorative animation** (`repeatForever` drift, pulse, sonar) —
  animate entrances and state changes only. **No colored glow shadows** and no
  gradients on buttons: controls are flat solid palette fills.
- Haptics: `.sensoryFeedback(.selection, …)` on taps / query changes;
  `.sensoryFeedback(.impact, …)` on close / confirm.
- Spotlight emphasis: a coloured `.shadow(radius: 12)` glow on the selected item.

## Component catalog

| Component | File | Use for |
|---|---|---|
| `Card` / `.card()` | `Views/Card.swift` | Bevel container for grouped content. **WIP — not finalised.** |
| Route badge | `Views/RouteSheet.swift` (`header`) | Big line number, white on mode colour, `Radii.badge`. |
| `LineBadge` | `Views/SearchView.swift` (private today) | Tappable line chip in grids/rows. **To be promoted to a shared component** (schedules tab). |
| `InfoPill` | `Views/RouteSheet.swift` | icon + value + caption pill (`systemGray6`, `Radii.pill`). |
| `StopRow` + rail | `Views/RouteSheet.swift` | Stop timeline with dots + connector in route colour. |
| `DialPad` / `DialKey` | `Views/DialPad.swift` | Phone-style line keypad. |
| Schedule timeline | `Views/ScheduleSection.swift` | 2-column terminal timetable, paged by day, dims past, spotlights selection. |
| Empty states | everywhere | `ContentUnavailableView` — never an endless spinner. |

## Light / dark rules

- Colours that differ by theme are **dynamic `UIColor` closures** (see
  `cardInterior`/`cardBorder`, `forRouteType`) — never branch on
  `colorScheme` in view bodies for these.
- Test every new surface in **both** modes before calling it done.

## Do / don't

- **Do** reference `DS.*` tokens, `forRouteType`, and the catalog components.
- **Do** default to rounded; use bold rounded for emphasis.
- **Don't** introduce new radii/spacing values without adding a token.
- **Don't** hardcode per-route feed colours — always go through `forRouteType`.
- **Don't** over-abstract: only tokenise values that repeat; keep `DS` flat.

## Open / WIP

- **Align to Transit** — fold in the reference material once collected
  (palette accents, type scale, departure-board styling, nearby-first layout).
- Bevel `Card` redesign (current treatment is provisional).
- Unify the route badge (`14`) vs `LineBadge` (`13`) radius on promotion.
- Dark-theme badge text contrast (see caveat above).
- Token naming + whether to migrate all callers vs. adopt-going-forward.

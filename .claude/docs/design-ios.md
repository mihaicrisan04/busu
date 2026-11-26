# Busu design — iOS

iOS-specific half of the design contract. Read `docs/design.md` (repo root)
first for the brand: palette, type voice, spacing/radii/motion rules. This doc
covers the SwiftUI/UIKit idioms and the component catalog. Token sources:
`apps/ios/Sources/Extensions/DesignSystem.swift` (`DS.Space` / `DS.Radii` /
`DS.Motion`), `TransitPalette.swift`, `Views/Card.swift`.

## App identity

The selected icon is the original **bu / su** outlined wordmark. Native Icon
Composer documents live in `Sources/Resources/AppIcons/`: Release selects
`AppIcon` (purple), Debug selects `AppIconDev` (teal). XcodeGen discovers the
packages as resources; keep the generated project out of source control.
Legacy default/dark/tinted catalog images support the app's older iOS target.
`BusuIcon.imageset` supplies production light/dark identity imagery in-app.

The icons people can switch to (Settings → Appearance → App icon, BUSU-60) are
listed once in `Models/AppIcon.swift`: name, icon set, in-app preview and who
can wear it (everyone, Busu+, Lifetime). Each alternate is an
`AppIcon<Name>.icon` package plus a legacy `AppIcon<Name>.appiconset`, named in
`ASSETCATALOG_COMPILER_ALTERNATE_APPICON_NAMES` in `project.yml`; its preview
is a `PlusIcon<Name>` image set. New art is an asset swap; a new icon is one
more entry in `AppIcon.all` and `project.yml` (`AppIconTests` checks both).

Follow `assets/brand-kit/icon-exploration-2026-10/final/busu-block/ICON-COMPOSER.md`
for editing and regeneration. Geometry stays in the separate outlined SVG
rows; masks and native materials belong to Composer. Palette and Android/web
identity rules are in the canonical `docs/design.md`.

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

- Line purples via `Color.forLine(routeType:shortName:)` /
  `UIColor.forLine(...)` (the latter for MapKit); `TransitShade.forLine` picks
  the shade (night deep, tram mid, bus + trolleybus soft). The brand accent is
  `Color.brandAccent`, the primary-button fill `Color.brandDeep`. All are
  dynamic per trait — never branch on `colorScheme` in view bodies for theme
  colours; use dynamic `UIColor` closures (see `cardInterior`, `cardBorder`,
  `transitShade`).
- `Color.cardInterior` — content surface (`.secondarySystemGroupedBackground`).
- `Color.cardBorder` — a notch darker than the interior; shows through the
  bevel frame as a soft border.
- System colours in use: `.systemGroupedBackground` (screen),
  `.systemGray6` (pills/chips), `.systemGray4` (inactive dots),
  `.systemFill` (pressed dial key),
  `.yellow` (favourite star), `.white` (text on coloured badges).
- `Color.onBrandFill` — glyphs and text on a filled brand shade: white in
  light, the tone's ink (`TransitPalette.inkHex`) in dark, where white loses
  contrast on the light purples.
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
| `LineNumber` / `LineChip` / `LineCard` | `Views/LineComponents.swift` | The line identity family: bold coloured number (nav bars, rows), small inline chip (subtitles, connections), tappable card (search grid). |
| `BusStrip` | `Views/Components/BusStrip.swift` | A station's next buses on one line, "25 1m  24B 5m": `[StationLine]` in the model's order (starred first), each place stays put and its number and time roll when the order changes, trailing pairs drop when the width runs out; loading/offline/empty keep its height. Schedules station rows, station search. |
| `SheetHeader` actions | `Views/Components/SheetHeader.swift`, `FavoriteStar.swift` | Top-right of the map sheets' pinned header, in one `GlassRow` at `HeaderGlassButton.glassSize`: round glass `HeaderGlassButton` (close, back), the station's `FavoriteStarButton` (the line sheet's star: grey `.sheetActionCircle()`, outline in the sheet's colour, yellow when starred), and the `HeaderLiveActivityButton` capsule (Lock Screen glyph + "Live": glass while off, flat brand fill with `onBrandFill` content while on). The capsule keeps its label only while the title fits at full size beside it (`sheetHeaderHasRoom`), else it's the glyph alone. Hidden while Live Activities are off. |
| `Card` / `.card()` | `Views/Card.swift` | Bevel container for grouped content. **WIP — not finalised.** |
| `litCard` surface | `Extensions/DesignSystem.swift` | Section surfaces in sheets (see Colour & surfaces above). |
| `BuyTicketsSection` | `Views/Components/BuyTicketsSection.swift` | Hero ticket shortcuts atop the route sheet (SMS 7479 + 24pay tiles, brand-coloured borders). |
| `StopsSection` + timeline | `Views/Components/StopsSection.swift`, `Views/StopsView.swift` | Transit-style stops rail (thick coloured rail, white dots, connecting-route chips). |
| `TimetableView` | `Views/TimetableView.swift` | The route sheet's timetable: title row with the line's tinted circle actions (swap, favourite), the departure wheel, then the day-tabbed hour/minutes grid for the selected direction; full day, past dimmed, next highlighted. |
| `DepartureWheel` | `Views/Components/DepartureWheel.swift` | Today's departures as snapping wheels, one per direction, each between the terminal it leaves from and the one it ends at, resting on its next departure. Tapping a wheel selects its direction. |
| `LeadInSubtitle` | `Views/Components/LeadInSubtitle.swift` | Section lead-ins with an inline chip, e.g. "Buy a ticket for [chip]". |
| `DialPad` / `DialKey` | `Views/DialPad.swift` | Phone-style line keypad: bare 26pt glyphs on the page in 52pt cells, a `systemFill` tile only while pressed, function glyphs secondary. |
| `StatusView` | `Views/Components/StatusView.swift` | Every empty/error state: stamped tone-on-tone illustration (`StatusIllustration` slots: `status-<set>-<slot>` asset, SF Symbol fallback) + title, message, action; `.compact` for in-list hints. Each state has a constructor (`.offline`, `.asleep`, `.noArrivals`, `.noMatch`, `.noFavorites`, `.noTimetable`, `.noDepartures`, `.dayOff`) — use it, never inline the copy. |
| `WhatsNewSheet` | `Views/WhatsNew/WhatsNewSheet.swift` | The once-per-update sheet (BUSU-25): `WhatsNewHero` (the registry: a release's `highlights.hero` id or the tuned `StampHero`, version as live text), stamped rows (`WhatsNewItemIcon`), `PrimaryButtonStyle` Continue + changelog link. `WhatsNewStore` decides when (after an update, once the map settles), content comes from the bundled `whats-new.json`. Look and timing live in `WhatsNewTuning`; Debug tunes them live (Settings → Developer → What's New, or the sheet's slider button). Android twin: `feature/whatsnew/` (sheet, `StampHero`, `WhatsNewStore`). |
| `Stamp` | `Views/Components/StatusView.swift` | The stamp treatment for any glyph (template image, text, shape) in a `StampTone` (neutral, purple). `StampedIllustration` is it for the status art. Depth is one 0.75pt hairline at every size (28pt hints to the What's New hero), never scaled with the glyph: a deeper stamp reads as embossed plastic, not metal. Android twin: `Stamp` and `StampTone` in `design/StatusView.kt`, the same 0.75dp. |
| `AppGateView` | `Views/AppGateView.swift` | The update-required and maintenance screens from `AppGate` (`status.json`, see `docs/app-status.md`): stamped `update`/`maintenance` illustration, title, why, one bottom `PrimaryButtonStyle` CTA. Lives in its own window above every sheet; never dismissable. Android twin: `feature/status/AppGateView.kt`. |
| `SkeletonBlock` / `SkeletonText` / `SkeletonRows` | `Views/Components/Skeleton.swift` | Every loading list: dedicated skeleton rows that copy the real row's geometry in flat `skeletonFill` blocks, deliberately fainter than the stamp (bars at cap height, widths from `Skeleton.width`), a one-time 35 ms staggered fade-in and a crossfade to content. Never redact real rows, never shimmer, never an endless spinner. Android twin: `design/Skeleton.kt`. |
| `MapStatusSlot` | `Views/Components/MapStatusSlot.swift` | The map's top-centre pill slot: `LiveStatusPillLabel` (`LiveStatusPill.swift`) for loading / buses asleep / offline from `TransitDataRepository.liveStatus()`, or the once-per-Friday `VinereaVerdePill` (`VinereaVerdeAnnouncement`) once the live status clears. Android twin: `feature/status/MapStatusSlot.kt`. |
| `StateGalleryView` (Debug) | `Views/Developer/StateGalleryView.swift` | Settings → Developer: every state on one page. New states get an entry; screen overrides go through `StateOverride` (`Models/StateOverride.swift`), never ad-hoc `#if DEBUG`. |

(`LineBadge`, `InfoPill`, `StopRow`, `ScheduleSection` are gone — replaced by the
rows above; don't resurrect them.)

## Open / WIP

- Bevel `Card` redesign (current treatment is provisional).
- Dark-theme badge text contrast (see caveat in `docs/design.md`).
- Token crumbs: `DialPad`/`SearchView` literals, `.dsTime`/`.dsSecondaryText`
  modifiers (BUSU-11).

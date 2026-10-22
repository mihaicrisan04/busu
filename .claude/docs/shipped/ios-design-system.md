# iOS design system — tokens + reference doc

> **Status:** superseded by `shared-design-system.md` (canonical doc now repo-root `docs/design.md`; tokens live in `Extensions/DesignSystem.swift`). Leftover crumbs (DialPad/SearchView token migration, `.dsTime`/`.dsSecondaryText` modifiers) noted in `plans/backlog/ds-token-crumbs.md` · **Updated:** 2026-07-30

## User direction (2026-06-14, locked while implementing)

- **Font: lean on the rounded Apple system font as much as possible, including
  bolded weights.** Treat rounded as the default everywhere it reads well; the
  `.fontDesign(.default)` opt-outs should be the exception, not a habit. The user
  wants to fine-tune exact weights/sizes visually later — document the *intent*
  (rounded-first, comfortable with bold) and keep weights easy to change.
- **Bevel `Card` is not polished yet** — document it as the current container
  pattern but mark it WIP / subject to redesign; don't enshrine its exact
  inset/radius/colour values as canonical.
- **Mode colours must be theme-aware** (the main palette change this session):
  - **Light theme:** 3 *darker* purple shades for tram / trolleybus / bus.
  - **Dark theme:** 3 *lighter* purple shades for the same, so they stay readable
    on the dark background.
  - Document both sets in `design-system.md`. Exact hexes are tunable (user will
    verify in a visual editor) — structure them as named constants so a tweak is
    one line. Note the white-text-on-badge contrast trade-off on dark.
- **North-star inspiration: the Transit app** (transitapp.com). The user wants to
  borrow Transit's design language (bold rounded type, big colour-coded line
  badges, countdown-first departures, minimal chrome). The user will collect
  concrete references (screens/colours/type/spacing) and hand them over **after
  this initial pass** — so this pass is the foundation; a follow-up aligns the
  tokens + components to Transit once the reference material lands. Captured in
  `design-system.md` ("align to Transit" markers).

## Goal

Establish one source of truth for the app's visual language so any new UI is
consistent with what already exists, without re-deriving spacing/colour/type by
eye each time. Two deliverables:

1. **`DesignSystem.swift`** — a small, flat tokens layer (spacing, radii,
   palette, motion, a few type styles) that new and migrated views reference
   instead of magic numbers.
2. **`.claude/docs/design-system.md`** — the human reference: principles, the
   token tables, a component catalog with file pointers, light/dark + motion +
   haptics rules.

Decision locked (2026-06-14): **doc + extract tokens in code** (not docs-only).
Tokens in code are the source of truth for values; the md documents and points
to them rather than duplicating raw numbers in prose.

Ticket: BUS-? (create under Linear team `BUS` before implementing).

## Implementation status — INITIAL PASS DONE (2026-06-14, branch `mihai/ios-tab-navigation`)

Built and **builds clean** (`mise run ios:build`). Verified compile-only; user
runs the simulator to eyeball light/dark.

- **Theme-aware palette** — `Extensions/TransitPalette.swift`: `lightHex` (darker
  purples) + `darkHex` (lighter purples) per mode; `Color/UIColor.forRouteType`
  now resolve dynamically per trait (same pattern as `cardInterior`/`cardBorder`).
  Propagates everywhere `forRouteType` is used (map dots/lines, badges, favourites,
  schedule) with no caller changes. Hexes are starting points, tunable in one file.
- **Tokens** — `Extensions/DesignSystem.swift`: `DS.Space`, `DS.Radii`,
  `DS.Motion`. Flat, only repeated values.
- **`Card` migrated** to `DS.Space`/`DS.Radii` (zero visual change) + marked WIP.
- **Doc** — `.claude/docs/design-system.md` (principles, palette tables, tokens,
  component catalog, light/dark + motion/haptics, do/don't, "align to Transit"
  markers). CLAUDE.md reference-docs line points to it.

**Remaining (next passes):**
- Promote `LineBadge` (+ `InfoPill` if reused) out of `SearchView` to shared
  components (unblocks `ios-schedules-tab.md`).
- Migrate remaining high-traffic views to tokens (`RouteSheet`, `ScheduleSection`,
  `DialPad`, `SearchView`) — mechanical, verify no visual diff.
- Add type-role modifiers (`.dsSectionHeader`, `.dsTime`, secondary-text) once the
  rounded-first weights are tuned visually.
- **Align to Transit** once the user provides reference material.

## Why now

The app already has a coherent, de-facto design language (purple identity, bevel
cards, rounded type) but the values are scattered as literals across views. The
upcoming **schedules tab** (`ios-schedules-tab.md`) and later web/admin surfaces
will multiply the inconsistency risk. Capturing it once keeps it cheap.

**Sequence this before / alongside `ios-schedules-tab.md`** so that new schedules
UI consumes tokens and the shared `LineBadge` from day one.

## Context — the existing de-facto system (what we're codifying)

All paths under `apps/ios/Sources/`.

### Palette
- `Extensions/TransitPalette.swift` — every mode renders in a **purple shade**
  (Cluj's colour), overriding feed colours: tram `#4B2E83`, trolleybus
  `#6D44B8`, bus `#9173D6`. Exposed as `Color.forRouteType(_:)` /
  `UIColor.forRouteType(_:)`.
- `Extensions/Color+Hex.swift` — `Color(hex:)`.
- `Views/Card.swift` defines two surface colours: **`Color.cardInterior`**
  (white / ~#1C1C1E dark) and **`Color.cardBorder`** (a notch darker than the
  interior, both modes). Both are dynamic `UIColor` trait closures.
- Ad-hoc system colours in use: `Color(.systemGroupedBackground)` (screen bg),
  `Color(.systemGray6)` (pills/inset chips), `Color(.systemGray4)` (inactive
  dots), `.yellow` (favourite star), `.white` on coloured badges.

### Containers
- `Views/Card.swift` — **bevel/nested panel**: content inset (padding 14, radius
  17) inside a slightly darker frame (extra 4pt padding, radius 21) that reads as
  a soft border; optional opt-in shadow (default off). `Card { … }` or
  `.card(padding:shadow:)`.
- Screen background is `Color(.systemGroupedBackground)` (route sheet, search).

### Type
- App-wide **`.fontDesign(.rounded)`** set once in `BusuApp`. Bodies that should
  *not* be rounded (long names, secondary captions, numeric detail rows) opt back
  with **`.fontDesign(.default)`**.
- Recurring roles: section header `.headline`; secondary `.subheadline`/`.caption`
  + `.foregroundStyle(.secondary)` + `.fontDesign(.default)`; **times use
  `.monospacedDigit()`**; route/line numbers `.system(size:_, weight: .bold,
  design: .rounded)` (20 in `RouteSheet` badge, 18 in search `LineBadge`); the
  search query is `size 24 .semibold .rounded`.

### Components in the wild (catalog seeds)
- **Route badge** — rounded-rect, white-on-mode-colour (`RouteSheet.header`,
  radius 14, 56×56).
- **`LineBadge`** — search line chip (currently **private** in `SearchView`,
  radius 13, 64×52). → promote to shared (used by schedules tab too).
- **`InfoPill`** — icon + value + caption pill (`RouteSheet`, systemGray6,
  radius 8).
- **`StopRow`** + timeline rail (dots + connecting line in route colour).
- **`DialPad` / `DialKey`** — keypad (radius 14, 54 tall).
- **Schedule timeline** cells/nodes + **day-tab header** with capsule page dots
  (`ScheduleSection`).
- **Empty states** — `ContentUnavailableView` everywhere (search, schedules
  placeholder).

### Motion + feedback
- Animations: **`.snappy`** throughout.
- Haptics: **`.sensoryFeedback(.selection, …)`** on taps/query changes,
  **`.impact`** on close/confirm.
- Spotlight glow: coloured `.shadow(color: …opacity(0.85), radius: 12)`.

### Radii / spacing literals seen (to fold into tokens)
- Radii: 8 (pills), 13 (LineBadge), 14 (badge, dial key, info pill ⇒ 8), 17
  (card interior), 21 (card frame).
- Spacing: 4 / 6 / 8 / 10 / 12 / 14 / 16 / 24 recur as paddings + stack spacing.

### Appearance
- `Models/AppAppearance.swift` + `@AppStorage("appearance")` →
  `.preferredColorScheme` in `BusuApp`; light/dark handled via the dynamic
  `cardInterior` / `cardBorder` `UIColor` closures.

## Approach

Add a **flat, minimal** tokens file — only values that actually repeat — then
document it. Resist building a theme framework; the repo rule is "no unnecessary
abstractions." Keep existing public APIs working (`Color.forRouteType`,
`.card()`), fold the scattered colour/surface definitions behind the tokens
namespace, and migrate high-traffic views mechanically.

### `DesignSystem.swift` shape (sketch — finalize names in step 2)
```swift
enum DS {
    enum Space  { static let xs: CGFloat = 4; static let s = 8; static let m = 12
                  static let card: CGFloat = 14; static let section: CGFloat = 16; static let lg: CGFloat = 24 }
    enum Radii  { static let pill: CGFloat = 8; static let badge: CGFloat = 14
                  static let card: CGFloat = 17; static let cardFrame: CGFloat = 21 }
    enum Motion { static let snappy = Animation.snappy }
}
// Palette: keep TransitPalette + Color.cardInterior/cardBorder as the colour
// source; surface them under DS or leave in place and just document. (decide step 2)
```
Plus a few `ViewModifier`/`View` helpers for the repeated type roles
(`.dsSectionHeader`, `.dsSecondaryText` = subheadline + .secondary +
fontDesign(.default), `.dsTime` = monospacedDigit) so the rules live in one place.

## Implementation steps (commit-sized)

1. **Audit + token tables** (no code change) — finalize the exact value→token
   map from the literals catalogued above; settle the naming scheme (open
   question below).
2. **`DesignSystem.swift`** — add `Space`, `Radii`, `Motion`, the type-role
   modifiers; decide whether palette/surface colours move under the namespace or
   stay where they are (lean: leave `forRouteType` + card colours, just reference
   them from the doc). Don't break `.card()` / `Color.forRouteType`.
3. **`.claude/docs/design-system.md`** — write the reference: principles, token
   tables (point to the enum, don't re-list raw numbers in prose), component
   catalog with file pointers + "use when", light/dark rules, motion + haptics
   rules, a short do/don't. Add a one-line pointer in `CLAUDE.md` under reference
   docs.
4. **Promote shared components** — move `LineBadge` (and `InfoPill` if it gains a
   second caller) out of `SearchView` into a shared file; this directly unblocks
   `ios-schedules-tab.md`.
5. **Migrate high-traffic views** (mechanical, low-risk) — `Card`, `RouteSheet`,
   `ScheduleSection`, `SearchView`/`LineBadge`, `DialPad` consume the tokens.
   Keep each diff a pure literal→token swap; verify no visual change.

## Edge cases / risks

- **Over-abstraction** — only tokenize values that repeat ≥2×; keep enums flat,
  no nested theming, no protocol gymnastics.
- **Light/dark** — colour tokens that differ by mode must stay dynamic `UIColor`
  closures (as `cardInterior`/`cardBorder` already are).
- **Shipped-surface churn** — map + route sheet are shipped; migration must be
  visually identical. Spot-check before/after in both modes.
- **Scope creep to web** — landing/admin tokens are out of scope; iOS only now
  (note a future "share the palette" follow-up).

## Testing plan

- `mise run ios:build` clean.
- Visual pass **light + dark** across map, route sheet, search, settings (and
  schedules once that lands): confirm the token migration changes nothing.

## Open questions

- **Naming scheme**: semantic roles (`Space.card`) vs t-shirt scale (`Space.m`)
  vs raw numeric. Lean: semantic where a clear role exists, scale otherwise.
- **Where it lives**: new `Sources/DesignSystem/` group vs `Extensions/`.
- **Palette location**: fold `forRouteType` + card surfaces under `DS`, or leave
  in place and only document? (lean: leave; less churn.)
- **Migration breadth**: tokenize everything now vs adopt-going-forward + migrate
  high-traffic only. (lean: high-traffic now, mandatory for all new UI.)

## Links

- Consumed first by `ios-schedules-tab.md` (shared `LineBadge`, tokens).
- Existing reference docs it joins: `.claude/docs/stack-decisions.md`,
  `transit-data-model.md`.
- Style rule it encodes: CLAUDE.md "clean and concise, no unnecessary
  abstractions."

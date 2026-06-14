# iOS Transit-style visual redesign — main sheet, schedules, search

> **Status:** in-progress · **Updated:** 2026-06-14

## Goal

Make the app look and feel **premium, like the Transit app** (our north-star —
see [[design-inspiration-transit]] / `design-system.md`). Move away from the
current purple-filled badges + dense grids toward Transit's language: **colored
bold-rounded numbers**, **premium clickable cards** with a subtle lit edge, and
its **stops timeline**. Three surfaces:

1. **Main sheet** (`RouteSheet`, shown on map-tap *and* schedules-tap).
2. **Schedules page** (already close; polish to match).
3. **Search view** (replace the grid of badges with premium cards).

Branch: `mihai/transit-redesign` (off `develop`). Ticket: BUS-? (create in Linear).

## User direction (2026-06-14, with the Transit screenshot)

- **Numbers, not filled cards:** today the route identity is a purple card with
  the number inside (`RouteSheet.header` badge). Transit uses a **colored number**
  in large **bold rounded** type (like our schedules tab already does). Apply that
  everywhere — header, search, etc.
- **Premium clickable cards** instead of "a ton of grids" (current `SearchView`
  `LineBadge` grid reads as "ugly"). Want **larger card-like buttons you can tap**
  — perfect for bus routes.
- **The polish (key detail):** those Transit cards have a **very thin, very subtle
  lit border** — a highlight along the **top** edge (like light from above, with a
  soft fade) and a matching **bottom** edge that's lit from below **with a shadow**
  for depth. Thin and subtle = the premium feel.
- **Stops:** mimic Transit's stops design **exactly** — a thick rounded colored
  rail on the left with white dots per stop, **bold** stop names, time on the
  right, and a row of small line chips under each stop name; dividers between.
- Colored stat cards at the top of the detail (Transit's "14 / 34 / 59 minutes ·
  SCHEDULED") are filled with the route-colour gradient + the same lit edge; the
  selected one is brighter with a little pointer to the timeline.

## The "lit card" spec (foundation)

A reusable surface = fill + **thin inset stroke** with a vertical gradient (top
≈ white 0.35 → mid ≈ clear → bottom faint rim) + a **soft drop shadow** below.
Very subtle; values are tunable (user verifies visually). Two variants:
- **Colored** (route-colour gradient fill, lighter at top) — for stat cards.
- **Neutral surface** (`cardInterior`) — for content cards / search cards.

## Pieces / steps

1. **Design-system foundation** (`DesignSystem.swift` / `design-system.md`)
   - `View.litCard(cornerRadius:)` — the inset top-lit / bottom-rim stroke + drop
     shadow, applied over any filled background.
   - A colored-fill helper (route-colour gradient) for stat/number tiles.
   - `LineNumber` view — the colored bold-rounded number (the schedules-tab
     treatment, extracted/reused). Optionally a small `LineChip` pill for inline
     use (stops rows).
   - Document; mark the old bevel `Card` as superseded by the lit surface.
2. **Main sheet (`RouteSheet`) redesign**
   - **Header:** colored `LineNumber` (drop the purple filled badge) + long name +
     type + favourite/close. Bold rounded.
   - **Next-departures stat cards:** a row of lit colored cards showing the next
     scheduled departures ("N min · SCHEDULED") from `schedule` (Transit's
     14/34/59). Resolve which direction (selected/most relevant; may need a small
     toggle — see open questions).
   - **Stops timeline:** rebuild `StopRow` to Transit's look — thick rounded rail
     + white dots, bold stop name, time on the right, line chip(s) under the name,
     dividers. (Single-route context: chips show the current line; per-stop
     multi-line needs data we don't have — see gaps.)
   - Content cards (schedule, details) move to the lit neutral surface.
3. **Search view redesign**
   - Replace the `LineBadge` `LazyVGrid` with **premium clickable cards/rows**:
     colored `LineNumber` + long name, lit surface, full-width tappable. Keep the
     dial-pad. Favourites as the same cards.
4. **Schedules page polish**
   - Adopt the shared `LineNumber` + lit treatment so rows match; revisit the
     row colour-wash vs lit edge.
5. **Verify** — build + light/dark across all three surfaces; check the lit edge
   reads subtle (not heavy) in both themes.

## Data gaps / risks

- **Per-stop serving lines** (Transit shows every line at a stop) needs a
  stop→routes reverse lookup we don't have. For our single-route detail, stops all
  belong to the current line — show the current line chip (or omit) and note the
  multi-line version as a future data task.
- **Next-departures direction:** `RouteSheet` has no direction toggle yet; decide
  default (e.g. the tapped vehicle's direction, else terminal A) — open question.
- **Lit edge in light vs dark:** the highlight/shadow opacities differ per theme;
  tune both. Keep it thin — easy to overdo.
- **Don't regress** the map's bus-tap detail (RouteSheet is shared) — verify both
  entry points after each change.
- **Contrast:** colored numbers on the grouped background must stay legible in
  both themes (esp. the lighter dark-theme purples).

## Testing plan

- Simulator, light + dark: map bus-tap sheet, schedules-tap detail, search,
  schedules list. Lit edge subtle; numbers legible; stops match Transit; cards
  tappable; no regression on the map sheet.

## Open questions / follow-ups

- Direction handling for the stat cards / stops (toggle vs inferred).
- `schedulesSummary` backend query (instant load + sort-by-soonest + hide
  no-service) — pairs with this but separate; see `ios-schedules-tab.md`.
- Per-stop multi-line chips (needs stop→routes data).

## Links

- [[design-inspiration-transit]], `design-system.md`, `ios-design-system.md`
  (tokens + rounded font), `ios-schedules-tab.md` (the list this polishes).

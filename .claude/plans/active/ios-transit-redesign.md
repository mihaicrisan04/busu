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

## Sheet redesign — locked decisions (2026-06-14)

The detail sheet (`RouteSheet`, **shared** by map bus-tap and schedules-tap):

1. **Drop the current header** (big number + long name + type) — useless. Lead with
   a **compact header** (colored `LineNumber` + → destination headsign + favourite
   + close) then the hero content.
2. **Hero = next-departure cards** at the very top: next ~3 scheduled departures
   for the current direction as **lit colored cards** ("14 min · SCHEDULED"), first
   highlighted. From the CTP `schedule` (current service day).
3. **Direction:**
   - From a **specific bus** → use the bus's direction (`activeTrip` from its
     `tripId`). No toggle needed by default.
   - From **search** (route only, no bus) → show a **flip-direction button**
     (toggles `tripId` "{routeId}_0" ↔ "_1"; host VM re-fetches that trip's stops).
4. **Stops:**
   - **Specific bus** → show **only remaining stops** (from the bus's nearest stop
     onward) with **ETA per stop** (`arrivalTime` offset from the nearest stop, in
     min). Passed stops hidden by default.
   - **Whole route** (search) → show **all stops** (generic), with scheduled times.
   - **Stops design mimics Transit**: thick rounded colored rail + white dots, bold
     stop name, time/ETA on the right, a line chip (+ bus glyph) under the name,
     dividers. (Single-line context → the chip is the current line; multi-line per
     stop needs stop→routes data we don't have.)
5. **Remove the final Details card** — useless.
6. **Use the lit card** (`litCard`) for section surfaces, not the old bevel `Card`.
7. **Timetable: rebuild from scratch.** The current `ScheduleSection` (2-column
   terminal timeline, paged days) is wrong for the Transit look — replace with a
   clean day-tabbed, hour-grouped premium timetable for the current direction
   (next departure highlighted, past dimmed). Keep timetables — they matter.

ETAs use `stopTimes.arrivalTime` (HH:MM:SS) joined per trip — already in
`PlainStopWithTime.arrivalTime`. Direction→schedule-column mapping is fuzzy
(CTP terminal names vs Tranzy stops): use `directionId` heuristic (0→in, 1→out),
fall back to the non-empty column; refine later.

### Staged implementation
- **Stage 1 (DONE, builds clean):** `RouteSheet` rewritten — compact header
  (colored number + → headsign + favourite/close), hero next-departure lit cards
  (`SCHEDULED`), Transit stops timeline (`StopTimelineRow`: rail + white dot + bold
  name + bus/line chip + ETA), remaining+ETA for a live bus / all stops + clock for
  a route, details card removed, sections on `litCard`. Direction = `activeTrip`
  (no flip yet). `LineChip` added. Old `InfoPill`/`StopRow`/vehicle pills removed
  (`FlowLayout.swift` now unused).
- **Stage 1.5 (DONE):** the floating fog header was reworked into a **native
  `NavigationStack` + toolbar** (number leading · direction inline title w/
  `arrow.forward` · favourite + glassy X trailing) — stops fighting iOS, fixes the
  status-bar breakage on the full-screen cover, matches the search page. Also:
  stops rail made continuous (fixed-height rows, no padding gaps); map sheet small
  detent 150 → 220 so the hero cards show by default.
- **Stage 2 (DONE, builds clean):** flip-direction button (`directionToggle`, shown
  only when no specific bus + the line has 2 directions) → `onFlipDirection`
  re-fetches the opposite trip's bundle/stops in `MapViewModel.flipDirection()`
  (threaded a `tripIdOverride` through `loadDetails`) and
  `LineDetailViewModel.flip(...)`.
- **Stage 3 (DONE, builds clean):** `TimetableView` rebuilt from scratch —
  day tabs (Mon–Fri/Sat/Sun) over an hour-grouped grid (hour + wrapping minutes via
  `FlowLayout`), **not internally scrollable** (grows the page); today's tab trims
  to last-passed + upcoming and highlights the next departure; past dimmed. Old
  `ScheduleSection.swift` deleted. Also fixed card contrast: `cardInterior` now uses
  `secondarySystemGroupedBackground` (elevation-aware) so cards never blend into the
  sheet background.

## Next round — stops v2 + timetable v2 (2026-06-14, NOT STARTED)

Header + sheet structure are good (passes 1–3 committed). The user is **not happy
with the stops or the timetable** — both should be **bolder** with a **more
interesting layout** (not "two cards stacked"). Continue on branch
`mihai/transit-redesign`.

### Stops v2 — Transit-style rail + connecting routes
- **Large bold rail** like the Transit app (thicker rounded colored rail + white
  nodes), bolder than the current thin rail.
- **Under each stop**, small card-like buttons (chips) for the **other routes that
  pass through that stop** (route short names, tappable). Clean + helpful — riders
  see their connections at each stop.
- **DATA DEPENDENCY (blocker):** needs a **stop → routes** reverse lookup we don't
  have client-side. Backend has it via `stopTimes → trips → routes`. Options:
  - enrich `routeBundle` so each `PlainStopWithTime` carries its serving route
    short-names (+ `routeType` for the chip colour via `forRouteType`), or
  - a dedicated `stopRoutes(stopId)` query.
  - Either is **backend work** — scope it first when starting this.
- Keep current behaviour: remaining-only + ETA for a live bus, all stops for a
  plain route.

### Timetable v2 — bold table that pops
- The current `TimetableView` (day tabs + hour-grouped minute grid) reads flat.
  Want a **bold, premium table, on-theme with Transit, that pops**.
- Layout is **open** — reason it through with the user before building. Candidate
  ideas: big bold hour rows with colored time chips; a stronger day selector; the
  next departure as a hero; sharper past/future contrast.

### Keep
- The lit-card surface + colored `LineNumber` / `LineChip` design language.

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

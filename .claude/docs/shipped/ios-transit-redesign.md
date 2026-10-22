# iOS Transit-style visual redesign — main sheet, schedules, search

> **Status:** shipped — stages 1–3, round 5, and the 2026-07-30 polish are all in
> code. Final open items closed with the user (2026-07-30): hero departure cards
> **kept as-is** (they grew on him), timetable v2 **satisfied** by the polish pass
> (header row, full day, centered cells), schedules rows **keep the flat colour
> wash** (no lit-edge). Carried-over follow-ups live in `plans/backlog/`
> (`backend-schedules-summary.md`, `ds-token-crumbs.md`) · **Updated:** 2026-07-30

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
  `FlowLayout`), **not internally scrollable** (grows the page); today's tab
  highlights the next departure; past dimmed. (~~trims to last-passed + upcoming~~
  — superseded 2026-07-30: full day always shown, see the update at the end.) Old
  `ScheduleSection.swift` deleted. Also fixed card contrast: `cardInterior` now uses
  `secondarySystemGroupedBackground` (elevation-aware) so cards never blend into the
  sheet background.

## Next round — stops v2 + timetable v2 (2026-06-14)

> **Update 2026-06-15:** stops-v2 connecting-routes shipped (`StopsTimeline` +
> `ConnectingRouteChip` + `fetchStopRoutes`, with a bold rail). The timetable-v2
> work plus four new user asks (direction control, source-aware layout, component
> split, lead-in subtitles) are specced + decided in **Round 5** below — build
> from there.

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

## Round 5 — direction control, source-aware layout, component split, lead-in subtitles (2026-06-15, decisions LOCKED)

Continues on `mihai/transit-redesign`. From a user review of the built sheet. Five
changes; **full component extraction** (decided) so they land cleanly and `③` is a
reorder, not a rewrite. Plan-then-implement: this is specced, not yet built.

### Decisions locked (2026-06-15)
- **Direction control = the title IS the picker** (revised mid-build from a swap
  button — user's call). Removed `directionToggle` slab + `glassToggle`. The nav-bar
  `principal` "→ destination" headsign becomes a `Menu` whose label is that headsign
  (+ a `chevron.down` when interactive); inside, a `Picker` bound to
  `directionSelection` lists both directions by headsign with the current one
  ticked. Picking the other flips `currentDirection` + `onDirectionChange` → the
  `.id(displayDirection)` content crossfades to that direction's data. Shown only
  for a route view with two directions (`!isLiveBus && otherDirection != nil`);
  a live bus keeps a static title. Renders as the native glass menu on iOS 26.
- **Source-aware ordering.** New `enum RoutePresentation { case map, schedules }`
  passed into `RouteSheet`; `MapScreen` → `.map`, `LineDetailView` → `.schedules`.
  - `.map` (live bus): **unchanged** — stops (remaining + ETA) → timetable.
  - `.schedules` (route): **timetable above stops.** Order: next-departures hero →
    timetable → stops. The firm requirement is *timetable-above-stops*; the hero's
    exact placement is provisional (see the card-redesign follow-up).
- **Full component split** (chosen). Structure below.
- **Lead-in subtitles** (edits ① & ②) via a shared `LeadInSubtitle`.

### New / extracted components (group under `Sources/Views/Components/`)
- **`LineChip`** (atom, NEW) — bus glyph + line number on a route-tinted `litCard`
  ("shine card"). For the timetable subtitle. (`ConnectingRouteChip` is
  stop-specific — don't reuse it.)
- **`DepartureCard`** — extract from `RouteSheet.swift:296-319` (the colored
  "N / minutes / SCHEDULED" lit card).
- **`.dsSectionTitle`** modifier (`.title3.weight(.bold)`) — replaces the duplicated
  titles in `StopsTimeline.header` + `TimetableView`. (The `ios-design-system.md`
  plan already calls for type-role modifiers.)
- **`LeadInSubtitle`** — the "Text … ⟨chip⟩ …" lead-in shared by ① and ②.
- **Section views** — `NextDeparturesSection`, `StopsSection`, `TimetableSection`
  (wrap the existing `TimetableView`), `DirectionControl` (the toolbar button).
- **Layout** — `RouteSheet` becomes a thin orchestrator: header/toolbar + an
  ordered list of section views chosen by `source`.

### The five edits
1. **Timetable subtitle** (`TimetableView`) — under "Timetable", a `LeadInSubtitle`:
   "The next ⟨`LineChip`⟩ leaves at:" then the day picker + grid. The grid already
   highlights the next departure (`TimetableView.swift:114`).
   - Open: subtitle descriptive (grid carries the time) vs subtitle prints the time.
     Default **descriptive**; the highlighted capsule in the grid is the time.
2. **"Departs from {origin} in"** — append " in" in `departsFromHeader`
   (`RouteSheet.swift:265`) so it reads straight into the countdown cards.
3. **Restructure** — source-aware ordering (above). Map order unchanged.
4. **Component split** — extract the atoms/sections/layout above.
5. **Direction control** — tap-the-title glass menu (above).

### Implementation status — BUILT (2026-06-15, branch `mihai/route-detail-restructure` off `develop`)

`mise run ios:build` clean; not yet eyeballed in the sim (user runs it). Branch is
fresh off `develop` because `mihai/transit-redesign` is fully merged + 14 behind.

- New `Sources/Views/Components/`: `LeadInSubtitle`, `NextDeparturesSection`
  (+ extracted `DepartureCard`), `StopsSection`.
- `LineChip` added to `LineComponents.swift`; `.dsSectionTitle()` added to
  `DesignSystem.swift` (adopted in `TimetableView` + `StopsTimeline`).
- `TimetableView` gains `shortName` + the "The next ⟨LineChip⟩ leaves at:" lead-in.
- `RouteSheet`: `RoutePresentation` enum + `source` param; `sections` orders by
  source (`.schedules` → timetable above stops); `departsFromHeader` → "Departs from
  ⟨origin⟩ in" via `NextDeparturesSection`; direction control is the title `Menu`.
- Call sites pass `source`: `MapScreen` `.map`, `LineDetailView` `.schedules`.

**To eyeball in the sim:** title menu opens + flips data (schedules cover, both
dirs); timetable-above-stops only from schedules; chip/subtitles read well light +
dark; nav-bar title menu doesn't crowd the ✕.

### Immediately after (separate round, user-flagged): redesign the hero cards
The user finds the "Departs from … in" departure cards **off**. Likely cause: they
duplicate the timetable's highlighted next departure — even more so once the
timetable sits right above them from the schedules tab. Candidate fixes for the
follow-up: merge the hero into the timetable's next-departure highlight, or restyle
(drop the SCHEDULED chrome, tighten). **Decide with the user before building; don't
over-invest in the cards this round.**

### Risks
- **Toolbar crowding** — LineNumber leading + headsign principal + swap + ✕. Verify
  on a narrow device; swap may need to live inside `principal`.
- **Shared + shipped** — `RouteSheet` serves both entry points; verify map bus-tap
  *and* schedules cover after the split. The extraction must be visually identical
  except the intended changes.
- **Crossfade** — `.id(displayDirection)` content crossfade must still animate with
  the swap moving to the toolbar.

### Testing (Round 5)
- `mise run ios:build` clean; user runs the sim. **Map bus-tap:** stops → timetable,
  no direction button (live bus), swap absent. **Schedules cover:** timetable above
  stops; swap flips direction + headsign + content; subtitle `LineChip` shows the
  line; "Departs from … in" reads into the cards. Light + dark, both entry points.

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

## Update 2026-07-30 — UI polish (branch `mihai/ui-polish-fixes`)

- **Direction menu tap regression fixed.** Adding the favourites star toolbar item
  (`1ba2063`) shrank the nav bar space; the width-reserving ZStack title (which laid
  out *both* directions' labels to keep constant width) then overflowed, and an
  overflowing principal view stops receiving taps — the menu appeared dead.
  `reservedHeadsignTitle` removed; the `Menu` label is the active direction's
  single-line `headsignLabel` (user's call — tried a two-line origin/destination
  stack, rejected) with `.id(displayDirection)`, so the title view is rebuilt (not
  resized) on a switch — which also solves the original edge-glyph clipping the
  ZStack existed for. Second, real cause of the "dead switcher": the star was a
  *conditional* `ToolbarItem`, which on iOS 26 freezes sibling toolbar updates —
  the principal title stayed stuck on its pre-bundle render. It's now always
  present, faded/disabled while a stop is open. Third cause on fresh machines: a
  stale dev Convex deployment fails `getRouteBundle` arg validation (old
  `includeShape` validator) → bundle nil → no menu at all; push with
  `bunx convex dev --once`.
- **Timetable**: today's tab no longer trims to last-passed + upcoming — the full
  day always renders with passed times dimmed (`trim()` deleted). Added an
  uppercase "Hour | Minutes" `columnHeader` legend row at the top of the grid.
  Minute cells all get equal `.padding(.vertical, 3)` so plain minutes are the same
  height as the next-pill and stay vertically centered in `FlowLayout` rows (it
  places top-aligned).
- **Tab bar haptics**: `.sensoryFeedback(.selection, trigger: selectedTab)` on the
  root `TabView` in `AppTabView`.

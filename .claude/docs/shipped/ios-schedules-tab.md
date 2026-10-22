# iOS schedules tab — Transit-style next-departure list

> **Status:** shipped (steps 1–7 all in code; follow-ups `schedulesSummary` query → `plans/backlog/backend-schedules-summary.md`, real-time nearest-stop minutes → future) · **Updated:** 2026-07-30

## Goal

Turn the **Schedules tab** (today a "coming soon" placeholder) into a
Transit-app-style list: one full-width row per line showing the next scheduled
departure per direction, swipe a row sideways to flip direction, tap to open the
full route detail (the same one we show when tapping a bus on the map) in a
full-screen cover. Schedule data already exists (scraped CTP CSVs, cached
client-side) — this is the browse + presentation UI.

## Design (locked 2026-06-14, from the Transit-app screenshot the user shared)

Inspiration: the **Transit app** "nearby" board. Per the user:

- A **full-width list**, one entry per line.
- Each row: big bold **line number** (mode colour) + **→ destination** + the
  **boarding station** below it, and on the right the big **minutes until the
  next departure**.
- The row is **horizontally pageable**: swipe to the other direction → its
  destination / boarding station / next-departure minutes. Little **dots** show
  the two direction pages.
- Tap a row → **full-screen cover** with the full detail + timetable, **reusing
  `RouteSheet`** (the map's bus-detail view) so it matches the map experience.

Note vs Transit: Transit shows *real-time* minutes and your *nearest* stop. We
have neither yet — our minutes are **scheduled** (next CSV departure from the
terminal) and the small line is the **boarding terminal**, not nearest stop.
Real-time + nearest-stop are future enhancements (we do have live vehicles).

## Context — current state

All paths under `apps/ios/Sources/`.

- **Tab placeholder** — `Views/SchedulesView.swift` (`ContentUnavailableView`),
  wired as `.schedules` in `Views/AppTabView.swift`.
- **Schedule data** — `Services/TransitDataRepository.swift`:
  `fetchRouteSchedule(routeShortName:) async -> [PlainSchedule]` (cache-first,
  7-day TTL, dev-deployed; prod scrape pending). `PlainSchedule`
  (`Models/Schedule.swift`) per service day: `inStopName/outStopName`,
  `inDepartures/outDepartures` (`[String]` "HH:MM", **two independent
  per-terminal lists**). `ServiceDay.current` (today, device tz) + `Departure`
  parsing + `[String].departures` (`Models/ServiceDay.swift`).
- **Routes / favourites** — `repository.routes` (`[LocalRoute]`: routeId,
  shortName, routeType, `color` via `forRouteType`, longName), `route(for:)`;
  `FavoritesManager` (`favorites`, `isFavorite`, `toggleFavorite`).
- **Detail to reuse** — `Views/RouteSheet.swift` takes
  `(selection, route, bundle, vehicle, stops, schedule, isLoading, isFavorite,
  callbacks)`; it already hides the live pills when `vehicle == nil` and has its
  own ✕ close button. The map builds it from `MapViewModel` (`MapScreen.routeSheet`).
  `RouteSelection(route:)` exists; it's `Identifiable` (id = routeId).
- **Data loaders** — `repository.fetchRouteBundle(routeId:tripId:includeShapes:)`
  returns bundle + `bundle.stops`; for the cover we pass `includeShapes: false`
  (no map, no polyline needed). `MapViewModel.loadDetails/loadSchedule` show the
  exact calls; we replicate the data-only subset (no region/shape logic).
- **Search idiom** — `Views/SearchView.swift` has a fuzzy order-independent
  matcher (`containsChars`/`relevance`, currently private).

## Data mapping (per direction)

From today's `PlainSchedule` row:
- **Direction A:** board = `inStopName`, destination = `outStopName`,
  departures = `inDepartures`.
- **Direction B:** board = `outStopName`, destination = `inStopName`,
  departures = `outDepartures`.
- Include a direction only if it has ≥1 departure today. "Minutes until next" =
  first departure with `minutesOfDay >= now` minus now; none left → "—".
  Countdown recomputed each minute via `TimelineView(.everyMinute)`.

## Implementation status — BUILT (2026-06-14, branch `mihai/ios-tab-navigation`)

All steps implemented; **builds clean** (`mise run ios:build`). Compile-verified;
user runs the simulator to eyeball behaviour (paging, light/dark).

- `Extensions/RouteMatching.swift` — shared fuzzy matcher; `SearchView` refactored
  to use it (logic unchanged).
- `Models/RouteScheduleSummary.swift` — `DirectionSchedule` + `RouteScheduleSummary`
  + `Date.minutesOfDay`.
- `ViewModels/SchedulesViewModel.swift` — lazy per-route summary cache.
- `Views/ScheduleRouteRow.swift` — Transit row (paging directions, dots,
  `TimelineView(.everyMinute)` countdown, colour wash, loading/no-timetable states).
- `Views/SchedulesView.swift` — rewritten list (favourites-first, `.searchable`,
  full-screen cover).
- `Views/LineDetailView.swift` — `LineDetailViewModel` + cover reusing `RouteSheet`.

**To evaluate in the sim / next tweaks:**
- Horizontal row paging vs the vertical list scroll (gesture feel).
- The ~64 "No timetable today" rows mixed in — decide hide / sort-down / keep
  (proper fix = backend `schedulesSummary` query, see follow-ups).
- Detail cover top safe-area / grouped background fill.
- Row colour-wash strength + type sizes (align to Transit references).

## Implementation steps (commit-sized)

1. **`RouteMatching` helper** (`Extensions/RouteMatching.swift`) — extract
   `containsChars`/`relevance` + a `filter(_:query:)` from `SearchView`; refactor
   `SearchView` to use it (pure move, verify search unchanged). Shared by the new
   tab's search.
2. **Summary model** (`Models/RouteScheduleSummary.swift`) —
   `DirectionSchedule { boardStop, destination, departures: [Departure] }` +
   `RouteScheduleSummary { directions: [DirectionSchedule] }` from a
   `PlainSchedule`; a `Date.minutesOfDay` helper.
3. **`SchedulesViewModel`** (`ViewModels/`) — `@MainActor ObservableObject`:
   `summaries: [Int: RouteScheduleSummary]` + `loaded: Set<Int>`, `bind(repository:)`,
   `load(route:)` (cache-first, picks today's row; lazy, de-duped). Lazy per
   visible row.
4. **`ScheduleRouteRow`** (`Views/`) — the Transit row: loading / no-timetable /
   1-direction / 2-direction states; 2-direction uses a horizontal paging
   `ScrollView` (`containerRelativeFrame(.horizontal)` +
   `.scrollTargetBehavior(.paging)` + `.scrollPosition(id:)`), each page a
   `Button` → onSelect; dot indicators; minutes via `TimelineView(.everyMinute)`;
   subtle `route.color.opacity(...)` row wash. Big bold rounded type per the
   font direction.
5. **`SchedulesView` rewrite** — `NavigationStack` + `ScrollView`/`LazyVStack` of
   rows (favourites first, then alpha), `.searchable` via `RouteMatching`, each
   row `.task { vm.load }`, tap sets `@State selected: RouteSelection?` →
   `.fullScreenCover(item:)`.
6. **`LineDetailView` + `LineDetailViewModel`** — the full-screen cover: VM loads
   `bundle` (includeShapes false) + `stops` + `schedule`; view presents
   `RouteSheet` (vehicle nil, favourite via `FavoritesManager`, onClose dismiss).
7. **Polish** — haptics on row tap / page change, Dynamic Type, VoiceOver labels,
   design-system tokens, light + dark check.

## Edge cases / risks

- **Cold load cost** — up to ~169 `fetchRouteSchedule` calls as you scroll
  (lazy + cached after). Acceptable for v1; **follow-up: a backend
  `schedulesSummary` query** (next in/out departure for all routes in one round
  trip) to enable instant load + **sort-by-soonest** + listing only lines with
  service today. Note the cost, don't silently cap.
- **Nested horizontal paging inside vertical scroll** — use Buttons per page
  (taps select, horizontal drag pages); verify no gesture fight.
- **List re-render churn** — each summary load publishes; `LazyVStack` bounds it
  to visible rows. If janky, move to per-row observed state.
- **Routes with no CTP timetable** (~64) — row shows "No timetable today" (muted).
  Could hide/sort-down once a backend `hasSchedule`/summary exists.
- **Don't regress the map** — `RouteSheet` is reused as-is; the `RouteMatching`
  extraction must leave `SearchView` behaviour identical.
- **Cover ergonomics** — no swipe-to-dismiss on a cover; the ✕ in `RouteSheet`
  header is the exit. Confirm it clears the top safe area.
- **Midnight rollover / tz** — `TimelineView(.everyMinute)` + `ServiceDay.current`
  use device time (Europe/Bucharest). After the last departure → "—".

## Testing plan

- Simulator (`mise run ios:run`): list loads with line numbers instantly,
  countdowns fill in; swipe a row to flip direction (dots update); minutes match
  the line's timetable; favourites pinned; search filters; tap → full-screen
  detail with full timetable + stops; ✕ closes; airplane mode serves cached
  lines. Light + dark.
- **Regression**: map bus-tap detail unchanged; Search tab unchanged after
  `RouteMatching` extraction.

## Open questions / follow-ups

- Backend `schedulesSummary` query for instant load + sort-by-soonest + service
  filtering (the main scale follow-up).
- Real-time minutes + nearest-stop (we have live vehicles + the user-location
  plan) — bring the rows closer to true Transit behaviour.
- Section the list (Favourites / All) vs single pinned ordering (currently
  favourites-first single list).

## Links / dependencies

- **Design system** (`ios-design-system.md`, in progress) — tokens + rounded
  font; promote `LineBadge` if reused. North-star is the **Transit app**.
- **Data** from `ios-route-sheet-redesign.md` Track B (dev-deployed; prod scrape
  pending — not a blocker for dev testing).
- **Reuses** `RouteSheet`, `ScheduleSection` (inside it), `SearchView` matcher.

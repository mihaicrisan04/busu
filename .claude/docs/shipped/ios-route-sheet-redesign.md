# Route sheet redesign — home, route detail, schedule, settings

> **Status:** superseded by `ios-transit-redesign.md` (same surface, later era — its artifacts replaced this plan's: ScheduleSection→TimetableView, segmented toggle→title menu, HomeSheet→tab bar). Track B data layer shipped on dev; the **prod deploy** of the schedules scrape was lifted to `plans/backlog/convex-prod-schedules-deploy.md` · **Updated:** 2026-07-30

## Goal

Redesign the bottom-sheet experience around three states — **home** (favorites +
search + settings), **route detail** (header, live info, direction, stops), and a
**CTP-style day-split schedule** — plus a scaffolded **Settings** surface. Native,
minimal, Apple-API-first.

Ticket: BUS-? (create under Linear team `BUS` before implementing).

## Decisions locked (2026-06-13 brain-dump)

- **Sequencing:** scaffold the UI now (Track A), ingest real timetable data later
  (Track B). The schedule section ships with the tabs + active-day + dimming logic
  fully built, fed by a "coming soon" state until Track B lands.
- **Schedule source (researched):** Tranzy exposes **no** schedule data and no GTFS
  static zip exists. The full day-split timetable lives in static CSVs on ctpcj.ro:
  `https://ctpcj.ro/orare/csv/orar_{CODE}_{lv|s|d}.csv` (`lv`=Luni-Vineri,
  `s`=Sâmbătă, `d`=Duminică). → **scrape it** (Track B).
- **Search:** keep a **button** for now (opens the existing `RoutesListView` modal).
  A custom search view (dial-a-line keypad / fast scroll) is a separate design spike.

## Context — current state (what we're changing)

`apps/ios/Sources/Views/`, driven by `ContentView.sheetContent` + `MapViewModel`.
Persistent sheet, detents `.fraction(0.15) / .medium / .large`, wrapped in a
`NavigationStack` with a `navigationDestination(for: String.self)` → `"allRoutes"`.

- **No selection → `FavoritesSheet`** (`FavoritesSheet.swift`): handle, "Favorites"
  header + "All Routes" button, horizontal carousel of `FavoriteCard`, else empty
  state. No search field, no settings entry.
- **Selection → `RouteSheet`** (`RouteSheet.swift`): handle; header (badge +
  longName + type + ⭐ + ✕); `vehicleInfo` pills (speed/label/wheelchair/bike, only
  when a *vehicle* was tapped); then stops timeline (`StopRow` list w/ arrival
  times) or "Loading stops…" / "Schedule unavailable".
- **`RoutesListView`** (modal via `navigationPath.append("allRoutes")`): filter
  chips by type, search field, 2-col grid of `RouteCard`.

### Data we have (confirmed)

- `RouteBundle` (`Models/RouteBundle.swift`): `route: PlainRoute`,
  `trips: [PlainTrip]`, `activeTrip: PlainTrip?`, `shapes: [TripShape]`,
  `stops: [PlainStopWithTime]` (each with `arrivalTime: String?` `HH:MM:SS`,
  `sequence`). **Two trips per route** (direction 0 / 1) — enough for a direction
  toggle, *not* a real schedule.
- `Vehicle` live row (speed, label, accessibility).
- `LocalRoute` (SwiftData): shortName, longName, routeType, routeColor, routeDesc.
- `FavoriteRoute` (SwiftData via `FavoritesManager`).
- **No** schedule / calendar / service-day data anywhere (see Track B).

## Approach — two tracks

**Track A (this plan, ships now):** rework the three sheet states + Settings
scaffold using only data we already have, with the schedule section structurally
complete but data-gated.

**Track B (separate plan, unblocks the real timetable):** scrape ctpcj.ro CSVs into
a Convex schedule layer + query, then swap the schedule section's "coming soon"
state for real departures. Scoped at the bottom of this doc; spin out to its own
file (`backlog/backend-schedule-ingestion.md`) when starting it.

---

## Track A — UI/UX

### Implementation status — BUILT (2026-06-13, branch `mihai/ios-route-sheet-redesign`)

All four steps implemented and compiling clean (simulator build). Files:
- **Home** `Views/HomeSheet.swift` (search button → RoutesListView, settings gear,
  favorites carousel; replaces FavoritesSheet) + `ContentView` peek detent
  `.height(190)` + Settings sheet presentation.
- **Detail** `Views/RouteSheet.swift` reworked into a scrollable sectioned sheet:
  header (badge + long name + "N running"), live vehicle pills, Schedule, Stops,
  Details; `.id(routeId)` resets per line.
- **Schedule** `Views/ScheduleSection.swift` + `Models/ServiceDay.swift` +
  `Views/FlowLayout.swift`: 3 day-tabs (default = today), terminal/direction
  toggle, hour-grouped grid, past departures dimmed + next-departure highlight,
  loading / not-available / no-service states. Reads `mapVM.schedule`.
- **Settings** `Views/SettingsView.swift` + `Models/AppAppearance.swift`: presented
  NavigationStack sheet; Appearance picker works via `@AppStorage` (applied
  app-wide in `BusuApp`); Account/Map/Notifications are disabled placeholders.

Open follow-ups (not blockers): wire the direction toggle to also flip the
map polyline/stops; confirm `.height(190)` peek on a small device; custom
dial-a-line search (separate spike). Verified via compile-only build; user runs
the simulator. The app's Convex URL is the dev deployment, which has the scraped
schedule data, so timetables render live.

### Design iteration 2 (2026-06-13)

- **Purple palette** `Extensions/TransitPalette.swift` — mode→shade (tram
  #4B2E83, trolley #6D44B8, bus #9173D6), overrides feed `routeColor` everywhere
  (map dots/polyline, badges, favorites, schedule). Applied in RouteSelection /
  FavoriteRoute / LocalRoute `.color` and TransitMapView `routeColor()`.
- **Schedule → 2-column timeline**: `ScheduleSection` rebuilt — swipeable paged
  days (Instagram-style `TabView(.page)`, 380pt) with synced header + dots; each
  day is a 2-column timeline (left = in-terminal departures, right = out), center
  rail, past dimmed; tap a departure → spotlights it (lit pill + glow) and
  brightens its column while the other dims; today auto-selects the next
  departure and scrolls to it.
- **Stops** → collapsible (origin → terminus + "N stops between", tap to expand
  to a clean no-times timeline). `StopRow` rewritten (no times, emphasized ends).
- **Close ✕** enlarged to 32pt hierarchical.

Likely tweak-after-seeing-it-run: purple hexes, spotlight glow strength, the
380pt schedule card height / nested swipe+scroll feel.

### Step 1 — Home sheet (`HomeSheet`, replaces `FavoritesSheet`)

> **Superseded (2026-06-13):** the home surface is moving to a map-first
> `TabView` with a dedicated search tab (custom keypad in a sheet) — see
> `backlog/ios-tab-navigation.md`. The built `HomeSheet` (search button +
> favourites) is interim until that lands. Everything else in this plan
> (route detail, schedule timeline, stops, settings, palette) stays.

Collapsed peek shows, top-to-bottom:

```
[ handle ]
[ 🔍  Search for a line                       ⚙️ ]   search button + settings gear
[ Favorites                                       ]   section label (hide if empty)
[ ⬤31  ⬤25  ⬤M21  ⬤5  …  → ]                       horizontal FavoriteCard carousel
```

- **Search button**: a field-shaped button (`.systemGray6`, rounded, magnifying
  glass + "Search for a line") that opens the `RoutesListView` modal (unchanged for
  now). Looks like Apple Maps' search bar; behaves as a button.
- **Settings gear**: trailing button → presents `SettingsView` as its own `.sheet`
  (own `NavigationStack`), not pushed into the bottom sheet's stack (keeps it from
  rendering inside a 15% peek). See Step 4.
- **Favorites**: keep the existing `FavoriteCard` carousel; keep the empty state
  ("No favorites yet" → Browse). Move the "All Routes" affordance into the search
  button / a "Browse all" trailing chip.
- **Detent fit**: the peek must clear search row + one favorites row. Tune the
  collapsed detent to a fixed `.height(...)` (≈ 190pt) instead of `.fraction(0.15)`
  so it's deterministic across devices; keep `.medium` and `.large` for expansion.

### Step 2 — Route detail (`RouteSheet` rework)

Same entry points (vehicle tap *and* favorite tap both land here via
`MapViewModel.select…`). Becomes a single `ScrollView` so content flows from medium
→ large. Order:

```
[ handle ]
[ header: badge + longName + typeLabel + ⭐ + ✕ ]          (existing, keep)
[ direction toggle:  → terminal A  |  terminal B ]          NEW (segmented)
[ live pills: speed · vehicle · accessible · bikes ]        (only if a vehicle tapped)
── scroll ───────────────────────────────────────────────
[ Schedule ]   ← Step 3
[ Stops ]      ← existing StopRow timeline (active direction)
[ Details ]    ← route long name, type, operator, #stops, accessibility, data source
```

- **Direction toggle**: segmented control over the route's two trips
  (`bundle.trips`, labelled by `tripHeadsign`). Switching sets the active trip →
  drives which `shapes`/`stops` (and later which schedule column) show. Wire through
  `MapViewModel` (new `selectedDirectionId`/`activeTrip` override) and reuse the
  existing map active/inactive polyline logic. *Data already supports this.*
- **Live pills**: unchanged, shown only when `vehicle != nil`. Add a "N buses
  running now" line derived from `repository.vehicles.filter(routeId)`.
- **Details section**: longName, typeLabel, agency/operator, stop count, route-level
  accessibility (from `trips.wheelchairAccessible`/`bikesAllowed`), and a small
  "Data: Tranzy · CTP Cluj" attribution.

### Step 3 — Schedule section (3-tab CTP-style grid, data-gated)

Build the full structure now; feed it a placeholder until Track B.

- **Tabs**: segmented `Luni-Vineri | Sâmbătă | Duminică` (service days = `lv`/`s`/`d`).
- **Default tab = today's service day**: `Calendar.current` weekday → Sat→`s`,
  Sun→`d`, else `lv`. Computed once on appear.
- **Grid layout (matches CTP)**: classic hour-rows — left column = hour, right =
  minutes of each departure that hour. Compact, scannable:
  ```
  05 │ 45  56
  06 │ 03  11  19  27  35  43  51  59
  07 │ 07  15 …
  ```
  Direction is taken from the Step 2 direction toggle (CSV gives one column per
  terminal).
- **Past departures dimmed**: on the tab matching *today*, departures earlier than
  `now` render at ~0.4 opacity + smaller; future at full size. Other tabs render
  everything at full size. Optional nice-to-have: auto-scroll to the next upcoming
  departure on appear.
- **Data-gated body**: until Track B, the tab content shows a tasteful
  "Full timetable coming soon" state (reuse the `clock.badge.questionmark`
  treatment). Tabs + active-day selection + dimming code all exist and are unit-
  testable now; Track B only swaps the data source in.
- **Component**: `ScheduleView(departures: [ServiceDay: [Departure]], direction:)`
  where `Departure` is `{ hour: Int, minute: Int }` + an `isPast(now:)` helper.
  Keep it a pure view over a model so Track B is a data swap, not a rewrite.

### Step 4 — Settings scaffold (`SettingsView`)

Presented as its own `.sheet` from the home gear button; `NavigationStack` +
grouped `List`. **Scaffold only** — full backend-backed preferences are a later
plan (`backlog/backend-user-preferences.md`, link to `clerk-auth.md`). Sections:

- **Account**: "Sign in" CTA row (placeholder; Clerk later) + caption "Sync
  favorites & preferences across devices."
- **Appearance**: theme picker System/Light/Dark — wire to `@AppStorage` so it
  actually works locally now (apply via `.preferredColorScheme`).
- **Map**: stubs — default map style, show vehicle labels, show stops. Disabled/
  "coming soon" rows.
- **Notifications**: arrival-alert toggle stub (disabled).
- **About**: app version, data attribution (Tranzy + CTP Cluj), privacy/terms links.

Keep it genuinely minimal — a few real local toggles, the rest clearly-disabled
placeholders, no fake controls that do nothing silently.

---

## Search — future custom view (button now, spike later)

The user wants something more custom than a stock search field. Two ideas to
prototype in a separate spike (don't block this plan):

- **Dial-a-line keypad** (preferred): a numeric pad **plus** the distinct letter
  keys that actually occur in `routeShortName` (Cluj uses e.g. `M`, `N`, `E`, `A`
  — derive the key set from `repository.routes` so it always matches real data).
  Tapping builds a query; the route grid filters live. Fast for riders who know
  their line. Very transit-native.
- **Fast scroll / slider**: an index slider down the routes list.

For now: search button → existing `RoutesListView`. File the keypad idea as
`backlog/ios-dial-a-line-search.md` when we pick it up.

## Suggestions / what's missing (came up while planning)

- **Nearest-stop "depart near me"**: with location permission, highlight the nearest
  stop on the selected route and surface its next departures (needs Track B + the
  `mapkit`/CoreLocation patterns). High rider value.
- **Next-arrival countdown**: "next in 4 min" from schedule + now (Track B).
- **Live count on route**: "3 buses running now" (data we have — cheap, add in A).
- **Heartbeat-gated empty states**: realtime crons disarm ~5 min after last
  heartbeat (see `transit-data-model.md`); render explicit empty states, not endless
  spinners, when vehicles/stops are momentarily absent.
- **Polish**: haptics on selection, Dynamic Type throughout, VoiceOver labels on
  badges/timeline/schedule grid, route-color accent already available via
  `selection.color`.

## Edge cases / risks

- **Detents inside a shared sheet**: home wants a small peek; detail wants medium/
  large. Validate the detent set switches cleanly per state without janky resizes
  (`selection` change drives both content and target detent — already partly done
  in `ContentView`).
- **Direction toggle vs tapped vehicle**: when a *vehicle* was tapped, default the
  toggle to that vehicle's direction; don't fight the user's manual toggle on live
  updates.
- **Schedule "today" dimming** must use the device's local time/zone (agency tz is
  Europe/Bucharest); recompute `now` on foreground, not just first render.
- **Settings as a sheet over a sheet**: confirm presentation works cleanly above the
  persistent bottom sheet (it should; it's a separate presentation).
- **Schedule placeholder honesty**: ship a clear "coming soon", never an empty grid
  that reads as "no buses run".

## Testing plan

- Simulator (`mise run ios:run` / xcodebuild MCP): home peek fits search +
  favorites; gear opens Settings; favorite tap → route selected on map + sheet to
  medium; direction toggle flips stops/polyline; schedule tabs default to today's
  service day; past-departure dimming correct around `now`.
- Unit tests (pure logic): service-day-of-today mapping; `Departure.isPast(now:)`;
  schedule grouping into hour-rows.
- VoiceOver pass on the detail sheet + schedule grid.

---

## Track B — Schedule data ingestion (separate plan; scoped here)

Spin out to `backlog/backend-schedule-ingestion.md` when starting. Goal: real
day-split departure timetables behind the Step-3 UI.

### Research findings (2026-06-13)

- **Tranzy API** (`https://api.tranzy.ai/v1/opendata`, docs `/docs`): endpoints are
  only `agency, vehicles, routes, trips, shapes, stops, stop_times`. **No
  `calendar`/`calendar_dates`/`frequencies`, no timetable endpoint.** `trips` +
  `stop_times` is the thin ~2-trips/route slice we already ingest. Cannot provide
  day-split departures.
- **No official GTFS static zip** exists (CTP open-data page just points back to
  Tranzy; not in Mobility Database / transitfeeds / transit.land).
- **Source = ctpcj.ro static CSVs**: `https://ctpcj.ro/orare/csv/orar_{CODE}_{lv|s|d}.csv`
  (HTTP 200, `text/csv`). Each file: 5 header lines
  (`route_long_name`, `service_name`, `service_start` ← valid-from date,
  `in_stop_name`, `out_stop_name`) then one row per departure as
  `timeTerminalA,timeTerminalB`. Line 31 weekday ≈ 129 rows; Sat ≈ 43; Sun ≈ 45.
  - **`CODE` is case-sensitive** = the first arg of the page's `orar_linia("CODE",…)`
    call (e.g. `31`, `A1`, `M21`, `5N`). Numeric lowercased works; letter lines must
    keep case. Robust recipe: fetch each line page under
    `orare-linii/{linii-urbane,linii-metropolitane,transport-noapte-urban}`, regex
    `orar_linia("CODE","SERV","TermA","TermB")` (also yields terminal names), then
    fetch the 3 CSVs. ~73 lines × 3 ≈ ~250 tiny GETs.
  - **Column semantics — CONFIRMED (2026-06-13):** the two columns are two
    **independent** per-terminal departure lists (col 1 from `in_stop_name`, col 2
    from `out_stop_name`), paired by row only incidentally. Verified across `31`,
    `M21`, `101`, `25` (e.g. M21 weekday `04:45,04:41`; Sat 31 both ends share
    times). So store each column as its own array, don't imply a pairing.
  - **`CODE` == our `routeShortName`** (validated: discovered codes `31, M21, 5N,
    A1, 102L, 24B, …` are exactly Tranzy short names). Coverage from the standalone
    script: **97/99 lines** have ≥1 timetable (lv 95, s 68, d 66); only `39CREIC`
    and `52` have no CSV.

### Implementation status — DATA LAYER BUILT (2026-06-13, uncommitted on `develop`)

Backend + iOS cache are implemented and compile/lint/typecheck clean. Not yet run
against any deployment (table is empty) and not committed.

- **Shared parser** `packages/backend/convex/ctp/lib.ts` — `parseScheduleCsv`,
  `scheduleCsvUrl`, `fetchSchedule`, `mapLimit`, `SERVICE_DAYS`. Pure (no Convex
  deps) so the script and the action share it.
- **Validation script** `packages/backend/scripts/fetch-schedules.ts` —
  `bun scripts/fetch-schedules.ts`; self-contained (scrapes CTP index → codes →
  CSVs), prints a coverage report, writes a gitignored `scripts/schedules.json`.
- **Schema** `schedules` table (one row per line+serviceDay):
  `routeShortName, serviceDay, routeLongName, serviceName, serviceStart,
  inStopName, outStopName, inDepartures[], outDepartures[], syncedAt`; indexes
  `by_short_name`, `by_short_name_service`.
- **Ingest**: `convex/schedules.ts:updateSchedules` (upsert by line+day) +
  `convex/ctp/schedules.ts:fetchSchedules` (iterates our `routes`, uses
  routeShortName as the CTP code, bounded-concurrency CSV fetch, batched upsert,
  404s skipped). Weekly `sync-schedules` cron added to `STATIC_CRONS`.
- **API**: `queries.ts:routeSchedule(routeShortName)` → up to 3 rows;
  `actions.ts:getRouteSchedule` one-shot wrapper for the iOS client.
- **iOS cache (like shapes)**: `Models/Schedule.swift` (`PlainSchedule`),
  `Models/Persistence/LocalSchedule.swift` (registered in `BusuApp`),
  `SyncManager` cache + **7-day TTL**, `TransitDataRepository.fetchRouteSchedule`
  (cache-first, stale-fallback), `MapViewModel` prefetches + caches on selection
  (`@Published var schedule`). No UI yet — that's Track A Step 3.

### Status on deployments

- **dev — DONE (2026-06-13):** pushed (`convex dev --once`), scraped
  (`ctp/schedules:fetchSchedules` → **105/169 routes matched, 249 timetables**),
  weekly `sync-schedules` cron registered. API verified (line 31 → 3 rows, lv 110
  / sat 39 / sun 39 departures). The 64 unmatched routes have no CTP CSV
  (regional/special/naming) — 404s skipped, expected.
- **prod — pending deploy:** after `convex deploy`, re-run
  `bunx convex run ctp/schedules:fetchSchedules --prod` and
  `bunx convex run cronManager:registerStaticDataCrons --prod` (approval-gated).
- Then Track A Step 3 consumes `mapVM.schedule`.

### Track B open questions

- **Column→direction join**: we store `inStopName`/`outStopName`; mapping a column
  to our `trips.directionId` (for the direction toggle) still needs a name match —
  do it in Track A Step 3 (use terminal names directly if the match is fuzzy).
- Lines with no weekend file (404 on `_s`/`_d`) → render "no service" per tab.
- Holiday handling: CTP runs Sunday schedule on holidays; CSVs don't encode this.
  Defer (could add a small holiday list later).
- `serviceStart` staleness: weekly re-scrape + show "valid from {date}" somewhere.

## Open questions (Track A)

- Exact collapsed-peek height (≈190pt) — confirm on a small device in sim.
- Should Settings be a `.sheet` or a `.fullScreenCover`? (lean `.sheet`.)
- Direction toggle label source: `tripHeadsign` vs CTP terminal names — align with
  Track B once the join exists; use `tripHeadsign` for now.

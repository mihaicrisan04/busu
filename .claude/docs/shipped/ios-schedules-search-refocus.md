# iOS schedules + search refocus — board, unified tap, search layout

> **Status:** phase 1 shipped (#21, Android #30); phase 2 (nearby lines) is BUSU-18 · **Archived:** 2026-10-29 (last updated 2026-08-01)

## Goal

The Schedules tab is an exhaustive ~169-row catalog that duplicates what the
Search tab shows on an empty query, and the two tabs disagree on what tapping a
line does. Refocus each tab on its intent, Transit-app style:

- **Schedules = the board**: same `ScheduleRouteRow` catalog UI (kept — user
  likes it), but lines with no departures today collapse behind an expandable
  disclosure, cutting ~64 of ~169 rows (~38%).
- **Search = the fast lookup**: dial pad stays (key feature — 2–4 char line
  queries, one-handed), but the layout is rebalanced: dial is too large,
  results strip too small, rows ghost under the "Search" large title.
- **One tap meaning everywhere**: tapping a line opens the `LineDetailView`
  full-screen cover from both tabs; the live map becomes an explicit
  "View on map" button inside `RouteSheet` instead of Search's implicit
  tab-jump.
- **Phase 2**: nearby-lines filtering on the board (client-side; data path
  already exists).

Decisions locked in conversation 2026-08-01.

## Context — current state

All paths under `apps/ios/Sources/`.

- **Tabs** — `Views/AppTabView.swift`: `.map` / `.schedules` / `.search`
  (`role: .search`, iOS 26 pins it bottom-right). Search's `onSelect` (lines
  32–35) calls `mapVM.selectLine(route)` and switches to the map tab; Schedules
  never leaves its tab.
- **Schedules** — `Views/SchedulesView.swift`: `ScrollView` + `LazyVStack`,
  hand-rolled "Favorites" / "All lines" headers (`header(_:)`, lines 73–81),
  `sortedBySoonest` (lines 96–112) sinks no-departure lines to the bottom but
  still renders them ("No timetable today" muted rows). Tap →
  `.fullScreenCover` with `LineDetailView` (lines 35–37). Rows:
  `Views/ScheduleRouteRow.swift` (direction pager + countdown). Data:
  `SchedulesViewModel.loadAll()` → one bulk `actions:getDaySchedules`
  (`ViewModels/SchedulesViewModel.swift:25-41`).
- **Search** — `Views/SearchView.swift`: `NavigationStack` → results /
  divider / query bar / `DialPad` (lines 19–36). Empty query shows Favorites +
  All lines (`LineCard` rows) — the duplication with Schedules. Fuzzy matching
  via `Extensions/RouteMatching.swift`. Result tap → `onSelect(entry.route)`
  (line 85) → map jump. `Views/DialPad.swift`: digits + B/M/N/P/S keys.
- **Detail** — `Views/LineDetailView.swift` presents
  `RouteSheet(source: .schedules, ...)`; `Views/RouteSheet.swift` has
  `enum RoutePresentation { .map, .schedules }` (line 7) switching section
  order (line 139). No map affordance exists in the sheet today.
- **Nearby data path (phase 2)** — `Services/TransitDataRepository.swift`:
  `allStops: [PlainStop]` (~913, coords, in memory, line 20);
  `actions:getStopRoutes` → `PlainStopRoutes`/`ConnectingRoute`
  (`Models/StopConnections.swift`), cached per stop (repository ~line 163). No
  backend work needed.

## Approach and alternatives rejected

- **Full merge of the two tabs** — rejected: loses the native `role: .search`
  placement and crams two intents (board vs lookup) into one screen; the dial
  pad earns its own tab.
- **A–Z index rail / scrub gesture on Schedules** — rejected: only works over a
  stable alphabetical sort; the board's soonest-departure sort reshuffles every
  minute and is the more valuable signal.
- **Keep Search's tap-to-map** — rejected: user's own mental model is "jump to
  line details"; a cover preserves the search session (check 24B, close, check
  25) where the tab-jump destroys it; consistency of the tap gesture across
  tabs. Map stays one deliberate tap away via a button in the sheet.

## Phase 1 — implementation steps (commit-sized)

1. **Collapse no-service lines in Schedules.** In `SchedulesView`, partition
   the sorted list where `sortedBySoonest` already sinks them: lines with ≥1
   remaining departure today render as now; the rest fold behind a
   "Not running today (n)" disclosure row at the bottom (`@State` expanded
   flag, collapsed by default). Rows and sort untouched. Respect the flat-button
   / no-looping-animation design rules; entrance reveal on expand is fine.
2. **"View on map" in `RouteSheet`.** New optional `onShowMap: (() -> Void)?`
   callback; render a flat solid-fill button (rounded font, DS tokens) only
   when `source != .map`. `LineDetailView` plumbs it through.
3. **Unify the tap.** `SearchView` result tap presents `LineDetailView` as a
   full-screen cover (same `LineEntry`/selection pattern as Schedules,
   `source: .schedules` ordering) instead of calling `onSelect`. Repurpose
   `AppTabView`'s `onSelect` wiring as the `onShowMap` action: dismiss cover →
   `selectedTab = .map` → `mapVM.selectLine(route)` — from both tabs. Delete
   the now-dead direct-jump path.
4. **Search layout rebalance.**
   - Drop the "Search" large navigation title (inline/none); fix
     `contentMargins`/safe-area so result rows scroll clear instead of
     ghosting under header material.
   - Collapse the dial when the user scrolls results (system-keyboard-style
     interactive dismiss feel); tapping the query bar brings it back; visible
     by default when the query is empty.
   - Tighten dial vertical spacing so the resting layout gives the results
     list meaningfully more height.
5. **Dedupe section chrome.** Extract the duplicated "Favorites"/"All lines"
   header + row-section pattern shared by `SchedulesView` and `SearchView`
   into one component; have `RouteMatching`'s "shared" claim actually be true
   or fix its doc comment.

## Phase 1 status — implemented (2026-08-01, branch `mihai/ios-schedules-search-refocus`)

All five steps committed, each builds clean (`mise run ios:build`). Deviations
from the spec, decided during implementation:

- **Search dropped the whole nav bar**, not just the title — the results
  ScrollView now clips at its own top edge, which kills the ghosting at the
  source (no bar material to scroll under). The X close moved to a compact
  header row (32pt circle, top-trailing).
- **Dial collapse** uses `onScrollPhaseChange` (iOS 18): hides on `.interacting`
  only when the content actually overflows; returns on query-bar tap or when
  the query empties. Slide-down + fade transition.
- **Dial tightened**: keys 54→46pt, gaps 10→8, key font 24→22.
- Bonus dedupe: `FavoritesManager.favoriteIds` for the favourites-first splits.

Sim-tested by the user 2026-08-01; a polish round followed (same branch):

- "View on map" became a floating glass capsule (bottom-trailing, `GlassCapsule`
  in DS: liquid glass on iOS 26, material fallback); map fits the whole
  polyline and the sheet starts at the low detent.
- Search: nav bar and X header removed entirely; top fade under the status bar
  (`scrollClipDisabled` + gradient mask); dial on an eager `Grid` with 0.2s
  ease-out show/hide, chevron dismiss key, query-bar drag with 50%-or-flick
  breakpoint, very light haptics.
- Stop view pushes as a real `navigationDestination` child (native back).
- Map centering is detent-aware (`sheetCoverage`) and re-frames on detent
  change; closing a stop restores the pre-stop framing.
- Settings button ↔ compass/location stack swapped corners on the map.

Phase 1 shipped in PR (branch merged to develop); phase 2 below remains.

## Phase 2 — nearby lines on the board (separate PR, after phase 1)

- Nearest N stops within a radius of the user (from in-memory `allStops`) →
  `getStopRoutes` per stop (cached) → union of `ConnectingRoute.routeId` =
  nearby line set.
- Board shows nearby lines (soonest-first) as the primary section; the
  citywide remainder collapses like the no-service fold. No location / denied
  permission → current citywide behavior unchanged.
- Needs: location plumbing into the Schedules context (map side shipped in
  `ios-user-location.md`), radius choice, and section naming — spec these when
  picking the phase up.

## Edge cases / risks

- **Cover-from-Search regression surface**: the X-close toolbar button and
  `onClose` flow in `SearchView` must still work; nested `LineDetailView`
  recursion (connecting-line chips) must behave identically when the root
  cover originates from Search.
- **`onShowMap` dismissal ordering**: dismiss the cover before switching tabs
  or the cover visually lingers over the map tab.
- **Disclosure count vs sort**: a line crossing its last departure mid-session
  moves from the live section into the fold on the next minute tick — verify
  no jarring animation (numeric/text transitions only where designed).
- **Dial collapse gesture** must not fight vertical result scrolling or the
  horizontal pager inside rows (Search uses `LineCard`, so no pager conflict
  today — keep it that way).
- **Don't regress the map**: `RouteSheet` with `source: .map` renders exactly
  as before (no button, same layout).

## Testing plan

- `mise run ios:build` after each step; user runs the simulator themselves.
- Simulator checklist: Schedules shows live lines + collapsed "Not running
  today" fold that expands/collapses; Search dial hides on scroll and returns
  on query-bar tap; no rows ghost under the header; tapping a line in either
  tab opens the same detail cover; "View on map" lands on the map with the
  line selected and vehicles live; map bus-tap sheet unchanged. Light + dark.

## Open questions

- Restore `.searchable` text filtering on Schedules? Originally specced in the
  shipped `ios-schedules-tab.md` but absent from code; with the shortened
  board + Search tab covering lookup, likely unnecessary — decide during
  review.
- Should Search's empty-query state keep listing all lines, or slim to
  favorites + recents once the tap is unified? (Out of scope unless review
  says otherwise.)
- Phase 2 specifics: radius, "Nearby" section naming, behavior while location
  permission is undetermined.

## Links / dependencies

- Shipped context: `.claude/docs/shipped/ios-schedules-tab.md` (row UI,
  sort-by-soonest), `.claude/docs/shipped/ios-user-location.md` (location
  groundwork), `.claude/docs/shipped/backend-schedules-summary.md`.
- Design contract: repo-root `docs/design.md`, `.claude/docs/design-ios.md`;
  rounded font, flat buttons, numeric text transitions per memory rules.

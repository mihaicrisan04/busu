# iOS tab navigation — map-first, search tab, room for announcements

> **Status:** shipped (merged to develop) · **Updated:** 2026-06-14

## Decided during impl (2026-06-13)

- **Sheet ↔ tab-bar model: "clean map + search-led browse"** (resolves the
  "keep sheets" vs "visible tab bar" tension). Map tab is clean: full map +
  floating search field + persistent tab bar; **no persistent general sheet**.
  Browsing all lines lives in the **SearchSheet** (keypad + results). Tapping a
  bus presents `RouteSheet` as a **system sheet (covers the tab bar — accepted
  for detail mode)**. → answers the open question "does route-detail keep the tab
  bar visible?" → no, detail is a covering system sheet. No custom bottom sheet.
- Favorites move into the SearchSheet's empty-query (browse) state so they aren't
  lost when `HomeSheet` is retired.
- Search is an **action** in the tab bar (raises the SearchSheet); it is not a
  content tab.

## Revised after user review (2026-06-13)

- **Custom floating tab bar, not the system one.** Researched: iOS 26 has **no
  API to shrink the iPhone bottom tab bar below full width** (only iPad
  auto-sizes; `tabBarMinimizeBehavior`/`tabViewBottomAccessory` don't touch
  width). So the system `TabView` is dropped for a **custom compact glass capsule**
  (`FloatingTabBar`) sized to its content, centered at the bottom. Map is a
  selectable tab; Search is an action button. Future Announcements = add a tab
  case + flip `announcementsEnabled`.
- **Search input box removed entirely** — no floating map field, no iOS 26
  `tabViewBottomAccessory`. The only search entry is the Search button in the bar.
- **Keypad letters hardcoded to `B M N P S`** (per user; was derived live). No `-`.
- **Profile button** = simple `person.crop.circle` glyph in a circular **glass**
  button (`.buttonStyle(.glass)` on 26, material circle below), monochrome — no
  accent tint / no translucent-blue cast from the map.
- iOS 26 enhancements from the original step 5 (`tabBarMinimizeBehavior`,
  `tabViewBottomAccessory`) are **no longer used** — the custom bar supersedes them.

## Revised again — back to native (2026-06-13)

User rejected the custom tab bar; wants the **native** iOS 26 tab bar.

- **Native `TabView`**, 2 content tabs + separated search:
  - `Tab("Map", …, value: .map)` → `MapScreen`
  - `Tab("News", …, value: .news)` → `NewsView` (own `NavigationStack`, boilerplate)
  - `Tab("Search", …, value: .search, role: .search)` → `SearchView` — the
    `.search` role pins it bottom-right on iOS 26 (per Apple docs). Picking a line
    sets `selectedTab = .map` + `mapVM.selectLine`. `FloatingTabBar` deleted.
- **Search kept the keypad** (not `.searchable`): `SearchSheet` → `SearchView`
  (tab content, no sheet detents). **Letters centered**; matching is now **fuzzy /
  order-independent** (multiset-subset, so `31M` finds `M31`), ranked exact >
  prefix > anagram > other.
- **Profile button** shrunk (17pt glyph, `controlSize(.small)`), still glass.
- **Map controls added** (overlaps `ios-user-location.md`): `MKCompassButton`
  (`.visible`) + `MKUserTrackingButton`, stacked top-left in `TransitMapView`
  (clear of the profile button). Full location lifecycle stays in that plan.

## Round 4 polish (2026-06-13)

- **Route sheet detents** now `[.height(150), .medium, .large]`, default **medium**
  (binding reset to medium on each new selection). Still X-only dismiss.
- **Haptics**: Settings "Done" + both X buttons (search, route sheet) fire impact.
- **Keypad redesigned iOS-26** (`DialPad`): circular Liquid Glass keys in a
  `GlassEffectContainer` (material circles < iOS 26), letters centered. Same keys
  (B M N P S) + delete. Matching unchanged (fuzzy/order-independent).
- **Search X** moved to top-right (`.topBarTrailing`).
- **Map controls reorganised**: compass + a new **elevation/3D pitch toggle**
  (`UIButton.Configuration.glass()` on 26, toggles camera pitch 0↔55°) top-left;
  **user-tracking button moved bottom-right** and de-styled so iOS 26 gives it
  Liquid Glass automatically.
- **Location now actually prompts**: added `CLLocationManager
  .requestWhenInUseAuthorization()` in the map coordinator (was missing — only
  `showsUserLocation` was set, which doesn't trigger the prompt on its own). Dot +
  recenter work once granted.

## Round 5 corrections (2026-06-13)

- **Keypad reverted** to the rounded-grey-key style (centered letters kept). The
  iOS-26 feel is now a **glass background on the whole keypad panel**: the results
  `ScrollView` sits behind a bottom `safeAreaInset` panel (`panelGlass()` —
  `glassEffect`/material, top-rounded) so the bus list scrolls *under* the pad.
- **Map "elevation" → scale ruler**: replaced the 3D pitch toggle with
  `MKScaleView` (`.visible`), stacked under the compass (top-left, leading-aligned).
- **User-location button = SwiftUI glass**: dropped `MKUserTrackingButton`; added a
  glass circular `location.fill` button in `MapScreen` (bottom-right, matches the
  profile button) driving a `recenterTrigger` → `setUserTrackingMode(.follow)`.

## Round 6 corrections (2026-06-13)

- **Keypad glass panel removed** — `SearchView` back to the plain layout (results /
  divider / queryBar / `DialPad` on grouped background). The rounded-grey keypad is
  the keeper.
- **Scale ruler removed** — `addControls` now adds only the compass (top-left).
- **Location button moved** from bottom-right to **top-left, just below the
  compass** (SwiftUI `overlay(alignment: .topLeading)`, top padding clears the
  ~44pt compass). Same glassy `location.fill` button.

## Round 7 — grouped map controls (2026-06-13 → 14)

- Root cause of the compass/location misalignment: compass was a **UIKit** map
  control while the location button was a **SwiftUI** overlay — different layers.
- `UIGlassContainerEffect` was tried but **only merges custom glass subviews**, so
  with native controls inside it rendered nothing (no container) and skewed the
  layout. Removed.
- **Final (user-chosen): both native MapKit controls in a plain vertical
  `UIStackView`, top-left, same layer → aligned.** Each is its own Liquid Glass
  control on iOS 26; `MKUserTrackingButton` gives the native none/follow/heading
  state and Apple's real compass rose is kept. No single merged capsule (not
  cleanly possible with native controls; matches how Apple Maps shows the compass
  as a separate glass circle). Custom SwiftUI `location.fill` button +
  `recenterTrigger` plumbing removed.

## Round 8 (2026-06-14)

- **Location button now circular glass** to match the compass: `MKUserTrackingButton`
  renders squared, so it's replaced by a custom UIKit `UIButton(.glass())` with
  `cornerStyle = .capsule` (44×44 → circle) that cycles `userTrackingMode`
  none→follow→follow-with-heading and reflects state via its glyph
  (location / location.fill / location.north.line.fill) in `didChange mode`.
- **Keypad keys match the layout background** in every theme — `DialKey` bg is now
  `systemGroupedBackground` (was `systemGray6`, which only coincided with the bg in
  light; dark made the keys stand out).
- **Selected bus = container-in-container**: `VehicleAnnotationView` gained an inset
  `innerView`; on select the outer `circleView` takes the route colour while the
  inner dot stays, framing it with a padded coloured ring (label stays route-colour).
- **Schedules tab scaffolded** (`SchedulesView`, `ContentUnavailableView` placeholder)
  → tab order Map · Schedules · News · Search(role). Real timetable browser later.

## Round 9 (2026-06-14)

- **Selected bus = nested purple shades** (card-style): outer `circleView` = route
  colour, inner `innerView` = `route.lightened(by: 0.32)`, white number, padded ring.
- **Map controls → one SwiftUI glass capsule** (`MapControls.swift`): native
  `MKCompassButton`/`MKUserTrackingButton` can't share a glass surface, so both are
  custom borderless glyphs in a `.glassEffect(in: .capsule)`. Compass needle rotates
  with heading (tap → north); location glyph cycles none/follow/heading. A
  `MapControlsModel` (held as a plain `let` by `TransitMapView`, observed only by the
  cluster) bridges heading (updated on region-idle) + tracking state + the actions.
  **Tradeoff: the compass is now a custom red needle, not the native rose.**
- **Profile button aligned**: cluster (left) + profile (right) now sit in one top
  `HStack` sharing the same `.padding(.top, 8)`, so their tops line up.

## Round 10 (2026-06-14) — reverted the grouping

- **Map controls ungrouped again**: SwiftUI cluster (`MapControls.swift`) removed.
  Back to native `MKCompassButton` (real rose) + the custom `.glass()` circular
  location button in a UIKit `UIStackView` top-left. Top inset set to **8** to match
  the profile button (the earlier alignment complaint). No glass container.
- **Location button fade**: glyph change on tracking-state switch now animates with
  `UIView.transition(.transitionCrossDissolve, 0.2)`.
- **Selected bus shades flipped + thinner ring**: inner = the **actual route colour**,
  outer ring = `route.darkened(by: 0.14)` (subtle, close to the inner), inset reduced
  5→**3** for a smaller-looking border. White number. (`lightened` helper → `darkened`.)
- **Selected bus never clusters**: `VehicleClusterEngine.clusterItems` takes a
  `selectedId`, pulls that vehicle out of the clustering pass and re-adds it as a solo
  dot (shown even if it'd otherwise cull), so the selected bus is never hidden in a bubble.

## Goal

Restructure the app around a map-first `TabView`: the **map is the primary tab**,
a dedicated **search tab** raises a custom dial-a-line keypad in a sheet, and the
structure leaves room for future tabs (**Announcements** — scraped route-change
notices; later **Profile/Account**). Keep the map the hero; minimal chrome.

**Supersedes the home-sheet portion** of `active/ios-route-sheet-redesign.md`
(search-button + favourites carousel). Everything else there stays: route-detail
sheet, schedule timeline, collapsible stops, purple palette, settings.

## Why (intent)

- Announcements are coming (routes change; we'll scrape the notices) → a tab home
  earns its place rather than being chrome.
- A search tab = fast line lookup without crowding the map.
- iOS 26 tab behaviour (floating bar, minimize-on-scroll, bottom accessory) fits a
  map-first app — adopted as enhancement, not foundation.

## Deployment target — decided

Build the **foundation on iOS 17/18 APIs**; treat iOS 26 tab features as
**progressive enhancements behind `#available`** that degrade gracefully. Do **not**
base core navigation on 26-only APIs (avoids maintaining two parallel UIs).

- **Decided: min iOS 18** + iOS 26 niceties where we can — clean `Tab { }` builder,
  avoids the iOS-17 `.tabItem` fork. User mostly tests on iOS 26+, so the 26
  enhancements are the common path in practice but must still degrade on 18.
- **Confirmed: keep sheets.** The bottom sheet stays the primary surface (general
  browse ↔ route detail); tabs/search feed it, they don't replace it.
- iOS 26 enhancements, each wrapped in `if #available(iOS 26, *)` with a no-op
  fallback:
  - `tabBarMinimizeBehavior(.onScrollDown)` — bar gets out of the way.
  - `tabViewBottomAccessory { … }` — a persistent search field above the bar that
    expands into the keypad sheet (the nicest search entry point).
  - `Tab(role: .search)` / `searchToolbarBehavior(.minimizable)` — only if we
    decide to lean on the system search morph (we won't for the custom keypad).
- The **custom keypad sheet is our own SwiftUI** → works on every target and is the
  real search foundation; the 26 bottom-accessory is just a nicer launcher.

## Architecture

```
AppTabView (root TabView)
├── Tab "Map" (primary)         → MapScreen: TransitMapView + bottom sheet
│     • profile button (top-right) → Settings   (already built)
│     • bottom sheet states: general (browse) ↔ route detail (RouteSheet)
├── Tab "Search"                → triggers SearchSheet (custom keypad)
│     • iOS 26: prefer tabViewBottomAccessory entry; else this tab presents it
└── Tab "Announcements" (later) → AnnouncementsScreen (separate plan)
```

- One source of truth stays `MapViewModel` (selection, vehicles, region, schedule).
- The **bottom sheet remains the Map tab's surface** (not global), with two modes:
  - **General** (no selection): the browse list (current `RoutesListView` content
    folds in here) — this is the "general schedule" surface. Map shows all live
    buses; nothing auto-selected.
  - **Route detail**: the existing `RouteSheet` once a bus/line is chosen.

## Core flow

1. Map tab, no selection → map shows all buses; sheet at a low/browse detent
   showing the general (all-lines) list.
2. User opens **Search** (tab or bottom-accessory) → **SearchSheet** rises with the
   **custom keypad focused** for instant entry.
3. Typing filters lines live; picking a line → dismiss keypad, sheet settles to a
   normal detent, map filters to that line's buses, sheet shows the line's general
   schedule — **no bus auto-selected** (user's choice).
4. User taps a bus on the map → sheet transitions to **route detail** (RouteSheet).
5. Close → back to general.

## Custom keypad (DialPad) spec

- Keys: `0–9` **plus** the distinct non-digit characters that actually occur in
  `routes.routeShortName` (Cluj: `M, N, E, A, B, L, …`) — **derived live** from the
  loaded routes so it always matches real data (never hard-coded).
- Layout: a compact grid (digits 3-wide like a phone pad; letter keys in a row/section), delete key, big tap targets, haptics on tap.
- Behaviour: builds a query string; **prefix match** against `routeShortName`;
  results update instantly (a small list/grid of matching line badges above the
  pad). Tap a result → select that line (step 3 above).
- Lives in a sheet with detents; keypad pinned at the bottom, results scroll above.

## Step-by-step — all implemented 2026-06-13 (pending on-device verification)

1. ✅ Min deployment iOS 18 in `project.yml`; regenerated.
2. ✅ `AppTabView` root (Map + Search action-tab + Announcements behind
   `announcementsEnabled` flag). Map+sheets extracted into `MapScreen`;
   `ContentView`/`HomeSheet` retired.
3. ✅ `SearchSheet` + `DialPad` + live prefix results; line pick → `MapViewModel.selectLine`.
4. ✅ Browse list folded into `SearchSheet` empty-query state (favorites row +
   all-lines badge grid); `RoutesListView`/`RoutesViewModel` removed.
5. ✅ iOS 26 enhancements behind `#available`: `tabBarMinimizeBehavior(.onScrollDown)`
   + `tabViewBottomAccessory` search entry (replaces the floating field on 26).
6. ✅ Sheet ↔ tab-bar resolved by the "clean map + search-led" decision above
   (RouteSheet is a covering system sheet in detail mode).

### Built clean; left for verification / polish
- Run on simulator: keypad entry → line select → RouteSheet flow; favorites tap;
  iOS 26 bottom-accessory vs iOS 18 floating field; settings still reachable.
- Possible polish: result list animation on query change; keypad letter grouping;
  whether to keep both the Search tab and the bottom accessory on 26.

## Edge cases / risks

- **Sheet vs tab bar overlap**: the bottom sheet's large detent must sit above the
  tab bar, or (iOS 26) the bar minimizes as the sheet expands. Solve in impl; may
  cap the sheet's max detent or hide the bar in route-detail mode.
- **Two search entry points** (tab + bottom-accessory) must drive the same
  `SearchSheet` state — single source of truth.
- Keypad with no matches / very short queries → sensible empty state.
- Don't regress the existing route-detail/schedule/settings behaviour.

## Open questions

- Does route-detail keep the tab bar visible, or go full-sheet (hide bar)?
- "General schedule" = all-lines browse for v1 (confirmed direction); nearby
  departures later (data-limited, see `ios-route-sheet-redesign.md` Track B).
- Exact keypad layout for the letter keys (single row vs grouped).

## Refs

- `swiftui-expert-skill` `references/latest-apis.md` — iOS 26 `Tab` API,
  `tabViewBottomAccessory`, `tabBarMinimizeBehavior`, `searchToolbarBehavior`.
- Kavsoft SwiftUI tutorials (user's interaction reference).
- supersedes home-sheet part of `active/ios-route-sheet-redesign.md`; relates to
  `ios-user-location.md`, `clerk-auth.md`.

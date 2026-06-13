# iOS tab navigation — map-first, search tab, room for announcements

> **Status:** in-review · **Updated:** 2026-06-13 · **Implement:** next session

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

## Step-by-step (next session)

1. Set min deployment to iOS 18 in `project.yml`; regenerate.
2. `AppTabView` root with Map + Search tabs (+ placeholder Announcements behind a
   flag). Move `ContentView`'s map+sheet into a `MapScreen`.
3. `SearchSheet` + `DialPad` + live results; wire selection through `MapViewModel`.
4. Fold the browse list (`RoutesListView`) into the general sheet mode.
5. iOS 26 enhancements behind `#available` (minimize behaviour, bottom-accessory
   search entry).
6. Resolve sheet ↔ tab-bar layout (see risks).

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

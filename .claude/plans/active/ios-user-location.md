# iOS user location

> **Status:** in-progress (PR #12 open against develop, rebased + builds clean, awaiting simulator test) · **Updated:** 2026-07-26

## Research findings (2026-07-22, code audit) — most of this already shipped

Already built and working: `showsUserLocation = true` (TransitMapView:27),
`NSLocationWhenInUseUsageDescription` in `project.yml:32`, when-in-use request
in the coordinator (`requestLocationAuthorization()`, TransitMapView:143) plus
onboarding's `LocationPrompter`, and a custom recenter/tracking button
(`makeLocationButton(for:)`, TransitMapView:151-181) that cycles
`none → follow → followWithHeading` with glass styling and glyph cross-fades —
keep it, don't swap for `MKUserTrackingButton`.

**Remaining implementation surface:**

1. `LocationService` (`@MainActor @Observable`): `CLServiceSession(authorization:
   .whenInUse)` + stored `Task` over `CLLocationUpdate.liveUpdates()`; filter
   fixes (`horizontalAccuracy` 0..<100m, staleness >15s); cancel Task/session
   when the map tab isn't active. Only needed for launch-centering, denial
   diagnostics, and future nearby — the blue dot + follow work without it.
   Consider consolidating the two existing `CLLocationManager`s onto it.
2. Denial recovery: watch `authorizationDenied(Globally)` / `.denied/.restricted`;
   one-time inline hint + `openSettingsURLString` deep link. Missing entirely today.
3. Launch centering (open question answered): **keep the Cluj overview**
   (MapViewModel:86, 46.7712/23.6236 span 0.05) as default; optionally gentle
   auto-center only if authorized AND fix is inside a Cluj bounding box, via the
   existing `center(on:)`/`shouldCenter` path (`setRegion(animated:)`).

**Smoothness/risk notes:** per-tick annotation glide never touches the camera —
independent of follow, no conflict. `regionDidChangeAnimated` re-clusters on a
0.18s debounce during follow — watch CPU but low risk. `setRegion` while
`userTrackingMode == .follow` silently cancels tracking — center *before*
enabling follow, never auto-enable follow at launch.

## Goal

Show the user's live location on the map and use it to centre / follow + feed
"nearby" later. **No saved places** (home/work/custom) — explicitly out of scope
for this app.

## Scope

- **In:** live location blue dot, permission flow + recovery, a recenter/track
  button, optionally centre on the user at launch, foundation for nearby features.
- **Out:** saved places, location search-to-save — not wanted.

## Pieces / steps

1. **Info.plist key** — `NSLocationWhenInUseUsageDescription` (with a specific
   reason string) via `apps/ios/project.yml`; regenerate.
   - **Quick win:** the map already sets `showsUserLocation = true`, so once the key
     exists `MKMapView` shows the blue dot and triggers the system prompt — minimal
     change, immediate result.
2. **Permission + lifecycle** (per the `mapkit` skill):
   - request **when-in-use**; on iOS 18+ hold a `CLServiceSession(authorization:
     .whenInUse)`; consume `CLLocationUpdate.liveUpdates()` in a stored `Task`;
     cancel when not needed; reject inaccurate/stale fixes.
   - handle `.denied` / `.restricted` / globally-off with a visible recovery path
     (a one-time inline hint + Settings deep link) — never silently spin.
3. **Recenter / tracking button** — a small map control to centre/follow the user
   (`MKUserTrackingButton` wired through the `UIViewRepresentable`, or a custom
   button toggling `userTrackingMode`). Place it as a map control, clear of the
   top-right profile button (compass is already hidden).
4. **Use it** — optionally centre on the user at first launch when authorized
   (instead of the hardcoded Cluj centre); nearby departures later (data-limited,
   see `ios-route-sheet-redesign.md` Track B).

## Edge cases / risks

- Denied → app stays fully usable (manual pan + search); show a one-time hint, not
  a wall.
- Simulator has no real fix → use a simulated location for testing.
- Battery → cancel the updates `Task` when not actively needed.
- When-in-use only (no background need until/unless arrival alerts exist).

## Testing

- Simulator with a simulated location; allow + deny flows + Settings deep link;
  recenter button; cold launch with/without authorization.

## Open questions

- Centre on the user at launch, or keep the Cluj overview and only centre on the
  recenter tap?

## Refs

- `mapkit` skill — `references/mapkit-corelocation-patterns.md` (CLLocationUpdate,
  CLServiceSession, privacy keys, denial handling); `MapUserLocationButton` /
  `MKUserTrackingButton`.
- ties to: `ios-tab-navigation.md` (nearby later), `ios-onboarding.md` (location
  primer).

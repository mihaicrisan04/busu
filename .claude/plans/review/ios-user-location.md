# iOS user location

> **Status:** in-review · **Updated:** 2026-06-13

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

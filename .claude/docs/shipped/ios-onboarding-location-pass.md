# iOS onboarding: intentional location ask

> **Status:** done, merged to develop 2026-09-25 · **Updated:** 2026-09-25

Shipped scope: steps 1, 3, 4 plus a 450ms delay before finishing after the
system alert so the overlay fade is visible. Step 2 (payoff scene) was built,
tested on device and dropped: Mihai preferred the original static beacon.

## Goal

Make the first-run location permission a deliberate moment instead of a
surprise. Today the primer page (page 4 of `OnboardingView`) is defeated: the
map mounts under the onboarding overlay at launch and fires the real system
prompt itself, so the iOS alert pops over the welcome page and by the time the
user reaches the primer the CTA already reads "Get started".

## Context

- `apps/ios/Sources/Views/OnboardingView.swift` — 4 pages, `LocationPrompter`
  (own `CLLocationManager`) fires `requestWhenInUseAuthorization()` on the CTA.
- `apps/ios/Sources/BusuApp.swift` — `AppTabView` is always mounted; onboarding
  is an opaque overlay while `@AppStorage("onboarded")` is false.
- `apps/ios/Sources/Views/TransitMapView.swift:150` — `requestLocationAuthorization()`
  called from `makeUIView`, prompts whenever status is `.notDetermined`.
- `apps/ios/Sources/Views/MapScreen.swift:70` — `location.start()` on appear;
  `LocationService.start()` opens `CLServiceSession(authorization: .whenInUse)`,
  which also prompts when undetermined.
- `apps/ios/Sources/Views/MapScreen.swift:90` — `autoCenterIfAppropriate` zooms
  once per launch on the first good fix inside Cluj (`mapVM.didAutoCenterOnUser`).
- `apps/ios/Sources/Views/SettingsView.swift` — Debug section already has
  "Replay onboarding" (resets the flag).
- Kavsoft reference: "iOS Style Permission Animation" (Feb 2026) rehearses the
  system dialog with a keyframe mock before the real ask. We adapt: show the
  *payoff* (you on the map, nearest rides) rather than a fake alert.

## Approach

1. **Single owner for the ask.** Onboarding is the only place that prompts
   during first run. The map never prompts while onboarding is showing:
   - remove `requestLocationAuthorization()` from `TransitMapView.makeUIView`
     and the coordinator; `LocationService` (the `CLServiceSession`) is the
     map's only authorization path afterwards.
   - `MapScreen` reads `@AppStorage("onboarded")` and starts `LocationService`
     only when `onboarded` is true (onAppear + onChange), so the session is
     created right after onboarding finishes and never before.
2. **Payoff animation on the location page.** Replace the static
   `LocationBeacon` with a one-shot "you on the map" scene, played once when the
   page becomes active (no loop, Reduce Motion => fade only):
   - a rounded map-ish card (flat `cardInterior` surface, faint grid or
     street-like strokes in `systemGray5`) with the user dot dropping in at the
     centre (blue dot with white ring, MapKit look) plus its two static halos in
     `Color.forRouteType(0)`;
   - then two or three `MapVehicleChip`s reveal in distance order around it,
     each with a small "2 min" / "5 min" caption, using the existing `reveal`
     stagger.
   - CTA reads "Enable location" from the start, but the CTA is disabled and
     dimmed for the duration of the scene (~1.2s) so the tap follows the story.
3. **The grant lands somewhere.** After allow, `finish()` fades the overlay and
   `MapScreen` starts `LocationService`; `autoCenterIfAppropriate` already zooms
   to the user on the first fix. Nothing extra needed beyond step 1's ordering.
4. **Debug: re-trigger the prompt.** iOS gives no API to reset an app's
   authorization. Debug section gets a "Reset location permission" row that
   explains the two real paths and deep-links to Settings: on device the user
   toggles Busu to "Never" then "Ask Next Time", or reinstalls the app; on the
   simulator `xcrun simctl privacy booted reset location com.mihaicrisan.busucluj.dev`.
   Keep "Replay onboarding" as-is; when the permission is already determined the
   primer still plays and the CTA reads "Get started" (existing behavior).

Rejected: mock iOS alert (copies system UI, brittle across iOS versions);
contextual ask only on the locate button (loses the immediate nearby payoff);
merging pages 2+3 (out of scope, separate decision).

## Steps

1. `TransitMapView`: delete `requestLocationAuthorization` + call site.
   `MapScreen`: gate `location.start()` on `onboarded`.
2. `OnboardingView`: `LocationScene` replaces `LocationBeacon`; CTA disabled
   during the scene.
3. `SettingsView` Debug: "Reset location permission" row (opens Settings,
   footer text with the simulator command).
4. `mise run ios:format`, `mise run ios:build`.

## Edge cases / risks

- Replay onboarding after grant: page 4 still plays the scene, CTA "Get started".
- Denied at first run: "Maybe later"/deny both finish; map's locate button keeps
  the Settings recovery alert.
- `HomeInferenceService.requestAlwaysAuthorization()` is a separate, later
  upgrade ask; untouched.
- Removing the map's own prompt means a user who skipped onboarding before
  page 4 never sees the system prompt until they tap the locate button. That
  button already handles `.notDetermined`? Verify; if it only handles denied,
  make it call `LocationService`-side request (CLServiceSession already
  prompts when the map is visible, so it will prompt on map appear post-skip).

## Testing

- Simulator: `xcrun simctl privacy booted reset location com.mihaicrisan.busucluj.dev`,
  delete app, fresh launch: no alert until page 4 CTA; allow -> map centred on
  simulated location with dot. Deny -> map usable, locate button alert.
- Device (Mihai's iPhone 13): install Debug build via `xcodebuild -destination
  'id=00008110-000429041A05801E'` + `xcrun devicectl device install app`.
- Reduce Motion on; both themes.

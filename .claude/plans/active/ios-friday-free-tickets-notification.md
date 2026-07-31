# Friday free-tickets notification (Vinerea Verde)

> **Status:** in-progress (implemented on `mihai/vinerea-verde-notification`, PR #17 — awaiting Mihai's device pass) · **Updated:** 2026-07-31

## Goal

On Fridays, remind the user that public transport in Cluj-Napoca is free
(Vinerea Verde) — ideally the moment they leave home, when it's actionable.
Fully on-device: local notifications + Core Location. No push server, no APNs,
no backend.

**Decisions locked (2026-07-31):** home is *inferred* via visit monitoring
(no setup); scheduled Friday 07:30 fallback so notification-only users still
get the reminder; opt-in via a Settings toggle.

## Architecture

Two triggers, one notification, delivered by whichever fires first:

```
                    ┌── CLVisit departure from learned home ──┐
Friday 05:00–12:00 ─┤                                         ├─▶ 1 notification / Friday
                    └── UNCalendarNotificationTrigger 07:30 ──┘
```

- **Leave-home path** needs Always location. `CLLocationManager.
  startMonitoringVisits()` (delegate API — visits have no modern async
  replacement as of iOS 18) relaunches the terminated app on each visit
  transition; we check "Friday morning + departure + from home cluster" and
  fire an immediate local notification, then cancel today's pending 07:30.
- **Fallback path** needs only notification permission: repeating
  `UNCalendarNotificationTrigger(weekday: 6, hour: 7, minute: 30)`.
- Once-per-Friday guard: `UserDefaults` stamp `friday.lastFired = yyyy-MM-dd`
  checked by both paths.

## New files

### 1. `Sources/Services/NotificationService.swift`
`@MainActor final class NotificationService` (no state to observe; static-ish
service used by settings + visit handler):
- `requestProvisionalAuthorization()` — `.provisional` on first toggle-on
  (delivers quietly, no dialog); `openSettingsIfDenied()` helper for the row.
- `scheduleFridayFallback()` / `cancelFridayFallback()` — one repeating
  calendar request, identifier `"vinerea-verde-fallback"`.
- `fireLeaveHomeNow()` — immediate request (nil trigger) + removes today's
  pending fallback via `removePendingNotificationRequests` and stamps the
  guard.
- Copy (via String Catalog once localization lands):
  - title: `Vinerea Verde 🌿`
  - body: `Buses, trams and trolleybuses are free in Cluj today.`

### 2. `Sources/Services/HomeInferenceService.swift`
`final class HomeInferenceService: NSObject, CLLocationManagerDelegate`
(NOT MainActor — delegate callbacks arrive on a background thread at relaunch):
- Owns its own `CLLocationManager` (separate from `LocationService`'s map
  session — visits API is delegate-based and must exist at launch to receive
  relaunch events).
- `start()` — called from app launch *only when the toggle is on*:
  `allowsBackgroundLocationUpdates` not needed (visits exempt);
  `startMonitoringVisits()`.
- `locationManager(_:didVisit:)` — append to the visit log, re-score home,
  and if `visit.departureDate != .distantFuture` (a departure) →
  `FridayTrigger.evaluate(visit:home:)`.
- **Visit log**: `[VisitRecord]` (coordinate, arrival, departure) as JSON in
  Application Support, rolling 6-week window, pruned on write.
- **Home scoring** (pure, unit-testable, in the same file):
  `static func inferHome(from: [VisitRecord]) -> Home?` — grid-cluster visits
  (~150 m cells, merging adjacent), score each cluster by *overnight hours*
  (overlap of each visit interval with 00:00–06:00 local), home = top cluster
  if it has ≥ 3 overnight stays and ≥ 2× the runner-up's score
  (confidence gate — below it we return nil and the fallback carries the
  feature). `struct Home { coordinate, radius }`, persisted in UserDefaults.
- `isDeparture(from home:)` — visit coordinate within `home.radius + 100 m`.

### 3. `Sources/Services/FridayTrigger.swift`
Small pure helper, unit-testable:
- `static func shouldFire(now: Date, calendar: Calendar, lastFired: String?) -> Bool`
  — Friday in Europe/Bucharest, 05:00–12:00 window, not already fired today.
- Called by the visit path; the 07:30 fallback needs no code at delivery time
  (iOS delivers it; the once-per-Friday guard for it is handled by
  `fireLeaveHomeNow` cancelling it pre-delivery — if both somehow race, worst
  case is a duplicate quiet notification, accepted).

### 4. `Sources/AppDelegate.swift`
The app currently has no delegate; visits relaunch requires one:
- `@UIApplicationDelegateAdaptor(AppDelegate.self)` added in `BusuApp`.
- `application(_:didFinishLaunchingWithOptions:)` — if
  `launchOptions[.location] != nil` OR the toggle is on, start
  `HomeInferenceService.shared` immediately (must re-create the manager in
  the same launch to receive the pending visit event).

## Modified files

### `Sources/Views/SettingsView.swift` — notifications section
- Replace the disabled placeholder section with:
  - **`Friday free-ride reminder`** — real toggle
    (`@AppStorage("fridayReminder")`). On → request provisional notif
    auth + schedule fallback + pre-prompt sheet explaining the leave-home
    upgrade ("Want it right when you leave home?") with a button that
    requests Always location (`CLServiceSession(authorization: .always)` /
    `requestAlwaysAuthorization` on the inference manager); declining keeps
    time-only mode. Off → cancel fallback + stop visit monitoring.
  - **`Arrival alerts`** — stays as the disabled "coming soon" row.
- Footer states the modes honestly: "Delivered when you leave home on Friday
  morning, or at 7:30 if location isn't allowed."
- DEBUG section gains **`Simulate Friday departure`** — calls the exact
  visit-handler path with a synthetic visit at the learned home (or forces
  fire if none) so the full chain is testable without waiting for Friday.

### `apps/ios/project.yml` — Info keys (then `mise run ios:generate`)
```yaml
INFOPLIST_KEY_NSLocationAlwaysAndWhenInUseUsageDescription: "With Always access, Busu can notice when you leave home on Friday mornings and remind you that public transport is free that day. Location is processed on your device only."
```
(When-in-use key already present. No background mode needed — visit
monitoring relaunches are exempt from `UIBackgroundModes`.)

### `Sources/BusuApp.swift`
- `@UIApplicationDelegateAdaptor` wiring; on `scenePhase == .active` also
  re-sync the fallback schedule (covers the "toggle on, then permission
  revoked in iOS Settings" drift — re-read auth status and degrade).

## Commit plan

1. `NotificationService` + settings toggle + fallback scheduling (feature
   works time-only end-to-end) — includes project.yml Info key, generate.
2. `HomeInferenceService` + `FridayTrigger` + AppDelegate wiring + visit log
   + home scoring with unit tests (adds the first test target to project.yml).
3. Settings pre-prompt/upgrade flow + DEBUG simulate button + degradation
   matrix polish.
4. `mise run check`, `ios:format`, device pass.

## Permission / degradation matrix

| Notif auth | Always loc | Behaviour |
|---|---|---|
| none/denied | any | toggle turns itself off, row hints to iOS Settings |
| provisional/full | denied or not asked | fallback 07:30 only |
| provisional/full | granted | leave-home + fallback safety net |

## Edge cases & risks
- Home inference wrong / low confidence → silently time-only (no "your home
  is X" UI anywhere, so wrong guesses have no visible failure mode).
- Leaves home Friday 13:00 → nothing (window closed, 07:30 already covered).
- Away from Cluj: guard `LocationService.isInCluj(visit.coordinate)` on the
  visit path; the 07:30 fallback stays (can't know where the user is at
  delivery — accepted).
- Vinerea Verde policy could change — v1 hardcodes; kill-switch = app update
  (a Convex remote flag is a cheap v1.1 if needed).
- App Review: Always prompt is user-initiated from an explanatory sheet, and
  the purpose string says exactly what/why/on-device — standard approval
  pattern.
- Visit events can be laggy (minutes after leaving) — acceptable for this
  use; if testing shows it's too slow, add a `CLCircularRegion` exit fence
  around the learned home (region monitoring also relaunches the app).

## Testing plan
- Unit: home scoring (synthetic logs — commuter, shift worker, two homes,
  <3 nights), `FridayTrigger.shouldFire` (tz, window edges, guard).
- Device (Mihai): toggle on → check quiet 07:30 delivery next Friday with
  location declined; grant Always → DEBUG simulate button fires immediately
  and cancels the pending fallback; real-Friday soak.
- Build verification per commit: `mise run ios:build`.

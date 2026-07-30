# Friday free-tickets notification (Vinerea Verde)

> **Status:** in-review (shaped 2026-07-31, decisions locked) · **Updated:** 2026-07-31

## Goal

On Fridays, remind the user that public transport in Cluj-Napoca is free
(Vinerea Verde) — ideally at the moment they leave home, when the reminder is
actually actionable, not at an arbitrary hour. v1 notification feature for the
App Store release.

**Decisions locked (2026-07-31):**
- **Home is inferred**, not user-set: `CLVisit` monitoring learns where the
  phone spends nights. Zero setup friction.
- **Time fallback**: if leave-detection can't run (permission denied, no
  Always-location, no movement), a scheduled Friday-morning local notification
  (07:30) fires instead — every opted-in user gets the reminder.
- Everything is **on-device**: `UNUserNotificationCenter` local notifications +
  Core Location. No push server, no backend, no APNs infra for v1.

## Context — current state

- No notification code at all; `SettingsView.swift` has a disabled "Arrival
  alerts" placeholder toggle (separate future feature — leave it).
- Location: `LocationService` (When-In-Use) used for the map blue dot.
- No `NSLocationAlwaysAndWhenInUseUsageDescription` in `project.yml` Info keys
  yet; no privacy-manifest entries for visits.

## Approach

Two cooperating triggers, both purely local:

1. **Leave-home trigger (primary).** `CLLocationManager.startMonitoringVisits()`
   runs continuously (it's ultra-low-power, cell-tower grade). A lightweight
   on-device model of "home": cluster visit coordinates; the cluster that
   accumulates the most overnight hours (arrivals before ~04:00 / departures
   after ~06:00, spanning the night) is home. Persist the home centroid +
   confidence in UserDefaults. On a **visit departure event** from the home
   cluster on a Friday (Europe/Bucharest) between 05:00–12:00 → fire the local
   notification immediately and cancel that day's fallback.
2. **Scheduled fallback.** A repeating `UNCalendarNotificationTrigger`
   (weekday = Friday, 07:30). When the leave-trigger fires first, it removes
   the pending fallback for that day and re-schedules for next week. If
   Always-location was denied, the fallback is simply the only trigger.

Copy (draft): title "Vinerea Verde 🌿" body "Buses, trams and trolleys are free
in Cluj today — leave the car home." (final copy pass during implementation;
Romanian localisation when the app localises).

Why visits over a geofence exit region: visit monitoring needs no known center
up front (we're inferring home from it anyway), wakes the app from terminated,
and is the lowest-power API Apple offers. A `CLCircularRegion` exit fence
around the learned centroid can be added later for snappier detection if visit
departures prove too laggy in testing.

Alternatives rejected:
- user-set home pin (friction, most users skip setup)
- server push (needs APNs + backend scheduling + device tokens for something a
  local trigger does better offline)

## Implementation steps (commit-sized)

1. **Notification plumbing**: `NotificationService` — permission request
   (provisional first, so the reminder lands quietly without a scary prompt;
   escalate to full alert permission from the settings toggle), schedule/cancel
   the Friday 07:30 fallback, fire the immediate leave-home notification.
   Settings section "Notifications": real toggle "Friday free-ride reminder"
   (replaces nothing — sits above the still-disabled Arrival alerts row).
2. **Visit monitoring + home inference**: `HomeInferenceService` —
   `startMonitoringVisits()`, visit log (rolling ~6 weeks, UserDefaults/JSON),
   overnight-cluster home scoring, exposes `isDepartureFromHome(_ visit:)`.
   Unit-testable pure scoring function.
3. **Wire the trigger**: app delegate / background launch path handles visit
   events from terminated state; Friday-window check (Europe/Bucharest);
   fire + cancel fallback; once-per-Friday guard (UserDefaults date stamp).
4. **Permissions + privacy**: `project.yml` Info keys
   (`NSLocationAlwaysAndWhenInUseUsageDescription` with honest copy about the
   Friday reminder), upgrade flow When-In-Use → Always only when the toggle is
   turned on (with a pre-prompt explaining why), privacy manifest + App Store
   privacy label updates. Graceful degradation matrix: no notif permission →
   toggle off; notif only → fallback only; notif + Always → full behaviour.
5. **Verify**: `mise run ios:build`; device testing by Mihai (visits don't
   simulate well — simulator can inject location but not overnight patterns;
   ship a DEBUG-only "simulate Friday departure" button in the debug settings
   section to exercise the full path).

## Edge cases / risks

- **Friday window**: only fire 05:00–12:00; leaving home at 20:00 Friday gets
  nothing (day's mostly over); once-per-Friday guard.
- **Vinerea Verde policy changes/pauses**: the program is a city-hall policy —
  hardcode for v1 but keep the copy generic enough, and note a kill-switch:
  worst case ship an app update; a Convex-backed remote flag is a cheap v1.1.
- **Home inference wrong** (shift workers, students moving): confidence
  threshold — below it, behave as fallback-only. No user-visible "your home is
  X" UI, so a wrong guess degrades silently to the 07:30 notification.
- **Always-permission optics**: App Review wants clear justification — the
  purpose string and the pre-prompt must say exactly what it's for; feature is
  opt-in via the toggle, so location upgrade is user-initiated.
- **Provisional notifications** land in Notification Center silently — good
  for a weekly reminder, no permission dialog on first run.

## Testing plan

- Unit-test home scoring with synthetic visit logs (night patterns, shift
  worker, two-homes).
- Device: debug trigger button; real-world soak = one actual Friday.
- Verify fallback: deny location, toggle on, check Friday 07:30 delivery.

## Open questions (for implementation review)

- Exact copy + Romanian version.
- Whether to also suppress the notification when the phone is already outside
  Cluj county (CLVisit coordinate check — probably yes, one guard clause).

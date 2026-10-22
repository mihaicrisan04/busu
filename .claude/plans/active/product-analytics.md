# Product analytics + error tracking — PostHog + Sentry

> **Status:** in-progress (keys + dashboards live; awaiting simulator check, privacy page, prod deploy) · **Updated:** 2026-10-20

## Goal

Know whether Busu is worth continuing: do people come back, what do they use it
for, and does the live data actually reach them. PostHog answers the first two,
Sentry the third (crashes, failed data paths, a dead Tranzy sync).

## Decisions

- **2026-10-18: analytics ship now, not with the Pro update** — reverses the
  2026-08-02 "no analytics in v1" call. Without usage data there's no way to
  judge whether to keep investing. The App Store "Data Not Collected" label goes.
- **Scope: iOS + backend sync jobs.** Android gets the same set when it ships.
- **Full event set** (below), not the retention-only stub.
- **One opt-out toggle covers both** — Settings → Privacy → "Share anonymous
  usage data", default on. Off = PostHog `optOut()` + `SentrySDK.close()`;
  `setting_changed share_usage_data` is sent while tracking is on (after
  opting in, before opting out).
- **Anonymous only.** PostHog `personProfiles: .never`, no identify, no session
  replay, no screen autocapture, `disableGeoIp` (no IP-derived location; the
  project also discards IPs). Sentry `sendDefaultPii = false`, no
  screenshots / view hierarchy. Location never leaves the device.
- **Keys live in `project.yml`** (`BUSU_POSTHOG_KEY`, `BUSU_SENTRY_DSN`) next to
  `BUSU_CONVEX_URL` — both are public, write-only client keys. Debug and release
  report to the same projects, tagged `environment` = development|production.
- **Backend: hand-rolled Sentry envelope client** (`convex/sentry.ts`) — the
  self-hosted Convex has no Sentry log-stream integration, and the SDKs assume
  Node/browser globals. Two things only: exceptions and cron check-ins.
- MCPs: `posthog` + `sentry` pinned in `plugbay.toml` (personal account).

## Events (iOS — `Models/AnalyticsEvent.swift`)

| Event | Properties | Fired from | Answers |
|---|---|---|---|
| Application Installed / Opened / Backgrounded | — | PostHog autocapture | DAU/WAU, D1/D7/D30 retention, sessions |
| `onboarding_completed` | `location_granted` | `OnboardingView.finish` | activation |
| `tab_viewed` | `tab` | `AppTabView` | feature mix |
| `line_viewed` | `line`, `from` (map\|schedules), `live_bus` | `RouteSheet.onAppear` | core value: which lines, live vs timetable |
| `stop_viewed` | `from` (line\|map_station) | `RouteSheet`, `StationArrivalsSheet` | stop-centric usage |
| `search_line_selected` | `query`, `line` | `SearchView` card tap | search → line |
| `search_no_results` | `query` | `SearchView` (2 s debounce) | missing / misnamed lines |
| `favorite_added` / `favorite_removed` | `line` | `FavoritesManager` | commuter lock-in |
| `buy_ticket_tapped` | `method` (sms\|24pay), `line` | `BuyTicketsSection` | monetization / partner signal |
| `friday_reminder_toggled` / `friday_reminder_opened` | `enabled` | notification settings, `AppDelegate` | does Vinerea Verde earn its keep |
| `setting_changed` | `setting`, `value` | `SettingsView` | which knobs matter |
| `feedback_tapped` | — | `SettingsView` | support load |

## Errors + performance

- **iOS (Sentry)**: crashes, app hangs, watchdog kills, release health (default
  SDK). Non-fatals via `Telemetry.report(error, context)` at every former
  `print("❌ …")` site (vehicle/arrivals subscriptions, bundle/schedule/stops
  fetches, SwiftData sync + caches) — once per context per launch so an offline
  retry loop can't burn the quota. `tracesSampleRate = 1.0` for app start +
  a custom **"first buses on map"** transaction (subscription start → first
  non-empty vehicles).
- **Backend**: every Tranzy/CTP sync action is wrapped in `syncJob(name, …)`:
  exceptions → Sentry event (throttled 30 min per job, still rethrown); the six
  static jobs check in to a Sentry **cron monitor** after each run, with the
  monitor auto-created from `syncSchedules.ts` (`monitor_config` upsert).
  Realtime jobs (vehicles/trips) only report errors — they run only while a
  client is active, so a missed-run alert would be noise. `fetchVehicles` also
  reports **"no fresh positions"** during 03–20 UTC (Tranzy answering 200 with
  frozen data empties the map silently).

## Remaining steps

1. [x] Sentry projects `busu-ios` + `busu-backend` in org `mihais-org-c0` (EU
   ingest), iOS DSN in `project.yml`. [x] PostHog EU project "Busu Cluj"
   (id 310607) key in `BUSU_POSTHOG_KEY`.
2. [x] Dev Convex: `SENTRY_DSN` + `SENTRY_ENVIRONMENT=development`, pushed;
   `sync-routes` monitor self-created with an ok check-in. [x] Prod Convex:
   `SENTRY_DSN` set (environment defaults to production); inert until this
   branch's backend is deployed to prod.
3. [ ] Sentry → Settings → Debug Files → add the **App Store Connect** source so
   dSYMs for TestFlight/App Store builds are pulled automatically (no build phase).
4. [x] PostHog: test-account filter `environment is_not development` (default
   on), timezone Europe/Bucharest; dashboard "Busu: is it worth continuing?"
   (project home) — DAU/WAU, weekly retention, activation funnel, feature reach,
   top lines, no-result searches, ticket taps, location grant, favourites,
   opt-outs. Tiles are empty until the first events land.
5. [x] Sentry alerts: each project's default "high priority issues" email rule
   (covers new errors and cron failures/misses). [ ] After the first production
   event (prod backend deploy), scope both rules to `environment = production`;
   Sentry rejects an environment it hasn't seen yet.
6. [x] Privacy: update `busu-cluj.app/privacy` (RO+EN, copy done 2026-10-22 on `mihai/release-prep`, needs `landing:deploy`) — PostHog (EU) + Sentry,
   what's collected, the opt-out. App Store labels: Usage Data → Product
   Interaction; Search History (line-number search text); Diagnostics → Crash, Performance, Other — all *not linked*, *not
   tracking*. Re-check the archive privacy report (both SDKs ship manifests).
   Open question: declare **Device ID** (random install id)? Apple scopes it to
   device-level ids; app-scoped random UUIDs are commonly not declared.
7. [ ] Verify on simulator: events in PostHog live view, a forced error in
   Sentry, toggle off → no further events.

## Testing

- `mise run ios:build` (passes), `mise run check` + `bun run test` in
  `packages/backend` (pass).
- Backend envelope: run `tranzy/routes:fetchRoutes` on **dev** after setting the
  DSN → cron monitor `sync-routes` appears in Sentry with an OK check-in.

## Refs

- `review/app-store-release-checklist.md` (labels, privacy policy, manifest)
- `backlog/monetization.md` (ticket taps feed the Pro / partner case)

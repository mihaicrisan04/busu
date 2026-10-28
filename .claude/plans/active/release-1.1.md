# Release 1.1.0 (iOS + Android)

> **Status:** in-progress (all feature PRs merged, QA'd on device by Mihai; version bump PR open, tag + TestFlight next) · **Updated:** 2026-10-28

## Goal

Ship the first feature update after v1.0.0 (live 2026-10-26) on both apps, through one repeatable path: PRs → QA on `main` → version bump → tag → tester builds → store submission. Every step below is a checkbox, so the release can be resumed cold.

## Scope

| PR | What | State |
|---|---|---|
| #79 | locate zooms to street level, clustering off at street level, bigger stops | merged |
| #80 | favourite star next to the timetable title, no-timetable lines keep it | merged |
| #81 | app language in Settings | merged |
| #82 | plans: next-release triage, states, app status gate, multi-city parked | merged |
| #83 | designed loading / empty / night / offline states, skeletons, illustrations, debug developer tools, Vinerea Verde pill, day-off timetable state | merged |
| #84 | app status gate: forced update + maintenance (`busu-cluj.app/status.json`, runbook `docs/app-status.md`, skill `app-status`) | merged |
| #85–#88 | backend: native sync crons + health, Convex history cap, CI deploys, Better Stack heartbeat (additive, 1.0.0-compatible) | merged |
| #90 | post-v1 UI bugs (timetable minutes, connection chip, RO Settings labels, "Next bus" over 24pay) + "Next bus" hidden on day-off days, both apps (`mihai/release-1.1-fixes`) | merged |

**Decided (Mihai, 2026-10-28):** the post-v1 UI bugs from `backlog/ios-post-release-ui-bugs.md` go into 1.1 (accessibility text sizes and the website items stay in the backlog), and "Next bus" hides on days the line doesn't run.

**Backend:** #85–#88 merged on 2026-10-28: native sync crons with health, Convex history cap, CI deploys, a Better Stack heartbeat. The schema changes are additive (`shapeCatalog`, `syncHealth`, an optional `activatedAt`) and no app-facing query changed, so 1.0.0 stays compatible.

## Process (in order)

1. **Feature PRs merged** into `main` (squash), each with verification in its body.
2. **QA pass on `main`.** Done 2026-10-28: Mihai checked the integrated build (main + #84 + #90) on his iPhone; Android on the emulator. iPhone via `mise run ios:device`, Android via emulator (and a real device if available). Use Settings → Developer (debug):
   - [ ] State gallery: every state, RO/EN, light/dark
   - [ ] Force live status: loading / offline / night on the map and in the station sheets
   - [ ] Hold loading: skeletons on Schedules (scrolls), arrivals, stops, search
   - [ ] Force empty: no arrivals, no favourites, no timetable, the day-off state
   - [ ] App gate overrides: update required + maintenance screens
   - [ ] Vinerea Verde pill: shown by the dev button; real Friday behaviour (once, after buses load)
   - [ ] Real flows: locate zoom and clustering at a terminus, favourite and unfavourite from the timetable, language switch both ways, airplane mode
   - [ ] Day-off state: "Next bus" is hidden on a day the line doesn't run
   - [ ] Fixed bugs: timetable minutes on dense hours, connection chips on the stop rail, Settings fully Romanian, "Next bus" clear of 24pay
   - [ ] Release build sanity: no Developer section
3. **Version bump PR:** `chore(release): 1.1.0` bumps `MARKETING_VERSION` (`apps/ios/project.yml`) and `versionName` (`apps/android/app/build.gradle.kts`) together.
4. **Cut the release:** `release/1.1` from the bump commit, tag `v1.1.0`, push both. *Needs Mihai's go.*
5. **Landing:** `status.json` deployed with `minVersion` 1.0.0 and maintenance off, before any 1.1 build reaches users (`mise run landing:deploy`). *Needs Mihai's go.*
6. **iOS tester build:** from a checkout of the tag, run `mise run ios:archive`. It uploads to App Store Connect and Sentry dSYMs; build number = commit count. Then TestFlight internal group with "What to Test" (below). *Upload needs Mihai's go.*
7. **Android tester build:** `mise run android:bundle` from the tag (needs `keystore.properties`), then Play Console internal testing. Play access is still blocked on the account (`review/google-play-release.md`); until then, share the debug or release APK directly.
8. **Store metadata** (`backlog/ios-next-submission.md`):
   - [ ] App Review contact email → `mihai@busu-cluj.app`, phone filled
   - [ ] TestFlight feedback email
   - [ ] What's New (RO + EN, below)
   - [ ] Screenshots that show the favourite star re-rendered (`mise run store:render`), `assets/app-store/listing.md` updated
   - [ ] Phased release: 7 days
9. **Submit** for review: iOS, and Android when Play is ready.
10. **After release:** move shipped plans to `.claude/docs/shipped/`, update `release-track-status` memory, close the release in this file.

## Release notes

Final copy for App Store Connect also lives in `assets/app-store/listing.md` → "Version 1.1 release".

**EN**

- Tap the location button and the map zooms right to your street. Buses near you show up one by one instead of in bubbles.
- Stops are bigger and easier to tap.
- The favourite star now sits next to the timetable.
- Pick the app language in Settings.
- Clear screens when there's nothing to show: no buses coming, no timetable, buses asleep at night ("the first one leaves at 05:12"), or no connection.
- When a line doesn't run on a given day, Busu tells you which days it does.
- On Fridays, a quick reminder that public transport in Cluj is free (Vinerea Verde).
- Timetables line up neatly, even in the busiest hours.

**RO**

- Apasă pe butonul de localizare și harta te duce direct pe strada ta. Autobuzele din jur apar separat, nu grupate.
- Stațiile sunt mai mari și mai ușor de atins.
- Steaua de favorite stă acum lângă orar.
- Poți alege limba aplicației din Setări.
- Ecrane clare când n-ai ce vedea: nu vine niciun autobuz, linia n-are orar, autobuzele dorm noaptea („primul pleacă la 05:12”) sau n-ai conexiune.
- Când o linie nu circulă într-o zi, îți spun în ce zile circulă.
- Vinerea îți amintesc că transportul public din Cluj e gratuit (Vinerea Verde).
- Orarele stau aliniate, chiar și la orele aglomerate.
- Setările sunt acum complet în română.

**TestFlight "What to Test":** the list above, plus the debug-only notes don't apply (TestFlight builds are Release). Ask testers for: locate zoom feel, clustering at a busy stop, empty states at night or offline.

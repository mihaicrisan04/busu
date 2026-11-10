# e2e — AGENTS.md

Three Maestro smoke flows, shared by the iOS and Android apps: a fresh install reaches the map (`launch`), dialling a line opens it (`search`), the schedules tab lists the lines (`schedules`). They catch a PR that breaks one of those, nothing more. Scope, CI design and history: BUSU-104.

## Run

```bash
mise run e2e:ios        # builds, installs on the busu-dev simulator, runs the flows
mise run e2e:android    # the same on the running busu emulator (mise run android:emulator)
```

A failed run leaves the screenshot of the failing step, a recording per flow and `report.xml` in `e2e/results/<platform>` (gitignored; CI uploads it as an artifact). Maestro is pinned in `mise.toml`; no Maestro Cloud.

## How it stays deterministic

- The flows launch the Debug app with `e2eFixtures: true`. The app then answers every backend call from `fixtures/backend.json` (`E2EFixtures` in both apps), skips `status.json` and keeps telemetry off. Release builds carry none of it.
- `fixtures/backend.json` is real wire JSON from dev, cut down to lines 25, 101 and 24B, with timetables that run all day. After a backend contract change, re-record it: `bun e2e/record-fixtures.ts`. Both apps' unit tests decode the file, so a stale one fails there first.
- CI has no Mapbox token, so the Android app runs there on an empty map (the map composable returns early): `launch` on Android proves the app starts and the tabs are up, not that Mapbox draws. iOS draws its MapKit map.
- Every flow starts with `subflows/fresh-install.yaml` (cleared install, through onboarding), so order doesn't matter.

## Rules

- Three flows at most. A fourth only when a UI bug reached Mihai that a flow would have caught.
- Select by id, never by copy: the ids are the same strings on both platforms (`accessibilityIdentifier` in SwiftUI, `testTag` in Compose). Adding one means adding it to both apps.
- Assert what matters (the line's data is on screen), not just that a screen appeared. Never assert on live vehicles or the clock.
- A flow that flakes twice in a week is fixed or deleted. In CI a failed run is retried once and says so in a warning.

| id | where |
|---|---|
| `onboarding_continue` | the CTA on every onboarding page |
| `map_screen`, `tab_map`, `tab_schedules`, `tab_search` | the map and the three tabs |
| `search_key_<key>` | dial-pad keys that type a character |
| `line_card_<shortName>` | a line in the search results |
| `line_detail` | the line opened from search or schedules |
| `schedules_list`, `schedule_row_<shortName>` | the schedules tab and its rows |

# Busu Cluj

Real-time public transport for Cluj-Napoca: live bus, tram and trolleybus positions from the Tranzy API (GTFS) and CTP timetables, on native iOS and Android apps and at [busu-cluj.app](https://busu-cluj.app).

## Monorepo

| path | what |
|---|---|
| `apps/ios` | SwiftUI app (XcodeGen, no Xcode needed day to day) |
| `apps/android` | Kotlin + Jetpack Compose app |
| `apps/landing` | Astro landing site and `/orar` timetables |
| `apps/composer` | App Store screenshots and social posts, rendered with Playwright |
| `packages/backend` | Convex backend, self-hosted (`infra/`) |
| `packages/history` | ETA history store: DuckDB on mihais-box, Parquet to R2 |

## Quickstart

```bash
mise install                 # toolchain: bun, xcodegen, JDK 21, swift tooling, asc
bun install                  # JS workspaces
bun dev                      # landing dev server + convex dev against the dev backend
mise run ios:build           # iOS app for the simulator
mise run android:build       # Android debug APK
```

`AGENTS.md` is the map for working in this repo: every area, its rules and how to verify a change.

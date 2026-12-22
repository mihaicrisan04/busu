# apps/android — AGENTS.md

Kotlin + Jetpack Compose + Mapbox, pure Gradle (no package.json). Dependency versions live in `gradle/libs.versions.toml`. Same product as iOS: a feature or fix here usually needs its iOS twin, and the other way round.

## Verify

```bash
mise run android:build     # debug APK: run after every change
mise run android:lint      # lint (debug), gates CI
mise run android:test      # unit tests
mise run android:shots     # draws the screens into build/shots, no emulator; add a screen name for just that one
bun scripts/check-permissions.ts android   # merged manifest vs docs/compliance/permissions.json (after android:build)
bun scripts/check-strings.ts               # RO/EN strings (also part of `mise run check`)
```

- Only ever use the committed wrapper through `mise run android:*`. The project JDK is `temurin-21` from `mise.toml`; a system Gradle or a newer JDK breaks AGP.
- SDK at `~/Library/Android/sdk` (`ANDROID_HOME` is set by mise). `mise run android:emulator` boots the `busu` AVD, `mise run android:run` installs and launches on it. When to launch: `verify-busu` skill ("Pick the surface").
- `android:shots` draws the app's own screens from made-up data on the JVM (Robolectric's native graphics), clock pinned and no backend: `build/shots/<screen>-<state>-<light|dark>-<ro|en>.png`. The same code draws the same bytes, so for a before/after pair copy the folder, change the code and run it again. A new picture is one `Shot` in `app/src/shots/.../Shots.kt` over the data in `ShotData.kt`; a composable that reads the time does it through `LocalClock`, so it can be pinned. Only this task compiles `src/shots`: after changing a screen's parameters run it, CI won't notice. The first run downloads Android's own framework jar (about 200 MB). No map: that needs a real device.
- The map needs `MAPBOX_ACCESS_TOKEN` from `local.properties` (gitignored, secret: never read it) or the environment; `mise run worktree:setup` copies `local.properties` from the main checkout into a new worktree. Without it debug builds show a blank map and release builds fail. A blank map is a config problem, not a code one.
- Release AAB: `mise run android:bundle` (needs `keystore.properties`, and the NDK pinned as `ndkVersion` in `app/build.gradle.kts`: `sdkmanager "ndk;<version>"`; without it AGP ships the native libs unstripped and Play gets no debug symbols). `mise run android:upload` builds it and releases it on Play internal testing; on GitHub, `android-play.yml` runs it for every `vX.Y.Z` tag (keys and secrets: `release` skill). Play submission: `release` skill.

## Layout

- `app/src/main/kotlin/com/mihaicrisan/busucluj/design`: tokens (`Tokens.kt`, `TransitPalette.kt`), theme (`Theme.kt`) and shared components. Never hardcode a value that has a token.
- `feature/`, `map/`, `data/`, `notifications/`, `telemetry/`: screens, the Mapbox map, Convex data, reminders, Sentry/PostHog.
- Home screen icons (BUSU-60): one `activity-alias` per `plus/AppIcon` entry, exactly one enabled, all opening `LauncherActivity`, which hands over to `MainActivity` and finishes. Intent filters other than LAUNCHER go on `MainActivity`; a task started straight from an alias closes when the icon changes.
- `app/src/main/res/values/strings_*.xml` (EN) and `values-ro/strings_*.xml` (RO): every string in both.
- Busu+ (BUSU-59): `plus/` (`PlusAccess` with the gift date, `PaywallScheduler`, `PlusStore`, the only file that imports RevenueCat; key `REVENUECAT_KEY` per build type in `app/build.gradle.kts`), `feature/plus/` (paywall). Dev tools: debug Settings → Developer → Busu+ paywall (`src/debug/.../devtools/PlusDebug.kt`).
- Dev tools live in `src/debug/.../devtools/` (`DeveloperPage.kt` is the page behind Settings → Developer); `src/release/.../devtools/DevTools.kt` stubs every entry point, so a new debug hook needs its release twin there.
- `widget/`: Glance home screen widgets, locked after the gift for non-buyers. `live/`: the live station or bus notification, a special-use foreground service (`LiveWatchService`) whose Play declaration lives in `docs/play-store/listing.md`.

## UI rules

Read `docs/design.md` (brand contract) before UI work. Same rules as iOS (`apps/ios/AGENTS.md`), translated to Material 3:

- Tonal surfaces and hairlines instead of iOS glass. Text on purple must keep contrast in dark mode (dark text on light purple: the dark scheme's `onPrimary` is the tone's ink).
- CTAs are flat solid fills; no gradients, glows or lit edges on buttons. No looping decorative motion. Live numbers animate when they change. Map markers glide on every data tick.
- Intern (rounded; OFL in `licenses/`) for type, with the roles that opt out defined in `Theme.kt`.

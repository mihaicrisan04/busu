# Busu Android

Use the committed wrapper via mise with Temurin 21. System Gradle or newer JDKs break AGP. Run `mise run android:build` after changes, then `mise run android:lint`, `mise run android:test`, `bun scripts/check-permissions.ts android` and `bun scripts/check-strings.ts`. Follow `verify-busu` for runtime checks and `release` for Play.

- Missing `MAPBOX_ACCESS_TOKEN` causes blank debug maps and release failures. Worktree setup copies local.properties. Keep it closed.
- Keep one launcher alias per AppIcon and exactly one enabled. Route aliases through LauncherActivity to MainActivity so changing icons doesn't close the task. Put other intent filters on MainActivity.
- Keep RevenueCat imports in PlusStore. Mirror debug entry points in release DevTools stubs. Keep the LiveWatchService special-use declaration in `docs/play-store/listing.md`.
- Pair English and Romanian resources. Follow `docs/design.md` using tokens, Intern and Theme.kt exceptions. Use Material tonal surfaces, hairlines and dark-mode onPrimary for purple contrast. Solid CTAs, no glows, gradients or decorative loops. Animate changed numbers and glide markers on each data tick.

## Static checks

- `android:shots` draws the app's own screens from made-up data on the JVM (Robolectric's native graphics), clock pinned and no backend: `build/shots/<screen>-<state>-<light|dark>-<ro|en>.png`. The same code draws the same bytes, so for a before/after pair copy the folder, change the code and run it again. A new picture is one `Shot` in `app/src/shots/.../Shots.kt` over the data in `ShotData.kt`; a composable that reads the time does it through `LocalClock`, so it can be pinned. Only this task compiles `src/shots`: after changing a screen's parameters run it, CI won't notice. The first run downloads Android's own framework jar (about 200 MB). No map: that needs a real device.

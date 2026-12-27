# Busu iOS

Edit `project.yml` and let XcodeGen regenerate the project. Xcode Cloud needs three tracked exceptions inside Busu.xcodeproj. Include their diffs with project or dependency changes.

- `xcshareddata/xcschemes/Busu.xcscheme`
- `xcshareddata/xcodecloud/manifest.json`
- `project.xcworkspace/xcshareddata/swiftpm/Package.resolved`

Run `mise run ios:build` after changes, `mise run ios:test` for unit tests and `mise run ios:format` before committing Swift. While iterating run only the suites you touch, e.g. `mise run ios:test CountdownTests MapPathTests`, then everything once before the PR. Runs wait for the simulator by themselves, so never poll for other `xcodebuild` processes. Check strings and permissions with `bun scripts/check-strings.ts` and `bun scripts/check-permissions.ts ios`. Use `verify-busu` for runtime checks and `mise run ios:device` for the paired phone. Inspect Xcode Cloud's PR tests before merging because the check only runs on iOS changes.

## UI rules

Read `docs/design.md` and `.claude/docs/design-ios.md`. Use DesignSystem and TransitPalette tokens, rounded system type including bold, native sheets, opaque pinned headers and glass only on floating controls. Keep CTAs solid, litCard rims on cards, no glows or decorative loops. Respect reduced motion. Roll live values with `contentTransition(.numericText())`. Glide vehicle markers on every data tick.

## Data

Read `.claude/docs/transit-data-model.md` before model or service changes. Use `@ConvexInt` and `@ConvexFloat` for query results and `Double` arguments for `v.number()` (see `ios-dev-loop`). Keep RevenueCat imports in PlusStore. Widgets share the app group and Shared sources. See release step 6 for signing.

## Static checks

- `ios:shots` draws the app's own views from made-up data, clock pinned and no backend, on its own "Busu Shots" simulator: `.build/shots/<screen>-<state>-<light|dark>-<ro|en>.png`. The same code draws the same bytes, so for a before/after pair copy the folder, change the code and run it again. A new picture is one `Shot` in `Tests/Shots/Shots.swift` over the data in `ShotData.swift`; a view that reads the time does it through `AppClock`, so it can be pinned. No map: that needs a real device.
- Builds only use the versions in `Package.resolved` and fail when `project.yml` asks for others: run `ios:packages`, then commit the `Package.resolved` diff. Every worktree on the same `Package.resolved` shares one package folder in `~/Library/Caches/busu-spm`, so call `scripts/xcodebuild.sh` instead of `xcodebuild` for a custom build.

Use `mise run ios:packages` for manifest changes. Add `--update` only for intentional upgrades of all packages.

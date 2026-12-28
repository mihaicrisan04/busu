# Busu — iOS app

Native SwiftUI app. The `.xcodeproj` is **gitignored and generated** from `project.yml` with XcodeGen — edit `project.yml`, never the project file.

## Xcode-free workflow

Day-to-day development happens in your editor + terminal. Xcode is only for Instruments, animation polish, and the occasional signing fight.

```bash
mise install            # once: xcodegen, xcbeautify, swiftformat, swiftlint
xcodebuild -downloadPlatform iOS   # once per Xcode update: simulator runtime
mise run ios:generate   # project.yml -> Busu.xcodeproj
mise run ios:build      # regenerate + build for the simulator, pretty output
mise run ios:test       # unit tests on a dedicated "Busu Tests" simulator; name suites to run only those
mise run ios:run        # build + install + launch on the busu-dev simulator
mise run ios:packages   # after a package change in project.yml (--update: newest versions)
mise run ios:lsp        # configure xcode-build-server for editor autocomplete
```

Useful raw commands:

```bash
xcrun simctl list devices available            # what simulators exist
xcrun simctl launch --console-pty busu-dev com.mihaicrisan.busucluj.dev   # the app's print() output
```

## Build configurations

iOS has no runtime environment to read, so everything environment-specific is
decided at build time. Two configurations, each installing as its own app:

| | Debug | Release |
|---|---|---|
| Bundle id | `com.mihaicrisan.busucluj.dev` | `com.mihaicrisan.busucluj` |
| Home screen | Busu Dev | Busu |
| App icon | `AppIconDev` (teal) | `AppIcon` (purple) |
| Backend | `api.dev.busu-cluj.app` | `api.busu-cluj.app` |
| Debug settings section | shown | compiled out |

Distinct bundle ids are what let the dev app sit **alongside** a TestFlight or
App Store install rather than replacing it, each with its own `UserDefaults`,
SwiftData store and keychain.

Two mechanisms, for two different jobs:

- **Values** (backend URL, URL scheme, PostHog, Sentry and RevenueCat keys) are
  build settings in `project.yml`, per configuration where they differ,
  substituted into Info.plist and read back through `AppConfig`. Adding a configuration needs no
  Swift changes.
- **Code that must not ship** (the Settings debug section) is wrapped in
  `#if DEBUG`, so it is absent from the release binary. A runtime flag would
  still ship the code and leave it reachable.

The icon is picked by `ASSETCATALOG_COMPILER_APPICON_NAME` per configuration, so
the dev icon never reaches a release bundle. `AppIconDev.appiconset` currently
holds a **placeholder** derived from the production mark on a flat teal — drop
real art over `ios-default.png` / `ios-dark.png` / `ios-tinted.png` at 1024×1024
and nothing else needs touching.

The icons people can switch to in Settings → App icon (`AppIconDark`,
`AppIconGreen`, `AppIconGold`) are alternates of both configurations, named in
`ASSETCATALOG_COMPILER_ALTERNATE_APPICON_NAMES` and listed in
`Sources/Models/AppIcon.swift`. "Purple" is the build's own icon, so on a Debug
build it puts the teal dev icon back.

TestFlight uploads are Release builds, so `DEBUG` is off there too. To get the
debug tools on TestFlight, add a third configuration with its own
`SWIFT_ACTIVE_COMPILATION_CONDITIONS` and test for `#if DEBUG || BETA`.

The Release bundle id locked when the first build reached App Store Connect.

## Editor setup

- **VS Code / Cursor**: install the recommended extensions (SweetPad + CodeLLDB, see `.vscode/extensions.json`). SweetPad gives build/run/debug/simulator pickers and generates `buildServer.json` for SourceKit-LSP autocomplete.
- **Agents**: rules and the verify loop are in `AGENTS.md` next to this file; screenshots and UI driving go through T3 Code's device tools (`verify-busu` skill).

## Hot reload

Off. [Inject](https://github.com/krzysztofzablocki/Inject) needs `-Xlinker -interposable`, which breaks ConvexMobile's Rust FFI at launch (see the note in `project.yml`).

## Dependencies

- [ConvexMobile](https://github.com/get-convex/convex-swift) — Convex client (queries/subscriptions/mutations)
- [PostHog](https://github.com/PostHog/posthog-ios): product analytics
- [Sentry](https://github.com/getsentry/sentry-cocoa): crash and error reports
- [RevenueCat](https://github.com/RevenueCat/purchases-ios-spm): Busu+ purchases
- Accounts are deferred (BUSU-10)

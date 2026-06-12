# Busu — iOS app

Native SwiftUI app. The `.xcodeproj` is **gitignored and generated** from `project.yml` with XcodeGen — edit `project.yml`, never the project file.

## Xcode-free workflow

Day-to-day development happens in your editor + terminal. Xcode is only for Instruments, animation polish, and the occasional signing fight.

```bash
mise install            # once: xcodegen, xcbeautify, swiftformat, swiftlint
xcodebuild -downloadPlatform iOS   # once per Xcode update: simulator runtime
mise run ios:generate   # project.yml -> Busu.xcodeproj
mise run ios:build      # build for simulator, pretty output
mise run ios:run        # build + install + launch on iPhone 17 simulator
mise run ios:lsp        # configure xcode-build-server for editor autocomplete
```

Useful raw commands:

```bash
xcrun simctl list devices available            # what simulators exist
xcrun simctl io booted screenshot /tmp/s.png   # screenshot the running app
xcrun simctl spawn booted log stream --predicate 'subsystem == "com.mihaicrisan.busucluj"'
```

## Editor setup

- **VS Code / Cursor**: install the recommended extensions (SweetPad + CodeLLDB, see `.vscode/extensions.json`). SweetPad gives build/run/debug/simulator pickers and generates `buildServer.json` for SourceKit-LSP autocomplete.
- **Claude Code**: `.mcp.json` at the repo root wires up XcodeBuildMCP for builds, simulator control, and UI automation.

## Hot reload

Debug builds link with `-Xlinker -interposable`, so [Inject](https://github.com/krzysztofzablocki/Inject) + the InjectionIII app give SwiftUI hot reload from any editor once the Inject package is added.

## Dependencies

- [ConvexMobile](https://github.com/get-convex/convex-swift) — Convex client (queries/subscriptions/mutations)
- Clerk iOS + clerk-convex-swift land with the auth plan (`.claude/plans/backlog/clerk-auth.md`)

# Stack decisions — June 12, 2026

Research-backed choices made when scaffolding the repo. Revisit if the ecosystem shifts.

## Monorepo

- **bun** as package manager + workspaces (`apps/*`, `packages/*`); **turborepo** for task orchestration; **biome** for JS/TS lint+format (no eslint/prettier).
- **mise** pins the whole toolchain (bun, xcodegen, xcbeautify, swiftformat, swiftlint) and hosts the iOS task runner.

## Auth: Clerk

- Clerk iOS SDK hit **v1 in Feb 2026** (split into ClerkKit core + ClerkKitUI prebuilt views).
- Official **clerk-convex-swift** library bridges Clerk sessions into `ConvexClientWithAuth` (ClerkConvexAuthProvider). Activate the Convex integration in the Clerk dashboard.
- Convex side: `auth.config.ts` with `CLERK_JWT_ISSUER_DOMAIN` + `applicationID: "convex"` (already scaffolded).
- Web (landing/admin): `ConvexProviderWithClerk` from `convex/react-clerk`.
- Refs: https://clerk.com/docs/ios/reference/native-mobile/integrations/convex · https://docs.convex.dev/auth/clerk

## Monetization: native StoreKit 2 (rail decided 2026-07-31, strategy 2026-08-01)

- **StoreKit 2 one-time "Pro" unlock (29.99 RON), no Polar/Stripe.** No user accounts needed — entitlements ride the Apple ID via on-device `Transaction.currentEntitlements`, restore is automatic, zero backend.
- Sequencing: v1 ships **fully free** (non-trader DSA, unlimited favourites); Pro arrives in a later update with additive features only (widgets, cosmetics, then Live Activities + arrival alerts). Optional supporter yearly later if demand shows.
- Polar/Stripe rejected for v1: external payments would force user accounts + web checkout for a purely in-app product. Revisit only if web checkout ever matters — the Convex components (`@convex-dev/polar`, Stripe) still exist.
- Full decision + roadmap: BUSU-16.

## iOS without Xcode

- **XcodeGen** over Tuist — flat YAML, instant generation, ideal for agent edits; Tuist only pays off for large modular apps. `.xcodeproj` is gitignored.
- **SweetPad** (VS Code/Cursor extension) + **xcode-build-server** for SourceKit-LSP autocomplete.
- **xcodebuild | xcbeautify** + `xcrun simctl` for the headless build/run loop (wrapped in mise tasks).
- **T3 Code device tools** (`device_open` → `agent-device`) for simulator and emulator UI: screenshots, taps, recordings. This is the only way agents drive the apps (`verify-busu` skill).
- **XcodeBuildMCP** (Sentry-maintained, routed through `plugbay.toml`): still available for builds, but not used for UI automation since 2026-11-17.
- **Inject/InjectionIII** for SwiftUI hot reload (debug linker flags already set in project.yml).
- Xcode 26.3+ ships an official MCP bridge (`xcrun mcpbridge`) worth evaluating.

## Source project being ported

`/Users/mihai/dev/UBB/Semester5/ma/crud-project-mihaicrisan04` — branch `origin/native` is the reference (SwiftUI app in `native/Busu/`, Convex backend in `server/`). Architecture docs worth rereading during ports: `ARCHITECTURE_DEEP_DIVE.md`, `SWIFTDATA_PLAN.md`, `server/convex/ARCHITECTURE.md`, `CRONS_EXPLAINED.md`.

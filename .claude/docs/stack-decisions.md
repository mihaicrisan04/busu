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

## Monetization: Busu+ through RevenueCat (decided 2026-10-30, backend joins 2026-11-04)

- **Busu+ subscriptions (yearly, monthly) and a lifetime purchase, sold by the stores through RevenueCat.** No Stripe/Polar: Apple and Google stay merchant of record, and web checkout would force accounts. No accounts: RevenueCat's anonymous app user id, restore through the store. Strategy, prices and the launch gift: BUSU-16.
- **Apps:** only `PlusStore` imports the RevenueCat SDK (iOS BUSU-57, Android BUSU-59), so swapping to native StoreKit 2 / Play Billing stays a one-file change. `PlusAccess` is pure and decides lifetime / subscribed / gift / free from the store state and `Plus.giftEndsAt`.
- **Backend (since 2026-11-04):** Convex knows who has Busu+, for monitoring and to gate server-side features (Live Activity pushes, later learned ETAs) after the gift. RevenueCat webhooks land on `POST /revenuecat/webhook` (`convex/plus/webhook.ts`, `REVENUECAT_WEBHOOK_AUTH`), every event once in `plusEvents`, current state in `plusCustomers`, daily counts in `plusDaily`. `plusAccess` (`convex/plus/access.ts`) answers from webhook state, else the gift (`PLUS.giftEndsAt` in `convex/plus/config.ts`), else a cached RevenueCat REST lookup (`REVENUECAT_SECRET_KEY`). Without the keys everyone has the gift, then free. `plus/stats:overview` is the monitoring view.
- Superseded: the 2026-07-31 one-time StoreKit 2 "Pro" unlock with zero backend.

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

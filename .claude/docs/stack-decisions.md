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

## Monetization: leaning Polar, decision pending

- Both have official Convex components now: `@convex-dev/polar` and the Stripe component (https://www.convex.dev/components).
- **Polar**: merchant of record — handles EU VAT/global tax compliance (relevant: RO-based seller), subscription state synced into Convex tables, customer portal. Best for indie/single-product subscriptions.
- **Stripe**: more control (checkout, dunning, trials, per-seat), but you own tax compliance.
- **iOS caveat**: digital subscriptions consumed in-app still generally require StoreKit 2 (or RevenueCat) under App Store rules; external-purchase links are allowed in the US post-Epic ruling and in the EU under DMA terms, but UX/compliance varies. Likely end state: Polar for web checkout + StoreKit 2 for in-app, entitlements unified in a Convex `subscriptions`/`entitlements` table.
- Full discussion: `.claude/plans/backlog/monetization.md`.

## iOS without Xcode

- **XcodeGen** over Tuist — flat YAML, instant generation, ideal for agent edits; Tuist only pays off for large modular apps. `.xcodeproj` is gitignored.
- **SweetPad** (VS Code/Cursor extension) + **xcode-build-server** for SourceKit-LSP autocomplete.
- **xcodebuild | xcbeautify** + `xcrun simctl` for the headless build/run loop (wrapped in mise tasks).
- **XcodeBuildMCP** (Sentry-maintained, `.mcp.json`) for Claude Code: builds, simulator control, UI automation; uses AXe under the hood.
- **Inject/InjectionIII** for SwiftUI hot reload (debug linker flags already set in project.yml).
- Xcode 26.3+ ships an official MCP bridge (`xcrun mcpbridge`) worth evaluating.

## Source project being ported

`/Users/mihai/dev/UBB/Semester5/ma/crud-project-mihaicrisan04` — branch `origin/native` is the reference (SwiftUI app in `native/Busu/`, Convex backend in `server/`). Architecture docs worth rereading during ports: `ARCHITECTURE_DEEP_DIVE.md`, `SWIFTDATA_PLAN.md`, `server/convex/ARCHITECTURE.md`, `CRONS_EXPLAINED.md`.

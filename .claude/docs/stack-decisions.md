# Stack decisions

The choices that are live, most made when the repo was scaffolded (2026-06-12). Revisit if the ecosystem shifts.

## Monorepo

- **bun** as package manager + workspaces (`apps/*`, `packages/*`); **turborepo** for task orchestration; **biome** for JS/TS lint+format (no eslint/prettier).
- **mise** pins the whole toolchain (bun, xcodegen, xcbeautify, swiftformat, swiftlint, the Android JDK) and hosts every task (`mise tasks`).

## Accounts: none

No sign-in. Clerk was the planned choice and is deferred (BUSU-10); nothing in the apps or backend uses it today.

## Monetization: Busu+ through RevenueCat (decided 2026-10-30, backend joins 2026-11-04)

- **Busu+ subscriptions (yearly, monthly) and a lifetime purchase, sold by the stores through RevenueCat.** No Stripe/Polar: Apple and Google stay merchant of record, and web checkout would force accounts. No accounts: RevenueCat's anonymous app user id, restore through the store. Strategy, prices and the launch gift: BUSU-16.
- **Apps:** only `PlusStore` imports the RevenueCat SDK (iOS BUSU-57, Android BUSU-59), so swapping to native StoreKit 2 / Play Billing stays a one-file change. `PlusAccess` is pure and decides lifetime / subscribed / gift / free from the store state and `Plus.giftEndsAt`.
- **Backend (since 2026-11-04):** Convex knows who has Busu+, for monitoring and to gate server-side features (Live Activity pushes, later learned ETAs) after the gift. RevenueCat webhooks land on `POST /revenuecat/webhook` (`convex/plus/webhook.ts`, `REVENUECAT_WEBHOOK_AUTH`), every event once in `plusEvents`, current state in `plusCustomers`, daily counts in `plusDaily`. `convex/plus/access.ts` answers from webhook state, else the gift (`PLUS.giftEndsAt` in `convex/plus/config.ts`), else a cached RevenueCat REST lookup (`REVENUECAT_SECRET_KEY`). Without the keys everyone has the gift, then free. `plus/stats:overview` is the monitoring view.
- Superseded: the 2026-07-31 one-time StoreKit 2 "Pro" unlock with zero backend.

## iOS without Xcode

- **XcodeGen** over Tuist — flat YAML, instant generation, ideal for agent edits; Tuist only pays off for large modular apps. `.xcodeproj` is gitignored.
- **SweetPad** (VS Code/Cursor extension) + **xcode-build-server** for SourceKit-LSP autocomplete.
- **xcodebuild | xcbeautify** + `xcrun simctl` for the headless build/run loop (wrapped in mise tasks).
- **T3 Code device tools** (`device_open` → `agent-device`) for simulator and emulator UI: screenshots, taps, recordings. This is the only way agents drive the apps (`verify-busu` skill).
- **XcodeBuildMCP** (Sentry-maintained, routed through `plugbay.toml`): still available for builds, but not used for UI automation since 2026-11-17.

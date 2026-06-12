# Clerk auth across iOS + Convex (+ web later)

> **Status:** needs-shaping · **Updated:** 2026-06-12

## Goal

Replace the device-UUID model with real accounts via Clerk, end-to-end: iOS sign-in, Convex identity, favorites tied to users.

## Pieces

- Clerk app (dashboard): create, enable Apple/Google sign-in, **activate the Convex integration** (issues the JWT template)
- Convex: `auth.config.ts` already scaffolded; set `CLERK_JWT_ISSUER_DOMAIN` on the deployment; add a `users` table + `ctx.auth.getUserIdentity()` helpers
- iOS: `clerk-ios` SDK v1 (ClerkKit + ClerkKitUI) + official `clerk-convex-swift` — `ConvexClientWithAuth` with `ClerkConvexAuthProvider`; add both via project.yml packages
- favorites migration: deviceId → userId; merge anonymous favorites into the account on first sign-in, keep anonymous read-only mode working without an account
- landing/admin later: `ConvexProviderWithClerk` (convex/react-clerk)

## Open questions

- require sign-in at all for v1, or anonymous-first with optional account sync?
- Apple sign-in mandatory for App Store if other socials are offered — include from day one

## Refs

- https://clerk.com/docs/ios/reference/native-mobile/integrations/convex
- https://docs.convex.dev/auth/clerk
- stack decision: `.claude/docs/stack-decisions.md`

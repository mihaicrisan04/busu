# Busu Cluj

Real-time public transport tracking for Cluj-Napoca — live bus/tram/trolleybus positions from the Tranzy API (GTFS), on a native iOS app.

## Monorepo

| path | what |
|---|---|
| `apps/ios` | native SwiftUI app (XcodeGen, Xcode-free workflow) |
| `apps/landing` | Next.js landing page |
| `packages/backend` | Convex backend (real-time data, auth via Clerk) |
| `apps/admin` | (future) Next.js admin dashboard over Convex |

## Quickstart

```bash
mise install                 # toolchain: bun, xcodegen, xcbeautify, swift tooling
bun install                  # JS workspaces
bun dev                      # turbo: landing + convex dev servers
mise run ios:generate && mise run ios:run   # iOS app on the simulator
```

See `CLAUDE.md` and `.claude/` for the way of working (plans, skills, conventions).

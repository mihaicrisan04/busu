# @busu/backend

Convex backend for Busu Cluj — GTFS transit data synced from the [Tranzy API](https://tranzy.ai), served to the iOS app and web clients with real-time subscriptions.

## Setup

```bash
bun install            # from repo root
cd packages/backend
bunx convex dev        # first run: creates/links the Convex deployment
```

## Environment (Convex deployment env, not local .env)

```bash
bunx convex env set TRANZY_API_BASE_URL https://api.tranzy.ai/v1/opendata
bunx convex env set TRANZY_API_KEY <key>
bunx convex env set TRANZY_AGENCY_ID 2
bunx convex env set CLERK_JWT_ISSUER_DOMAIN <https://....clerk.accounts.dev>
```

## Status

Scaffold only: schema + Clerk auth config. The sync layer (tranzy/ actions, upsert mutations, crons, queries) is ported from the source project per `.claude/plans/backlog/port-transit-backend.md`.

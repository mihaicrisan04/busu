# Admin dashboard (future)

> **Status:** needs-shaping · **Updated:** 2026-06-12

## Goal

`apps/admin` — Next.js app over the same Convex deployment: browse GTFS tables, sync health (cron last-run, per-entity inserted/updated stats), user/subscription overview once Clerk + monetization land.

## Notes

- auth: ConvexProviderWithClerk, gate by Clerk org/role
- the upsert mutations in the backend already return `{ inserted, updated }` — persist these as sync-run logs so the dashboard has history
- shadcn/ui is the obvious component kit (vercel:shadcn skill exists)
- not started on purpose; revisit after backend + iOS ports ship

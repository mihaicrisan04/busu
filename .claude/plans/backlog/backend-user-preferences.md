# Backend user preferences

> **Status:** needs-shaping · **Updated:** 2026-06-13

## Goal

Move user settings — appearance, map options, notification prefs, `onboarded`
flag, favourites — from local `@AppStorage`/SwiftData to a Convex-backed per-user
store, synced across devices. Powers the Settings scaffold built in
`ios-route-sheet-redesign.md`.

## Depends on

- **accounts** (`clerk-auth.md`) — preferences key off `userId`. Until accounts
  land, keep everything local (`@AppStorage` / SwiftData) and migrate on first
  sign-in (same merge story as favourites: deviceId → userId).

## Likely shape

- `userPreferences` table keyed by `userId`; one document per user, fields per
  setting (or a small typed JSON blob).
- Convex query + mutation; iOS reads/writes with a local cache + optimistic update.
- decide per-setting whether it's **server-synced** (favourites, notification
  prefs) or **device-local** (appearance/theme often makes sense to keep
  per-device).

## Open questions

- which settings sync vs stay device-local?
- cross-device conflict resolution (last-write-wins is probably fine).

## Refs

- `ios-route-sheet-redesign.md` (Settings scaffold + appearance via `@AppStorage`).
- `clerk-auth.md` (favourites deviceId → userId migration to mirror).

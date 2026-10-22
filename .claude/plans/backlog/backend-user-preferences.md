# Backend user preferences

> **Status:** in-progress (first slice shipped; rest needs-shaping, blocked-on clerk-auth) · **Updated:** 2026-06-19

## Goal

Move user settings — appearance, map options, notification prefs, `onboarded`
flag, favourites — from local `@AppStorage`/SwiftData to a Convex-backed per-user
store, synced across devices. Powers the Settings scaffold built in
`ios-route-sheet-redesign.md`.

## Shipped (2026-06-19)

First slice landed: the Convex store + the finished Settings screen, with the
map "Detailed bus markers" toggle as the first synced setting.

- **Convex** — `userPreferences` table (`packages/backend/convex/schema.ts`),
  keyed by `deviceId` today (same anonymous model as `favorites`), with a
  **reserved `clerkUserId` column + `by_clerk_user` index** for the auth
  migration. `userPreferences.ts`: `get` (normalises a missing doc to `DEFAULTS`
  so the client never decodes null) and `set` (partial upsert — writes only the
  fields passed, so new settings never clobber existing ones).
- **iOS** — `AppSettings` is now Convex-backed: realtime subscription in,
  optimistic write-through out, `UserDefaults` cache for instant/offline-correct
  launches, echo-loop guards (`isApplyingRemote` + `pendingWrites`). `detailedPins`
  / `vehiclePinStyle` call sites unchanged. New `DeviceIdentity` (stable
  per-install id — also the key the favourites→Convex migration will reuse) and
  `UserPreferencesDTO`. Subscription started from `BusuApp` `.task`.
- **Settings UI** — `SettingsView` rebuilt to the minimal grouped layout: account
  header (Sign in · "Soon"), Map (the synced toggle), Appearance (device-local),
  Notifications (Coming soon), Support, About, centered footer. `rowLabel` /
  `rowAction` / `linkRow` helpers are the seam for adding rows.

### To add a new synced setting (the extensibility seam)

1. `schema.ts` — add a field to `userPreferences`.
2. `userPreferences.ts` — add a `DEFAULTS` entry, return it from `get`, add an
   optional arg + patch line to `set`.
3. `UserPreferencesDTO` — add the property.
4. `AppSettings` — surface it (mirror the `vehiclePinStyle` didSet/apply pattern).
5. `SettingsView` — drop a row into the matching section.

## Remaining

- **accounts** (`clerk-auth.md`) — once auth lands, `clerkUserId` becomes the
  primary key; migrate/merge the anonymous `deviceId` doc on first sign-in (same
  merge story as favourites: deviceId → userId). The Sign in row + the `linksLive`
  gate in `SettingsView` flip on at that point.
- favourites: still local SwiftData — move to Convex alongside the auth migration.
- per-setting sync policy: appearance stays **device-local** (`@AppStorage`);
  decide for future prefs (notification prefs → synced; theme → local).
- real Support/About destinations: `AppLinks` URLs + `supportEmail` are
  placeholders behind `linksLive = false` (gated to "Soon" rows) until the
  landing site + inbox exist — see `landing-page.md`.

## Open questions

- cross-device conflict resolution (last-write-wins is probably fine;
  `updatedAt` is already stamped).
- `onboarded` flag — local-first or synced? (ties to `ios-onboarding.md`).

## Refs

- `ios-route-sheet-redesign.md` (Settings scaffold + appearance via `@AppStorage`).
- `clerk-auth.md` (favourites deviceId → userId migration to mirror).

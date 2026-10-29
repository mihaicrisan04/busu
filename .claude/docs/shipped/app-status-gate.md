# App status gate: forced update + maintenance mode

> **Status:** shipped (#84) · **Archived:** 2026-10-29 (last updated 2026-10-28)

## Goal

Two blocking screens, controlled remotely:

1. **Update required.** When a release breaks compatibility with older builds (e.g. a Convex contract change), older versions are told to update. They aren't left half-working.
2. **Maintenance.** While Mihai runs backend migrations or the single self-hosted Convex server is down on purpose, the apps say so with a message and an ETA. They don't fall into the generic "Can't reach the server" offline state.

Both apps, RO + EN.

## Context

- Backend: a single self-hosted Convex deployment (`infra/convex`, compose). When it's down, nothing served by Convex is reachable, so the switch **can't live in Convex**.
- Landing: `apps/landing` (Astro on Vercel, `busu-cluj.app`). Static files in `apps/landing/public/` are served as-is. It's deployed manually with `mise run landing:deploy`, by Mihai or on his explicit go.
- Versions:
  - iOS: `MARKETING_VERSION` in `apps/ios/project.yml` (1.0.0) → `CFBundleShortVersionString`.
  - Android: `versionName` in `app/build.gradle.kts` (1.0.0).
- The apps already tell offline from loading (`LiveStatus`, socket state, 10 s threshold), and they have the shared `StatusView`, stamped illustrations and debug developer tools (`StateOverride`, State gallery).
- Store links: App Store ID 6826124052; Google Play package `com.mihaicrisan.busucluj`.

## Approach

**One static switch file, independent of the backend:** `https://busu-cluj.app/status.json`, from `apps/landing/public/status.json`.

```json
{
  "minVersion": { "ios": "1.0.0", "android": "1.0.0" },
  "maintenance": {
    "active": false,
    "until": null,
    "message": { "ro": null, "en": null }
  }
}
```

- **Served by Vercel,** so it stays reachable while Convex is down, which is exactly when maintenance mode matters. `vercel.json` sets `Cache-Control: public, max-age=60` on it, so a change reaches users within about a minute of a deploy.
- **When the apps check it:**
  - at launch;
  - on every return to the foreground;
  - when the live status turns offline, to tell "maintenance" from "your network";
  - every 60 s while the maintenance screen is up, so the screen lifts by itself when it ends.
- **Fail open:** if `status.json` can't be fetched or parsed, the app behaves normally. The switch must never become a new way to brick the app.
- **Version compare:** semantic `major.minor.patch` against the platform's `minVersion`.
- **Order:** "update required" wins over maintenance.

**Screens** (full-screen, above everything including sheets, not dismissable):

- **Update required:**
  - stamped illustration slot `update`; SF Symbol / Material fallback until there's art;
  - "Time for an update" / "E timpul pentru o actualizare";
  - a one-line why ("This version can't talk to Busu's server anymore");
  - a primary "Update" button that opens the store page.
- **Maintenance:**
  - illustration slot `maintenance`;
  - "Busu is getting a tune-up" / "Busu e la revizie";
  - the custom message from the JSON in the current language, or a generic line;
  - "Back around 22:30" when `until` is set;
  - a "Try again" button that re-checks right away.

**Developer tools** (debug only): a "Force app gate" override (Off / Update required / Maintenance), plus State gallery entries.

**Ops:** `mise run app:status` prints the current file. `mise run app:maintenance on "message" [until]` / `off` and `mise run app:min-version <ios|android> <x.y.z>` edit `status.json`, and then remind you to run `mise run landing:deploy`. Deploying stays a manual, explicit step.

### Alternatives rejected

- **Convex table or query:** live and instant, but unreachable exactly during maintenance or migrations. It could be added later as a faster path for min-version, but it isn't needed.
- **Vercel Edge Config:** changes without a deploy, but adds infra and a token. Revisit if the deploy step ever becomes friction.
- **A soft "update available" nudge:** out of scope. The schema leaves room for a `latestVersion` field later.

## Caveats

- **Only builds that ship this code can be gated.** v1.0.0 (live) has no gate, so the first gateable version is the one that ships this. Don't raise `minVersion` past a version until most users have the gate.
- A maintenance window should start with: deploy `status.json` (active) → wait about 1 min → run the migrations → deploy `status.json` (inactive).

## Steps (commit-sized)

1. Landing: `public/status.json` + the `vercel.json` cache header for it. Check that it builds (`mise run check`).
2. iOS: an `AppGate` service (fetch, parse, compare, fail open, triggers), `AppGateView` (both screens, using StatusView-style components), wiring in `BusuApp`/root, developer override, gallery, strings.
3. Android: the same (`AppGate`, gate screen above `AppTabHost`, developer override, gallery, strings).
4. `mise` ops tasks + a short section in `infra/convex/README.md` (or the landing README) on how to run a maintenance window.
5. Unit tests:
   - version compare;
   - gate decision (update beats maintenance, fail open on a bad JSON);
   - maintenance message language fallback.

## Testing

- Unit tests on both apps.
- Debug override on device and emulator for both screens, RO + EN, light and dark.
- End-to-end against a local file: point the debug build at a local or alternative status URL (debug-only setting) to flip `maintenance.active` and watch the screen appear and lift within 60 s.

## Hit every surface

- **Apps:** both.
- **Languages:** RO + EN, including the maintenance message.
- **Backend:** none.
- **Landing:** `status.json` + headers.
- **Public copy:** none. No data collected; the request carries no identifiers.

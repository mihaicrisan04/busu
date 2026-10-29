# Self-hosted Convex on Hetzner (Dokploy)

> **Status:** shipped (#31, #32, #78, #88); backups and the old cloud project are BUSU-9 · **Archived:** 2026-10-29 (last updated 2026-09-11)

## Implemented 2026-09-11

Both environments are live, seeded and serving. What exists now:

| Thing | Value |
|---|---|
| Dokploy project | `busu-cluj` (`CMEWY2phOhW_U-hw8CLz-`) |
| Environments | `production` (`IFRDWnvVcxwwW5A_T0Ttc`), `development` (`vrg08A3Hw5ZKp43iZhYJ1`) |
| Prod compose | `convex-prod`, appName `busu-convex-prod-ixptzf` |
| Dev compose | `convex-dev`, appName `busu-convex-dev-2mwuia` |
| Prod URLs | `api.busu-cluj.app`, `site.busu-cluj.app`, `convex.busu-cluj.app` |
| Dev URLs | `api.dev.busu-cluj.app`, `site.dev.busu-cluj.app`, `convex.dev.busu-cluj.app` |
| Backend image | `convex-backend:155deb4b74a7eb091a3999027a1554bd42589137` |
| Dashboard image | `convex-dashboard:0dda4d6a68612c6ba49c755e410feca46f56f7ce` |
| Admin keys | `~/.convex-selfhost/{dev,prod}-admin-key`, chmod 600, not in the repo |
| Cloud snapshot | `~/busu-backups/cloud-dev-2026-09-11.zip` plus the waitlist rows alone |
| Old cloud env file | `~/busu-backups/backend.env.local.cloud-2026-09-11` |

Compose sources live in `packages/backend/selfhost/`, with `env.sh` as the CLI wrapper: `./selfhost/env.sh <dev|prod> bunx convex <cmd>`. Both stacks use SQLite on a named volume, join the existing `dokploy-network`, carry `ulimits.nofile` at 65536, and route through Traefik with letsencrypt certificates.

**The dashboard image had to be un-pinned from the backend SHA.** Every dashboard build from `0dda4d6` forward that I tested, including `155deb4b`, `bbc3e3c` and `157eb19`, returns HTTP 500 on every request with `Cannot find module '@radix-ui/react-icons-<hash>'`, a Turbopack externals bug in the published image. `0dda4d6a68612c6ba49c755e410feca46f56f7ce` serves 200 and is roughly 20 builds behind. The backend at `155deb4b` is unaffected. Revisit when upstream fixes it.

Seed results, identical on both instances:

| Table | Rows |
|---|---|
| shapes | 118,137 |
| stopTimes | 4,237 |
| stops | 915 |
| vehicles | 415 |
| trips | 324 |
| schedules | 251 (106 of 172 lines have a CSV) |
| routes | 172 |
| agencies | 6 |
| waitlist | 3, prod only, imported from the snapshot |

Counts sit slightly below the cloud snapshot because the Tranzy feed itself moved, not because anything was dropped.

**`trips` and `vehicles` could not be seeded cold** at the time: both fetch actions early-returned without a recent heartbeat, so seeding needed `bunx convex run activity:heartbeat` first. Since `sentry-hardening.md` PR 1 only scheduled runs are gated; a manual `convex run` always fetches.

Verified: all six hosts serve valid TLS, `/api/sync` returns `101 Switching Protocols` through Traefik, `queries:routes` returns 172 on both, all 8 crons registered on both, iOS and Android both build against the new URLs. All four containers together use about 300 MB, far under the earlier estimate.

**Landing cut over and verified.** Vercel `PUBLIC_CONVEX_URL` replaced for production and preview, then the latest production deployment was redeployed and aliased. Both the apex and the www host now serve `https://api.busu-cluj.app` with zero references to the old cloud deployment left in the built output.

**The Rust client is confirmed against the pinned backend, on real hardware.** A debug build signed for the personal team `QJLTVSB2G4` installed and launched on an iPhone 13 running iOS 27, so it points at the dev instance. Automatic provisioning minted the profile with no manual certificate work; the only manual step was trusting the developer certificate on the device, needed because the previous install on that phone came from TestFlight. Device builds work without touching `project.yml`:

```bash
xcodebuild -project Busu.xcodeproj -scheme Busu \
  -destination 'id=<device-udid>' -derivedDataPath .build-device \
  -allowProvisioningUpdates CODE_SIGN_STYLE=Automatic DEVELOPMENT_TEAM=QJLTVSB2G4 build
xcrun devicectl device install app --device <device-udid> .build-device/Build/Products/Debug-iphoneos/Busu.app
xcrun devicectl device process launch --device <device-udid> --terminate-existing com.mihaicrisan.busucluj.dev
```

Proof the app is really driving the self-hosted backend rather than just launching: with the app in the foreground, `cronManager:listAllCrons` showed `sync-vehicles` and `sync-trips` re-registered after their idle deregistration, and `queries:liveVehicles` returned 353 rows whose newest timestamp trailed wall clock by 38 seconds. Realtime crons only stay armed while a client heartbeats, so that closes the loop on websocket, heartbeat and the 20 s sync path end to end.

Still open: a backup cron, and the decision on the old cloud project.

## Goal

Move the backend off hosted Convex cloud onto the existing Hetzner VPS managed with Dokploy, as one Dokploy project (`busu-cluj`) with two environments (`development`, `production`). Re-seed all transit data from source rather than importing the cloud snapshot.

**This is now urgent, not an optimisation.** As of 2026-09-11 the cloud dev deployment `doting-goat-970` is **disabled for exceeding free-plan limits**. Every function call returns:

```
You have exceeded the free plan limits, so your deployments have been disabled.
Please upgrade to a Pro plan or reach out to us at support@convex.dev for help.
```

iOS, Android and the landing waitlist all point at that deployment, so all three are currently broken. Snapshot export still works; only function execution is blocked.

Original motivation stands: the 20 s realtime crons blow the 1M calls/month free tier with ~zero users, and Hetzner Falkenstein is far closer to Cluj than the US cloud region.

## Findings — 2026-09-11 investigation

### The VPS

| Thing | Value |
|---|---|
| Host | `ubuntu-4gb-fsn1-1`, Ubuntu 24.04.3, root over `ssh hetzner` |
| Public IP | `178.105.28.96` |
| CPU / RAM | 2 vCPU, 3.7 GB (1.4 GB in use, 8 GB swap) |
| Disk | 38 GB, 12 GB free (69% used) |
| Docker | 28.5.0, Compose v5.1.3, Swarm mode |
| Dokploy | `dokploy/dokploy:v0.30.5` + Traefik `v3.6.7`, letsencrypt resolver |

Existing Dokploy projects: `mihaicrisan.com`, `zalem`, `zuzu`, `aws-saa`. Each has exactly one environment, `production`. The `environment` table exists in Dokploy's Postgres, so multi-environment projects are supported by this version.

Running: `aws-saa-web` + its Postgres, the Dokploy stack. Stopped: `zuzu-openclaw`, and a **Convex stack for `zalem`**.

### There is already a working self-hosted Convex compose on the box

`/etc/dokploy/compose/convex-convex-mmjiyw/code/docker-compose.yml` — the zalem project's Convex, stopped 2026-09-11 06:06. It is a perfect template to copy:

- `backend` on `ghcr.io/get-convex/convex-backend:latest`, SQLite in a named volume at `/convex/data`, healthcheck on `/version`, Traefik labels for `api.zalem.mihais-vps.xyz` → 3210 and `site.zalem.mihais-vps.xyz` → 3211.
- `dashboard` on `ghcr.io/get-convex/convex-dashboard:latest`, port 6791, `NEXT_PUBLIC_DEPLOYMENT_URL`, host `convex.zalem.mihais-vps.xyz`.
- Uses `latest` tags and `DATABASE_URL` empty (SQLite, no Postgres).

Leave zalem's stack and its volume `convex-convex-mmjiyw_data` alone.

### Image tags

`ghcr.io/get-convex/convex-backend` docker tags are **full commit SHAs**, not the `precompiled-YYYY-MM-DD-shortsha` GitHub release names. Date-style tags 404. Newest SHAs:

```
155deb4b74a7eb091a3999027a1554bd42589137   # release 2026-09-10
157eb19fd30d085cdb5ec785fdb3574f84cabfda   # release 2026-09-11
bbc3e3c8d03a75296fc00523d7849bf9ce0865c2   # release 2026-09-09
```

**Pin `155deb4b74a7eb091a3999027a1554bd42589137` for backend and dashboard.** Hosted cloud currently reports version `20260909T184550Z-5919c54edbed`, i.e. a 2026-09-09 build, and both mobile clients already speak that protocol — so a 09-10 image is a one-day delta from a known-good pairing. Clients: `convex-swift` 0.8.1 (`apps/ios/project.yml:12`), Android `convex = "0.8.0"` (`apps/android/gradle/libs.versions.toml:15`). CLI: `convex` resolves to 1.41.0 in `packages/backend/node_modules` despite `^1.28.0` in the manifest.

### DNS is on Vercel, and I can edit it

`busu-cluj.app` uses `ns1/ns2.vercel-dns.com`, team `mihai-crisans-projects`, and the local `vercel` CLI (59.15.1) is logged in. Current records:

```
*        ALIAS   cname.vercel-dns-017.com.
(apex)   ALIAS   1b95bc5a037dac75.vercel-dns-017.com
CAA      pki.goog / sectigo.com / letsencrypt.org
```

The wildcard means `convex.busu-cluj.app` already resolves to Vercel today. Specific A records override the wildcard, so adding them is enough — no wildcard surgery. The `letsencrypt.org` CAA record is already present, so Traefik's ACME will pass CAA checks.

### Re-seeding from the API is viable. Actual row counts

Taken from a fresh snapshot export of cloud dev (`/tmp/busu-cloud-dev-snapshot.zip`, 5.1 MB, exported 2026-09-11):

| Table | Rows |
|---|---|
| shapes | 121,171 |
| stopTimes | 4,212 |
| stops | 914 |
| vehicles | 431 |
| trips | 332 |
| schedules | 250 |
| routes | 174 |
| agencies | 6 |
| waitlist | 3 |
| userPreferences | 3 |
| favorites | 0 |
| todos | 3 (dead table from the uni project, not in schema) |
| `_components/crons` | 6 registered crons |

Conclusions:

- **Everything except `waitlist` is re-fetchable.** `favorites` is empty, `userPreferences` is 3 device rows of one boolean, `todos` is garbage. Only the 3 waitlist emails are irreplaceable, and they are now safe in the export zip.
- **The `.collect()` mutation risk is not a blocker at this size.** `convex/trips.ts:10` and `convex/stopTimes.ts:10` load the whole table per batch and linear-scan it, but at 332 and 4,212 rows that is well under the 16,384-document read cap. Unchanged by the migration; revisit only if Tranzy's feed grows several times over.
- **Shapes are safe to bulk load.** `convex/shapes.ts` uses the `by_shape_sequence` index, not a full scan, and supports an `insertOnly` fast path.

### Correction to the old seed step

The previous draft said to run `tranzy/initShapes:default`. That export does not exist — it is `tranzy/initShapes:initShapes` (`convex/tranzy/initShapes.ts:11`), batches of 5000, and it does **not** pass `insertOnly`, so it index-checks all 121k rows for nothing on an empty database.

**Use `tranzy/shapes:fetchShapes` with `insertOnly: true` instead** (`convex/tranzy/shapes.ts:8`): 243 batches of 500 pure inserts, no reads. Set `ACTIONS_USER_TIMEOUT_SECS` generously on the backend service since one action holds the whole 121k-row response and drives all batches sequentially.

> Superseded (2026-09-25, `mihai/backend-sync-diff-and-prune`): `insertOnly` and `initShapes` are gone. `fetchShapes` now mirrors whole shapes per batch (one index read per shape), so a plain run is already cheap on an empty table.

### Env vars needed on each instance

From `convex/tranzy/lib.ts:21-55` and `convex/auth.config.ts`, the cloud dev deployment has exactly: `TRANZY_API_BASE_URL`, `TRANZY_API_KEY`, `TRANZY_AGENCY_ID`, `CLERK_JWT_ISSUER_DOMAIN` (dormant placeholder, auth parked). `convex env list` still works against the disabled deployment, so these can be piped from old to new without ever printing a value.

### Clients to cut over

| Client | Location |
|---|---|
| iOS | `apps/ios/Sources/Config.swift:4` — single hardcoded constant |
| Android | `apps/android/app/build.gradle.kts:35` — buildConfig string |
| Landing | `PUBLIC_CONVEX_URL`, Vercel dashboard + `apps/landing/.env`; build-time inlined, needs a redeploy |
| CLI / MCP | `packages/backend/.env.local` holds `CONVEX_DEPLOYMENT`, `CONVEX_URL`, `CONVEX_SITE_URL` |

Neither mobile client has a debug/release URL split yet. Add one while cutting over so dev builds hit the dev environment.

### Capacity — what actually limits concurrent clients

Convex publishes no concurrency number for the self-hosted single-node build; the docker image is a single-node collapse of services that scale independently in cloud. For calibration, the smallest cloud serverless class `S16` is rated at 1,000 concurrent sessions and `S256` at 10,000.

Three separate ceilings, in the order they bite on this box:

1. **File descriptors, ~1000 by default.** See the risks section. One descriptor per websocket, fixable with a compose `ulimits` block.
2. **Egress fanout, the real ceiling.** `queries:liveVehicles` takes **no arguments** (`convex/queries.ts:6`), so every map viewer shares one identical subscription and the query cache computes it once per 20 s tick no matter how many clients are attached. Query CPU is therefore O(1) in users. What is not O(1) is the push: the result measures **~100 KB** for 290 displayable vehicles (measured from the snapshot), sent to every attached client every 20 s. That is 40 kbit/s per concurrent viewer, so 1,000 concurrent viewers is ~40 Mbit/s sustained on a shared 1 Gbit link.
3. **Per-session memory in the backend.** Undocumented, and the thing to actually measure under load rather than guess.

`queries:stopArrivals` is the only parameterised subscription (`stopId`), so its cost scales with distinct stops open at once, capped at 914 and only while a stop sheet is on screen.

Practical read: this box should comfortably hold several hundred to ~1,000 concurrent map viewers once descriptors are raised, which is far past any realistic launch load. The constraint arrives as bandwidth, not connections.

Separately worth noting as **future work, out of scope for the migration**: pushing 100 KB every 20 s to send a few hundred moving dots is wasteful. Trimming fields and pushing only changed vehicles would cut it by an order of magnitude and move the ceiling accordingly.

## Approach

Two Convex stacks in one Dokploy project, both SQLite-backed, both pinned to the same image SHA. Seed from the Tranzy API and the ctpcj.ro scraper; import nothing but the 3 waitlist rows into production.

**Why SQLite, not Postgres** (a change from the previous draft): 3.7 GB RAM already 1.4 GB committed, and two backends plus two dashboards will take roughly another 1.2 GB. Adding a Postgres per environment buys little at 5 MB of data and costs memory the box does not have. Backups come from nightly `convex export` off-box, which is more useful than `pg_dump` anyway since it restores into any Convex. Postgres stays the documented upgrade path if the data grows.

**Domains** (`busu-cluj.app`, matching the zalem layout):

| Host | Target | Purpose |
|---|---|---|
| `api.busu-cluj.app` | prod backend :3210 | websocket + `/api/*` |
| `site.busu-cluj.app` | prod backend :3211 | HTTP actions, unused today |
| `convex.busu-cluj.app` | prod dashboard :6791 | admin UI |
| `api.dev.busu-cluj.app` | dev backend :3210 | |
| `site.dev.busu-cluj.app` | dev backend :3211 | |
| `convex.dev.busu-cluj.app` | dev dashboard :6791 | |

Six A records to `178.105.28.96`. The dashboards hold full data access behind one admin key; consider dropping their Traefik labels and reaching them over an SSH tunnel instead.

**Keep the cloud deployments alive but unused** until both apps ship an update. They are disabled anyway, so there is nothing to lose by leaving them.

## Steps

### 1. DNS (I can do this)

```bash
for h in api site convex api.dev site.dev convex.dev; do
  vercel dns add busu-cluj.app "$h" A 178.105.28.96
done
```

Verify each resolves to the VPS and not the Vercel wildcard before deploying, or Traefik's ACME challenge will fail.

### 2. Create the Dokploy project and environments (needs an API key)

Project `busu-cluj`, environments `production` and `development`. Dokploy exposes a REST API at `https://mihais-vps.xyz/api/...` (swagger at `/swagger`) which authenticates on an `x-api-key` header and returns `{"message":"Unauthorized"}` without one. **There are currently zero API keys** (`select count(*) from apikey` → 0). Generate one at `/dashboard/settings/profile`; there is no standalone api-keys route in v0.30.5, it is a card on the profile page.

Fallback if no key: create the project and both environments by hand in the UI, then let me build the stacks over SSH with `docker compose` against the `dokploy-network`. Traefik labels still work, but the stacks will not be managed objects in the Dokploy UI.

### 3. Deploy two compose stacks

Copy the zalem compose, per environment, changing: pinned image SHA on both services, `INSTANCE_NAME` (`busu-prod` / `busu-dev`), fresh `INSTANCE_SECRET` (`openssl rand -hex 32`), `CONVEX_CLOUD_ORIGIN` / `CONVEX_SITE_ORIGIN` to the https hosts above, `NEXT_PUBLIC_DEPLOYMENT_URL` to the matching api host, `ACTIONS_USER_TIMEOUT_SECS`, `DISABLE_BEACON=true`, and the Traefik router names and hosts. Leave `DATABASE_URL` empty for SQLite.

Then generate an admin key per instance inside the container:

```bash
docker compose exec backend ./generate_admin_key.sh
```

Store both in the password manager. Never commit them.

### 4. Push functions

Per environment, with `CONVEX_SELF_HOSTED_URL` and `CONVEX_SELF_HOSTED_ADMIN_KEY` set instead of `CONVEX_DEPLOYMENT`:

```bash
cd packages/backend && bunx convex deploy
```

Two env files plus a switch script, since the CLI prefers the self-hosted vars whenever they are present. Deploy needs explicit approval per repo safety rules.

### 5. Transfer the four env vars

Pipe them across without printing:

```bash
for k in TRANZY_API_BASE_URL TRANZY_API_KEY TRANZY_AGENCY_ID CLERK_JWT_ISSUER_DOMAIN; do
  v=$(cd packages/backend && bunx convex env get "$k")
  # with self-hosted env active:
  bunx convex env set "$k" "$v"
done
```

### 6. Seed, in this order

Order matters: `ctp/schedules` reads `api.queries.routes`, so routes must land first.

```bash
bunx convex run tranzy/agencies:fetchAgencies
bunx convex run tranzy/routes:fetchRoutes
bunx convex run tranzy/stops:fetchStops
bunx convex run tranzy/trips:fetchTrips
bunx convex run tranzy/stopTimes:fetchStopTimes
bunx convex run tranzy/shapes:fetchShapes                         # per-shape mirror, ~60 batches
bunx convex run ctp/schedules:fetchSchedules                        # scrape, needs routes
```

Then the 3 waitlist rows into production only:

```bash
bunx convex import --table waitlist /tmp/waitlist.jsonl
```

The sync crons are native (`convex/crons.ts`, since `sentry-hardening.md` PR 1), so the deploy itself schedules all 8; there is nothing to arm. The realtime jobs return `idle` without a Tranzy call while no client heartbeats.

### 7. Cut the clients over

1. iOS `Config.swift` — dev URL under `#if DEBUG`, prod otherwise. `mise run ios:build`.
2. Android `build.gradle.kts:35` — per-buildType `buildConfigField`. `mise run android:build`.
3. Landing — `PUBLIC_CONVEX_URL` to `https://api.busu-cluj.app` in `.env`, `.env.example`, and the Vercel dashboard, then redeploy.
4. `packages/backend/.env.local` — self-hosted dev vars; the convex MCP server in `.mcp.json` follows automatically.

### 8. Operations

- Nightly `convex export` from both instances to off-box storage; snapshot before every image bump.
- Bump the pinned SHA deliberately and read release notes for sequential migrations. Keep the `convex` npm version at or above the backend build.
- Uptime ping on `https://api.busu-cluj.app/version`; Dokploy healthchecks already cover container liveness.

## Risks / edge cases

- **RAM.** 2 vCPU / 3.7 GB running two Convex backends, two dashboards, Dokploy, Traefik and aws-saa. **aws-saa must keep running**, so it cannot be traded away for headroom. Swap is 8 GB so it will not OOM outright, but it will be tight. Mitigation if it bites: drop the dev dashboard, or stop the dev stack when not in use. Watch `docker stats` for the first week.
- **File descriptors cap concurrent websockets at ~1000 by default.** `dockerd` on this box sets `LimitNOFILESoft=1024`, and unlike Traefik (Go raises its own soft limit to the 524288 hard limit at startup, confirmed via `/proc/<pid>/limits`) the Rust convex-backend does not. Every websocket costs one descriptor. **Set `ulimits: nofile: {soft: 65536, hard: 65536}` on both backend services in the compose**, or the instance silently ceilings out around a thousand connections.
- **Websockets through Traefik.** The zalem stack proves the routing shape works; still smoke-test `liveVehicles` early since the Rust client's sync protocol is the one thing no HTTP curl exercises.
- **Client protocol compat** with the pinned image — verified only by a simulator run, so do it before touching production DNS for the apps.
- **Single node, no horizontal scale**, and no Convex support plan for self-hosted (#self-hosted Discord is the venue).
- **TestFlight builds already in the wild** keep pointing at the dead cloud deployment until users update.
- **Free-plan lockout** may also block `convex deploy` to cloud if a fallback is ever needed. Untested; do not rely on cloud as a rollback target.

## Open questions

- Expose the dashboards publicly, or SSH-tunnel only?
- Deprovision the cloud project entirely, or keep it as a cold spare and ask support to lift the lockout?

Resolved 2026-09-11: aws-saa stays running, so the two Convex instances share what is left. Accepted on the grounds that neither environment expects meaningful traffic.

## Testing plan

1. `curl https://api.busu-cluj.app/version` returns a version string over valid TLS.
2. Dashboard login with the admin key works; table counts match the seed (174 routes, 914 stops, ~121k shapes).
3. The dashboard's cron jobs page (or the `_cron_jobs` system table) lists all 8 sync crons.
4. Simulator run: vehicle dots move (proves the websocket), route detail draws polylines (proves shapes), schedules load (proves the scrape), favourite add/remove persists.
5. Android debug build against the dev instance, same four checks.
6. Landing waitlist submit lands a row in the prod dashboard.
7. Latency spot-check on `queries:routes` from Cluj against the new origin.

## Sources

- [Self-hosted README (get-convex/convex-backend)](https://github.com/get-convex/convex-backend/blob/main/self-hosted/README.md)
- [Convex self-hosting docs](https://docs.convex.dev/self-hosting)
- [Self-Hosting with Convex: Everything You Need to Know (stack.convex.dev)](https://stack.convex.dev/self-hosted-develop-and-deploy)
- [Data import/export](https://docs.convex.dev/database/import-export/)
- Existing reference compose on the box: `/etc/dokploy/compose/convex-convex-mmjiyw/code/docker-compose.yml`

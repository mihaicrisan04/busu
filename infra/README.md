# infra

What runs Busu's backend, as code. Plain folder, not a bun workspace.

## Convex: prod on the vps, dev on mihais-box

Self-hosted Convex, both built from [`convex/docker-compose.yml`](convex/docker-compose.yml); host differences are env settings (`TRAEFIK_NETWORK`, `CERT_RESOLVER`, `WEB_MIDDLEWARES`, `BACKEND_MEM_LIMIT`):

| | prod | dev |
|---|---|---|
| Runs on | `mihais-vps` (Hetzner, 4 GB), Dokploy app `convex-prod` | `mihais-box` (home), compose project `busu-convex-dev`, behind the homelab Traefik |
| API / HTTP actions / dashboard | `api.` / `site.` / `convex.busu-cluj.app` | same under `dev.busu-cluj.app`, **tailnet only** (A records point at the box's tailnet IP) |
| Settings | Dokploy Environment tab | `/etc/busu/dev.env` on the box (root, 0600) |
| Document history | 6 h | 1 h |
| Memory | grows with row count (BUSU-115) | capped at 1.5 GB |

DNS for busu-cluj.app is a Cloudflare zone (BUSU-140): these records are DNS-only, so traffic goes straight to the servers; only the landing (apex) and `www` are proxied. The domain is registered at Vercel, which only holds the nameserver setting.

Dev on a phone or a CI runner needs Tailscale on. Debug builds talk to dev, TestFlight and release builds to prod.

Why the history is capped: every write is a stored revision until the history window passes. The default 14 days turned 5 MB of data into a 1.5 GB file, 7 GiB of memory and a 15 minute cold start. Hours of history keep a restart at seconds.

## Deploying

| What | Trigger | Dev | Prod |
|---|---|---|---|
| Backend code, schema, migrations (`packages/backend`) | merge to `main` touching `packages/backend/**`, `package.json` or `bun.lock` | automatic | `gh workflow run backend-deploy.yml --ref main -f target=prod` |
| Container, compose, retention (`infra/convex/**`) | by hand | `infra/convex/dev-box.sh up` | `gh workflow run infra-deploy.yml --ref main -f target=prod` |

- Prod ships the commit dev last deployed (tag `deployed/dev`), and only commits that are on `main`. Run it before the app release that needs it.
- Keep schema and API changes additive: released iOS and Android builds keep calling the old API.
- A schema push checks existing data and fails the deploy if a row breaks it. A backfill is a mutation you run on dev, then on prod after the deploy.
- Prod never auto-deploys. A container redeploy restarts the backend, which takes seconds now.
- Environments `dev` and `production` in GitHub hold the admin key and URL; `production` also the Dokploy key. `production` only accepts runs from `main`. The dev deploy joins the tailnet with `TS_OAUTH_CLIENT_ID` / `TS_OAUTH_SECRET` (`tag:ci`).
- From a checkout, dev also deploys by hand: `packages/backend/selfhost/env.sh dev bunx convex deploy`.

### Deploying without Actions

When GitHub Actions can't run (billing, an outage), do what `backend-deploy.yml` does, from a clean worktree of the commit. Prod still only on Mihai's explicit go. Needs the admin key at `~/.convex-selfhost/<env>-admin-key`, and Tailscale for dev.

```bash
git fetch origin && git checkout --detach <sha>           # prod: deployed/dev, unless Mihai names a commit
git merge-base --is-ancestor HEAD origin/main             # only commits on main
bun install --frozen-lockfile
cd packages/backend && bun run typecheck && bun run test
./selfhost/env.sh <env> bunx convex deploy --yes
curl --fail --silent --show-error --max-time 10 https://api.busu-cluj.app/version   # dev: https://api.dev.busu-cluj.app
git tag -f deployed/<env> HEAD && git push -f origin deployed/<env>
```

## Secrets

Nothing secret is in git. Every item is in 1Password, tagged `busu`.

| Secret | Also lives in |
|---|---|
| `INSTANCE_SECRET` (`Busu Convex <env> deployment`) | prod: the Dokploy app's Environment tab; dev: `/etc/busu/dev.env` on mihais-box. The admin key derives from it. |
| Admin key (`Busu Convex <env> admin key`) | `~/.convex-selfhost/<env>-admin-key`, GitHub environment secret `CONVEX_SELF_HOSTED_ADMIN_KEY` |
| Convex env vars: `TRANZY_*`, `SENTRY_*`, `HEARTBEAT_URL`, `SYNC_HEARTBEAT_URL`, `REVENUECAT_WEBHOOK_AUTH`, `REVENUECAT_SECRET_KEY` (same `deployment` item) | inside each deployment. An export does not carry them, so re-apply after a fresh volume. |
| Dokploy API key (`Dokploy API key (busu automation)`) | GitHub environment secret `DOKPLOY_API_KEY` |
| Cloudflare deploy token (`Edit Cloudflare Workers` template, zone busu-cluj.app) | GitHub environment secret `CLOUDFLARE_API_TOKEN`; the account ID is the variable `CLOUDFLARE_ACCOUNT_ID`. Local deploys use `wrangler login`. |
| Mapbox token for the landing's route maps | GitHub environment secret `MAPBOX_TOKEN`, `apps/landing/.env` |
| Backups: prod admin key, `Busu R2 backup token (mihais-vps)`, heartbeat URL | `/etc/busu-backup/credentials/` on the vps. mihais-box keeps `Busu R2 backup token (mihais-box)` there for the drill and the ETA history ([`backups/`](backups/README.md)) |
| ETA history: prod admin key, heartbeat URL (R2 keys shared with the backup) | `/etc/busu-history/credentials/` on mihais-box ([`history/`](history/README.md)) |

Per-app settings (`INSTANCE_NAME`, `BASE_DOMAIN`, `DOCUMENT_RETENTION_DELAY`) are in [`prod.env.example`](convex/prod.env.example) and [`dev.env.example`](convex/dev.env.example). Retention is a backend process setting, not a `convex env set` value.

## What pages you

- Better Stack heartbeat `busu prod realtime sync` (10 min + 5 min grace): the `realtime-health` cron pings it only while the sync is healthy, so a dead backend, a dead cron and a frozen vehicle feed all end as a missed ping.
- Better Stack heartbeat `busu prod scheduled syncs` (10 min + 10 min grace): the `static-health` cron pings it only while routes, stops, stop times, shapes, agencies and timetables have all synced recently (2.5 h for hourly jobs, 26 h for daily ones). The prod logs name the job that is out of date, and Sentry has the reason. While one job keeps it down, a second broken job doesn't alert, so check them all.
- Better Stack heartbeat `busu prod backup` (24 h + 2 h grace): the nightly backup on the vps pings it only after the export is checked, uploaded to R2 and read back ([`backups/`](backups/README.md)).
- Better Stack heartbeat `busu history pull` (15 min + 45 min grace): each clean ETA history pull on mihais-box pings it ([`history/`](history/README.md)).
- Better Stack uptime monitors on the prod API, landing and the Dokploy panel. Dev is tailnet-only, so its public monitor is paused.
- Sentry (`busu-backend`): one issue per realtime sync incident. Scheduled sync failures land there as diagnostics that don't alert. No cron monitors: every plan includes only one.

## Day to day

```bash
ssh mihais-vps 'bash -s' < infra/convex/mem-report.sh     # RAM, swap, memory pressure, per-container RSS + swap
packages/backend/selfhost/env.sh prod bunx convex logs    # needs ~/.convex-selfhost/prod-admin-key
```

Alarm signs in `mem-report.sh`: memory pressure `some avg10` above 10, or swap above 80%.

## Restoring into a fresh deployment

The 2026-10-28 cutover took about 4 minutes of downtime, and import is ~30 s for 128k documents.

1. Export: `selfhost/env.sh prod bunx convex export --include-file-storage --path <zip>`, then `python3 infra/convex/export-manifest.py <zip>` to check it. With prod down, take the latest nightly backup instead ([`backups/`](backups/README.md#restoring)).
2. Stop the old app, create a new Dokploy compose app from this compose (a new app means a new empty volume) with the same `INSTANCE_NAME`, `INSTANCE_SECRET` and `BASE_DOMAIN`. The old one keeps the same hosts, so only one runs.
3. Re-apply the Convex env vars from 1Password, run the backend deploy workflow, then `bunx convex import --replace-all --yes <zip>` (`--replace-all` because table ids differ).
4. Check `/version`, table counts against the manifest and fresh vehicles. Keep the old volume until you are sure.

## Files

- `convex/docker-compose.yml`: the compose both apps use
- `convex/mem-report.sh`: read-only memory snapshot of the vps
- `convex/dev-box.sh`: ships the compose to mihais-box and runs dev there (`up`, `down`, `ps`, `logs`)
- `convex/export-manifest.py`: checks an export zip and prints per-table counts and id digests
- `backups/`: the nightly prod export from the vps to R2, its install, and `pull` and the restore drill on mihais-box
- `history/`: the ETA history pull and weekly Parquet archive on mihais-box (code in `packages/history`)
- Measurements and the incident write-up: [`.claude/docs/convex-db-bloat-investigation.md`](../.claude/docs/convex-db-bloat-investigation.md)

# infra

What runs Busu's backend, as code. Plain folder, not a bun workspace.

## Convex on the vps

Self-hosted Convex on `mihais-vps` (Hetzner, 4 GB RAM), two Dokploy compose apps built from [`convex/docker-compose.yml`](convex/docker-compose.yml) on `main`:

| | prod | dev |
|---|---|---|
| Dokploy app | `convex-prod` (environment production) | `convex-dev` (environment development) |
| API / HTTP actions / dashboard | `api.` / `site.` / `convex.busu-cluj.app` | same under `dev.busu-cluj.app` |
| Document history | 6 h | 1 h |
| Size, RSS | ~150 MB, ~0.7 GiB | ~300 MB, ~0.4 GiB |

Why the history is capped: every write is a stored revision until the history window passes. The default 14 days turned 5 MB of data into a 1.5 GB file, 7 GiB of memory and a 15 minute cold start. Hours of history keep a restart at seconds.

## Deploying

| What | Trigger | Dev | Prod |
|---|---|---|---|
| Backend code, schema, migrations (`packages/backend`) | merge to `main` touching `packages/backend/**`, `package.json` or `bun.lock` | automatic | `gh workflow run backend-deploy.yml --ref main -f target=prod` |
| Container, compose, retention (`infra/convex/**`) | merge to `main` | automatic (Dokploy watches the path) | `gh workflow run infra-deploy.yml --ref main -f target=prod` |

- Prod ships the commit dev last deployed (tag `deployed/dev`), and only commits that are on `main`. Run it before the app release that needs it.
- Keep schema and API changes additive: released iOS and Android builds keep calling the old API.
- A schema push checks existing data and fails the deploy if a row breaks it. A backfill is a mutation you run on dev, then on prod after the deploy.
- Prod never auto-deploys. A container redeploy restarts the backend, which takes seconds now.
- Environments `dev` and `production` in GitHub hold the admin key, Dokploy key and URLs. `production` only accepts runs from `main`.

## Secrets

Nothing secret is in git. Every item is in 1Password, tagged `busu`.

| Secret | Also lives in |
|---|---|
| `INSTANCE_SECRET` (`Busu Convex <env> deployment`) | the Dokploy app's Environment tab. The admin key derives from it. |
| Admin key (`Busu Convex <env> admin key`) | `~/.convex-selfhost/<env>-admin-key`, GitHub environment secret `CONVEX_SELF_HOSTED_ADMIN_KEY` |
| Convex env vars: `TRANZY_*`, `CLERK_JWT_ISSUER_DOMAIN`, `SENTRY_*`, `HEARTBEAT_URL`, `REVENUECAT_WEBHOOK_AUTH`, `REVENUECAT_SECRET_KEY` (same `deployment` item) | inside each deployment. An export does not carry them, so re-apply after a fresh volume. |
| Dokploy API key (`Dokploy API key (busu automation)`) | GitHub environment secret `DOKPLOY_API_KEY` |
| Backups: prod admin key, `Busu backup restic password`, `Busu R2 backup token (mihais-box)`, heartbeat URL | `/etc/busu-backup/credentials/` on mihais-box ([`backups/`](backups/README.md)) |

Per-app settings (`INSTANCE_NAME`, `BASE_DOMAIN`, `DOCUMENT_RETENTION_DELAY`) are in [`prod.env.example`](convex/prod.env.example) and [`dev.env.example`](convex/dev.env.example). Retention is a backend process setting, not a `convex env set` value.

## What pages you

- Better Stack heartbeat `busu prod realtime sync` (10 min + 5 min grace): the `realtime-health` cron pings it only while the sync is healthy, so a dead backend, a dead cron and a frozen vehicle feed all end as a missed ping.
- Better Stack heartbeat `busu prod backup` (24 h + 2 h grace): the nightly backup pings it only after the export is checked, on the HDD and verified on R2 ([`backups/`](backups/README.md)).
- Better Stack uptime monitors on the prod API, dev API, landing and the Dokploy panel.
- Sentry (`busu-backend`): the `realtime-health` and per-job cron monitors, one issue per incident.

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
- `convex/export-manifest.py`: checks an export zip and prints per-table counts and id digests
- `backups/`: the nightly prod backup on mihais-box, its install and the restore drill
- Measurements and the incident write-up: [`.claude/docs/shipped/convex-db-bloat-investigation.md`](../.claude/docs/shipped/convex-db-bloat-investigation.md)

# infra

What runs Busu's backend, as code. Plain folder, not a bun workspace.

## convex

Self-hosted Convex on `mihais-vps` (Hetzner), deployed by Dokploy as two Docker Compose apps that share [`convex/docker-compose.yml`](convex/docker-compose.yml):

| Dokploy app | env | API | HTTP actions | dashboard |
|---|---|---|---|---|
| `busu-convex-prod-ixptzf` | prod (live users) | `api.busu-cluj.app` | `site.busu-cluj.app` | `convex.busu-cluj.app` |
| `busu-convex-dev-2mwuia` | dev | `api.dev.busu-cluj.app` | `site.dev.busu-cluj.app` | `convex.dev.busu-cluj.app` |

Each app sets these in its Dokploy Environment tab (non-secret values in [`prod.env.example`](convex/prod.env.example) / [`dev.env.example`](convex/dev.env.example)):

- `INSTANCE_NAME` — `busu-prod` / `busu-dev`; also prefixes the traefik router and service names
- `BASE_DOMAIN` — `busu-cluj.app` / `dev.busu-cluj.app`; the `api.`, `site.` and `convex.` hosts hang off it
- `INSTANCE_SECRET` — lives only in Dokploy and 1Password, never in git. Compose refuses to render without it.
- `DOCUMENT_RETENTION_DELAY` — `3600` for dev, `21600` for prod; seconds of internal document history across all tables. This is a backend process setting, not a `convex env set` value. Compose requires an explicit value.

The Convex data sits in the compose project's `data` volume. Keep that volume name, or a redeploy starts from an empty database.

To validate the dev configuration locally without loading any environment file or using real credentials:

```bash
INSTANCE_NAME=busu-dev BASE_DOMAIN=dev.busu-cluj.app \
  INSTANCE_SECRET=local-render-only DOCUMENT_RETENTION_DELAY=3600 \
  docker compose --env-file /dev/null -f infra/convex/docker-compose.yml config --quiet
```

### status

Not wired to Dokploy yet: both apps still run the "raw" compose stored in Dokploy's own DB. The repo now prepares shorter retention, a 30-minute healthcheck startup grace, dashboard startup independent of backend health, and the working `ghcr.io/convex` registry namespace with the existing image commits. These changes have not been applied to either server stack.

The older `packages/backend/selfhost/convex-{dev,prod}.yml` files carry the same settings with explicit per-environment retention; both rendered configurations must match the canonical file. The unused `ACTIONS_USER_TIMEOUT_SECS` setting was removed; the binary's actual action-timeout defaults are unchanged. Completed-job retention and container memory limits are unchanged pending separate validation.

Follow [the recovery runbook](convex/RECOVERY.md) before applying anything. Lowering retention does not immediately compact an existing database or fix its first bloated restart. The optional [volume override](convex/recovery-volume.yml) selects an explicitly named, pre-created recovery or rollback volume; it is never part of an ordinary deploy. Keep dev on the VPS initially and validate it before scheduling prod.

The later switch to git-based Dokploy deployment and Renovate needs separate dev/prod promotion controls. Do not enable prod auto-deploy or autoheal during recovery.

### Recovery status — 2026-10-28

Dev backend is paused in its approved maintenance window, with its container and original volume retained. During the prod live-bus incident, Mihai approved a single prod backend restart; startup took 15 minutes 34 seconds. Both legacy realtime rescheduler jobs had failed before our server actions. An approved scoped re-arm restored fresh buses; API and three fresh websocket updates passed verification. No retention, image, volume or application deployment change has been applied remotely. Current live dev uses newer native-cron/sync-health code than this worktree; preserve that source before resuming a fresh restore. See the recovery runbook’s incident ledger.

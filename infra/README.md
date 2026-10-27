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

The Convex data sits in the compose project's `data` volume. Keep that volume name, or a redeploy starts from an empty database.

To check a change renders what you expect, without touching the vps:

```bash
cp infra/convex/prod.env.example /tmp/prod.vars   # set INSTANCE_SECRET=x in the copy
docker compose -f infra/convex/docker-compose.yml --env-file /tmp/prod.vars config
```

### status

Not wired to Dokploy yet: both apps still run the "raw" compose stored in Dokploy's own DB, which this file reproduces exactly. Next step is switching each app's source to this repo with compose path `infra/convex/docker-compose.yml` and auto-deploy on push.

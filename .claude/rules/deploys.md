---
paths:
  - "packages/backend/**"
  - "infra/**"
  - ".github/workflows/**"
---

# Deploying the backend

Flow, secrets and restore steps: `infra/README.md`.

- Backend and infra deploys run through the GitHub workflows. Merging to `main` deploys dev; never `convex deploy` by hand against a shared deployment.
- Prod only when Mihai says so: `gh workflow run backend-deploy.yml --ref main -f target=prod` (ships the commit dev last ran). Container changes: `infra-deploy.yml`.
- Keep schema and API changes additive. Old app builds stay in the wild.
- Convex env vars: update the 1Password item (`busu` tag) first, then `packages/backend/selfhost/env.sh <env> bunx convex env set`. Never print values.
- Dokploy is driven through its API; the key is in 1Password (`Dokploy API key (busu automation)`). List environments before creating anything.

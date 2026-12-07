# infra — AGENTS.md

How the backend runs and ships: `README.md` (instances, deploy table, secrets, restore). This folder and `.github/workflows/` follow the same rules:

- Merging to `main` deploys dev; prod only on Mihai's say-so. Every deploy command, the workflows and the by-hand route when Actions can't run, is in `README.md` ("Deploying").
- Operating the server itself (health, hcloud, OOMs, backup load): the `busu-prod-server` skill.
- Dokploy is driven through its API; the key is in 1Password (`Dokploy API key (busu automation)`). List environments before creating anything.
- Secrets live in 1Password and the GitHub environments `dev` / `production`. Never print them.

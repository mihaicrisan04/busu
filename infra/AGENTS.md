# infra — AGENTS.md

How the backend runs and ships: `README.md` (instances, deploy table, secrets, restore). This folder and `.github/workflows/` follow the same rules:

- Backend and infra deploys run through the GitHub workflows. Merging to `main` deploys dev; prod only on Mihai's say-so: `gh workflow run backend-deploy.yml --ref main -f target=prod` (ships the commit dev last ran), container changes `infra-deploy.yml`.
- Operating the server itself (health, hcloud, OOMs, backup load): the `busu-prod-server` skill.
- Dokploy is driven through its API; the key is in 1Password (`Dokploy API key (busu automation)`). List environments before creating anything.
- Secrets live in 1Password and the GitHub environments `dev` / `production`. Never print them.

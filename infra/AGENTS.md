# infra — AGENTS.md

How the backend runs and ships: `README.md` (instances, deploy table, secrets, restore). This folder and `.github/workflows/` follow the same rules:

- Backend and infra deploys run through the GitHub workflows. Merging to `main` deploys dev; prod only on Mihai's say-so: `gh workflow run backend-deploy.yml --ref main -f target=prod` (ships the commit dev last ran), container changes `infra-deploy.yml`. When Actions can't run, the backend deploys by hand the same way (`README.md`, "Deploying without Actions"); prod still needs Mihai's explicit go.
- Operating the server itself (health, hcloud, OOMs, backup load): the `busu-prod-server` skill.
- Dokploy is driven through its API; the key is in 1Password (`Dokploy API key (busu automation)`). List environments before creating anything.
- Secrets live in 1Password and the GitHub environments `dev` / `production`. Never print them.

---
name: busu-prod-server
description: Diagnose Busu production VPS health, memory, backups and outages or perform requested Hetzner operations.
---

# Busu prod server

Deploys, secrets and restores: `infra/README.md`. Backup job: `infra/backups/README.md`. Box-level history (OS, Docker, Dokploy, firewall) and the change log: `~/dev/personal/fleet/machines/vps.md` and `LOG.md`. This skill is the operator's map on top of them.

Production on mihais-vps shares scarce RAM with Dokploy. Dev runs on mihais-box. Look up the current busu-convex-prod suffix after a restore.

## Reaching it

```bash
ssh -o ConnectTimeout=8 mihais-vps '<cmd>'          # tailnet; flaky? -o 'ProxyCommand=tailscale nc %h %p'
mise run vps:report                                 # RAM, swap, pressure, per-container RSS+swap, disk, DB sizes
mise run vps:hcloud -- server describe ubuntu-4gb-fsn1-1
mise run vps:hcloud -- firewall describe mihais-vps
mise run vps:hcloud -- server metrics ubuntu-4gb-fsn1-1 --type cpu,disk --start <iso> --end <iso>
```

- `vps:hcloud` injects `HCLOUD_TOKEN` from 1Password item `Hetzner Cloud API token (mihais-vps)` per call (`op run`, may ask for Touch ID). Never create an `hcloud context`: it writes the token to disk in plain text.
- The token is project-wide read/write. Read freely (`list`, `describe`, `metrics`).

## Production scope

A direct request covers the named operation. Explain downtime and keep these actions within explicit scope.

- anything that restarts the prod backend or dockerd: container restart, `docker compose up`, Dokploy redeploy, reboot, kernel/docker upgrades (window: `fleet/provision/vps/maintenance.sh`, at night)
- every mutating `hcloud` command: `server poweroff|reboot|reset|change-type|rebuild|enable-backup|create-image`, firewall rules, rDNS, deleting anything. `change-type` powers the server off; `create-image` on a running server is crash-consistent only
- starting a `convex export` against prod by hand (see below), deleting files in a volume
- Convex prod rules from the root `AGENTS.md` still apply (`convex deploy|run|env set` on prod)

Read health and resource metadata freely. Filter logs and inspect output before display to avoid leaking secrets.

Convex env vars: print names only, through a parser. `convex env list | cut -d= -f1` still prints every line of a multi-line value after the first; the APNs private key leaked that way twice.

## Health in one pass

1. Better Stack: `incidents` and `heartbeats` (monitors `busu prod API`, `vps Dokploy panel`; heartbeats `busu prod realtime sync`, `busu prod scheduled syncs`, `busu prod backup`).
2. `curl -s https://api.busu-cluj.app/version`: 200 + version is up; **404 means Traefik has no healthy backend**, i.e. the container is down or restarting.
3. `mise run vps:report`. Alarm: pressure `some avg10` > 10, swap > 80%, a backend whose RSS+swap is far above its idle (~0.3 GiB prod).
4. `journalctl -k --since -1d | grep -i oom` for OOM kills; `last -x reboot` for reboots.
5. Filter and redact backend logs before display. Start with `docker logs --since 1h busu-convex-prod-<suffix>-backend-1 2>&1 | sed -E 's/\x1b\[[0-9;]*m//g'`.

For exports, sizing and backup failures, read [storage notes](storage.md). Avoid scans or copies of the live rollback-journal database. Exports run inside the backend and can exhaust memory.

## Incident triage

| Symptom | Likely cause | First move |
|---|---|---|
| prod 404 for minutes, heartbeat missed | backend restarting or OOM-killed | OOM in `journalctl -k`; what ran just before (export, deploy, cron) |
| prod timeouts, Dokploy panel timeouts too | whole box swapping | `vps:report`; check what besides prod grew (Dokploy, leftovers) |
| backend RSS+swap many GiB at idle | leftover from an export or a big query | a restart at night drops it (only when requested) |
| scheduled syncs heartbeat down | a routes, stops, stop times, shapes, agencies or timetable sync keeps failing | `static jobs out of date` in the backend logs names it; the reason is in Sentry `busu-backend` |
| backup heartbeat down | export failed a check, or R2 unreachable | `ssh mihais-vps 'journalctl -u busu-backup -n 50'` |
| disk > 85% | old export blobs, docker images, logs | `du` on volumes and `docker system df` before any requested deletion |

After any change on the box: a line in `~/dev/personal/fleet/LOG.md`, and `machines/vps.md` if the stack changed.

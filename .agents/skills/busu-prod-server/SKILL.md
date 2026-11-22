---
name: busu-prod-server
description: Operating Busu's prod server, the Hetzner vps `mihais-vps` that runs self-hosted prod Convex under Dokploy (dev lives on mihais-box). Covers reaching it (ssh over Tailscale, the hcloud CLI through 1Password), health checks, what is safe to run and what needs Mihai, the Convex SQLite on disk, the nightly backup and how it fails, and incident triage (OOM, 404s, missed heartbeats, swap). Use when the prod API is down or slow, a Better Stack alert fires, the backup fails, memory or disk looks wrong, or Mihai asks about the server, resizing, snapshots or the firewall.
---

# Busu prod server

Deploys, secrets and restores: `infra/README.md`. Backup job: `infra/backups/README.md`. Box-level history (OS, Docker, Dokploy, firewall) and the change log: `~/dev/personal/fleet/machines/vps.md` and `LOG.md`. This skill is the operator's map on top of them.

## The box

- Hetzner Cloud `ubuntu-4gb-fsn1-1` (id 128593242): **CAX11, 2 ARM cores, 4 GB RAM, 40 GB disk**, 8 GB swap file, fsn1. No Hetzner backups, no volumes.
- Firewall `mihais-vps` (id 11906091): public 80/443 (+udp 443), tailscale, icmp. SSH and Dokploy :3000 are tailnet-only.
- Docker swarm + Dokploy. Busu stack: `busu-convex-prod-<suffix>` (backend + dashboard), data in volume `<app>_data` (`db.sqlite3`, `storage/`). The suffix changes when a restore makes a new app.
- Dev is not here since 2026-11-22: it runs on mihais-box, tailnet only (`infra/README.md`, `infra/convex/dev-box.sh`).
- Memory is the constraint. Dokploy alone is ~0.7 GiB; prod gets the rest. Anything big on the box (an export, a long query, a cold start) competes with prod.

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

## Needs Mihai's explicit go

Prod is live for real riders. Ask first, with what it costs in downtime:

- anything that restarts the prod backend or dockerd: container restart, `docker compose up`, Dokploy redeploy, reboot, kernel/docker upgrades (window: `fleet/provision/vps/maintenance.sh`, at night)
- every mutating `hcloud` command: `server poweroff|reboot|reset|change-type|rebuild|enable-backup|create-image`, firewall rules, rDNS, deleting anything. `change-type` powers the server off; `create-image` on a running server is crash-consistent only
- starting a `convex export` against prod by hand (see below), deleting files in a volume
- Convex prod rules from the root `AGENTS.md` still apply (`convex deploy|run|env set` on prod)

Read-only is fine without asking: `docker ps|logs|stats|inspect`, `journalctl`, `free`, `df`, `du`, `ls`.

Convex env vars: print names only, through a parser. `convex env list | cut -d= -f1` still prints every line of a multi-line value after the first; the APNs private key leaked that way twice.

## Health in one pass

1. Better Stack: `incidents` and `heartbeats` (monitors `busu prod API`, `vps Dokploy panel`; heartbeats `busu prod realtime sync`, `busu prod backup`).
2. `curl -s https://api.busu-cluj.app/version`: 200 + version is up; **404 means Traefik has no healthy backend**, i.e. the container is down or restarting.
3. `mise run vps:report`. Alarm: pressure `some avg10` > 10, swap > 80%, a backend whose RSS+swap is far above its idle (~0.7 GiB prod).
4. `journalctl -k --since -1d | grep -i oom` for OOM kills; `last -x reboot` for reboots.
5. Backend logs: `docker logs --since 1h busu-convex-prod-<suffix>-backend-1 2>&1 | sed -E 's/\x1b\[[0-9;]*m//g'`.

## Convex on disk

- One SQLite file per deployment, **rollback journal (`journal_mode=delete`), not WAL**: Litestream and other WAL streamers don't apply; a copy of a running DB is not guaranteed consistent.
- Tables `documents` (every revision: `id, ts, table_id, json_value, deleted`) and `indexes` (every index entry, ~4–5 per document). Index rows are most of the file: ~2 KB on disk per live document.
- History is capped by `DOCUMENT_RETENTION_DELAY` (prod 6 h, dev 1 h). Check it holds: revisions ≈ documents.
- To size tables, stop dev (`infra/convex/dev-box.sh down`), copy `db.sqlite3` from the `busu-convex-dev_data` volume on mihais-box and query it locally with `sqlite3 -readonly`. Table names come from `_tables` rows: `json_extract(json_value,'$.name')`. Don't run scans against prod's live file.
- `storage/exports/` keeps every export zip Convex ever made; nothing prunes it.

## The nightly backup and how it hurts prod

Self-hosted Convex on SQLite reads document ranges without a LIMIT, so **prod's resident memory grows with its row count** (~0.7 GiB at 260k rows, ~2 GiB at 630k), and a `convex export` costs O(n²) per table. The export runs **inside the prod backend**: it walks every table at one snapshot and writes a zip into `storage/exports`, while prod keeps serving. The zip size says nothing about its cost; the row count does. Keeping history out of prod is BUSU-121. On 2026-11-21/22, ~520k documents (mostly `tripRuns`, `etaErrors`, `segmentStats`, `shapes`) took 19 min, pushed the backend past 3 GiB anon RSS, and the kernel OOM-killed it (prod 404s and missed heartbeats for ~2 h, then a reboot). A backend that survived an export keeps the memory (seen: 1.8 GiB RSS + 4 GiB swap) until it restarts.

So: before re-enabling `busu-backup.timer` on mihais-box, or running an export by hand, check document counts and free memory. If the box is already swapping, an export is how it falls over.

## Incident triage

| Symptom | Likely cause | First move |
|---|---|---|
| prod 404 for minutes, heartbeat missed | backend restarting or OOM-killed | OOM in `journalctl -k`; what ran just before (export, deploy, cron) |
| prod timeouts, Dokploy panel timeouts too | whole box swapping | `vps:report`; check what besides prod grew (Dokploy, leftovers) |
| backend RSS+swap many GiB at idle | leftover from an export or a big query | a restart at night drops it (seconds; ask) |
| backup heartbeat down | export failed, or mihais-box was off | `ssh mihais-box 'journalctl -u busu-backup -n 50'` |
| disk > 85% | old export blobs, docker images, logs | `du` on volumes and `docker system df` before deleting anything (ask) |

After any change on the box: a line in `~/dev/personal/fleet/LOG.md`, and `machines/vps.md` if the stack changed.

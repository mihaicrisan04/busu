# Prod backups

Nightly `convex export` of prod, run on the vps and uploaded straight to Cloudflare R2 as plain dated objects. A lifecycle rule deletes them after 14 days, so the bucket stays a small, fixed part of the 10 GB free tier. mihais-box only reads them: a monthly restore drill, and `pull` when an export is needed for analysis (BUSU-9, BUSU-116). Almost everything in prod re-syncs from Tranzy and ctpcj.ro; `waitlist` doesn't, and the export is its only copy besides the live database.

| Job | Where | When (UTC) | Does | Alerts |
|---|---|---|---|---|
| `busu-backup.timer` | vps | daily 01:30 | export → `export-manifest.py` checks → R2 `busu-backups/prod/daily/` → download and compare the SHA-256 → delete older export blobs in prod's storage → heartbeat | Better Stack heartbeat `busu prod backup` (24 h + 2 h grace, `/fail` on error) |
| `busu-backup-drill.timer` | mihais-box | 2nd of the month 02:30 | imports the latest R2 export into a throwaway backend container, re-exports it and compares every table's count and ID digest | ntfy via `mihais-box-failed@` |

The nightly check fails when the zip is broken, a table of the previous export is gone, or a guarded table has fewer rows than last night. A failed check uploads nothing. A failed prune pages too: those blobs fill prod's disk.

An export runs inside the prod backend. Since the December Convex image (BUSU-116) it takes ~30 s and peaks around 360 MiB; on the September image it grew with the row count and OOM-killed prod on 2026-11-22.

## Layout

- `/opt/busu-backup`: the script, `export-manifest.py`, the convex CLI pinned by `package.json`/`bun.lock` (run in the `oven/bun` image named in `bun-image`), and the backend image the drill runs
- `/etc/busu-backup/busu-backup.conf`: settings, from [`busu-backup.conf.example`](busu-backup.conf.example)
- `/etc/busu-backup/credentials/` (root, 0600). vps: `convex-admin-key`, `r2-access-key-id`, `r2-secret-access-key`, `heartbeat-url`. mihais-box: the two R2 keys, which `busu-history` uses too.
- vps `/var/lib/busu-backup`: manifests of the last 14 uploads; the newest guards the next export
- R2 `busu-backups/prod/daily/prod-<UTC time>.{zip,json}`: the export and its manifest

## Install or update

From a checkout on the mac:

```bash
rsync -a --delete --exclude node_modules infra/ mihais-vps:busu-backup-src/
ssh mihais-vps sudo busu-backup-src/backups/install.sh vps
rsync -a --delete --exclude node_modules infra/ mihais-box:busu-backup-src/
ssh mihais-box sudo busu-backup-src/backups/install.sh box
```

A timer stays off until its host has every credential and `R2_ENDPOINT` is set. Bump `convex` in `package.json` together with `packages/backend`, and reinstall on the box after an image bump in `infra/convex/docker-compose.yml` so the drill runs the same image.

## First setup on the vps

Secrets go from 1Password (tag `busu`) straight onto the machine, never through the terminal. Mihai runs these:

1. R2 API token with Object Read & Write on bucket `busu-backups` only, saved in 1Password as `Busu R2 backup token (mihais-vps)`.
2. ```bash
   ssh mihais-vps sudo busu-backup-src/backups/install.sh vps
   op read "op://Dev/Busu R2 backup token (mihais-vps)/access key id" | ssh mihais-vps 'sudo install -m 600 /dev/stdin /etc/busu-backup/credentials/r2-access-key-id'
   op read "op://Dev/Busu R2 backup token (mihais-vps)/secret access key" | ssh mihais-vps 'sudo install -m 600 /dev/stdin /etc/busu-backup/credentials/r2-secret-access-key'
   ssh mihais-vps 'sudo install -m 600 /dev/stdin /etc/busu-backup/credentials/convex-admin-key' < ~/.convex-selfhost/prod-admin-key
   ssh mihais-box sudo cat /etc/busu-backup/credentials/heartbeat-url | ssh mihais-vps 'sudo install -m 600 /dev/stdin /etc/busu-backup/credentials/heartbeat-url'
   ssh mihais-vps sudo sed -i 's/<cloudflare-account-id>/ACCOUNT_ID/' /etc/busu-backup/busu-backup.conf
   ```
3. Once per bucket, from `apps/landing` with `wrangler login`: the lifecycle rule that expires exports, and a lock so a token taken from the vps can't delete the last week of them (R2 tokens can't be scoped to a prefix).
   ```bash
   bunx wrangler r2 bucket lifecycle add busu-backups prod-daily-14d prod/daily/ --expire-days 14
   bunx wrangler r2 bucket lock add busu-backups prod-daily-7d prod/daily/ --retention-days 7
   ```
4. ```bash
   ssh mihais-vps sudo busu-backup-src/backups/install.sh vps   # turns the timer on
   ssh mihais-vps sudo systemctl start busu-backup               # first run; unpause the heartbeat after it
   ```

## Day to day

```bash
ssh mihais-vps 'systemctl list-timers busu-backup.timer; journalctl -u busu-backup -n 20'
ssh mihais-vps sudo systemctl start busu-backup                         # run now, e.g. before an image bump
ssh mihais-vps sudo ALLOW_SHRINK=1 /opt/busu-backup/busu-backup nightly # a guarded table shrank on purpose
ssh mihais-box sudo /opt/busu-backup/busu-backup pull                   # latest export into /mnt/hdd/backups/busu-convex/pulled
ssh mihais-box sudo /opt/busu-backup/busu-backup pull prod-20261215T013012Z
```

## Restoring

1. `busu-backup pull` on mihais-box, or from any machine with the R2 keys: `aws s3 cp s3://busu-backups/prod/daily/<name>.zip . --endpoint-url https://<account-id>.r2.cloudflarestorage.com` (and the `.json` next to it).
2. `python3 infra/convex/export-manifest.py <zip>`: its `archive_sha256` must match the `.json`. `pull` checks this for you.
3. Into a fresh deployment: [`infra/README.md`](../README.md#restoring-into-a-fresh-deployment), from step 2. Convex env vars come from 1Password; an export doesn't carry them.

The drill imports into a container on mihais-box bound to localhost, never into dev, so prod's emails don't land on a shared deployment and dev keeps working. `journalctl -u busu-backup-drill` has each result.

Before 2026-12 the box pulled the export and kept it in a restic repository on R2 (`busu-backups/convex-prod`, password `Busu backup restic password` in 1Password). It holds the exports up to 2026-11-07 and the file copy taken before the December image (tag `preupgrade`).

# Prod backups

Nightly `convex export` of prod, pulled by mihais-box over the tailnet, kept on its HDD and copied to Cloudflare R2 with restic (BUSU-9). Almost everything in prod re-syncs from Tranzy and ctpcj.ro; `waitlist`, `favorites` and `userPreferences` don't, and the export is their only copy besides the live database.

| Job (systemd on mihais-box) | When (UTC) | Does | Alerts |
|---|---|---|---|
| `busu-backup.timer` | daily 01:30 | export → `export-manifest.py` checks → HDD → restic to R2 → re-download and compare the SHA-256 → heartbeat | Better Stack heartbeat `busu prod backup` (24 h + 2 h grace, `/fail` on error) |
| `busu-backup-maintain.timer` | Sun 02:30 | `restic forget --prune` (14 daily, 4 weekly, 3 monthly), `restic check` on a rotating quarter of the data | ntfy via `mihais-box-failed@` |
| `busu-backup-drill.timer` | 2nd of the month 02:30 | restores a random snapshot from R2 into a throwaway backend container, re-exports it and compares every table's count and ID digest | ntfy via `mihais-box-failed@` |

The nightly check fails when the zip is broken, a table of the previous export is gone, or a guarded table has fewer rows than last night. A failed run keeps the export in `staging/` and uploads nothing.

## On the box

- `/opt/busu-backup`: the script, `export-manifest.py`, the convex CLI pinned by `package.json`/`bun.lock` and a pinned `bun`, the backend image the drill runs
- `/etc/busu-backup/busu-backup.conf`: settings, from [`busu-backup.conf.example`](busu-backup.conf.example)
- `/etc/busu-backup/credentials/` (root, 0600): `convex-admin-key`, `restic-password`, `r2-access-key-id`, `r2-secret-access-key`, `heartbeat-url`
- `/etc/busu-backup/hosts`: `/etc/hosts` plus `api.busu-cluj.app` → mihais-vps's tailnet IP, bound over `/etc/hosts` for the nightly job only
- `/mnt/hdd/backups/busu-convex/daily`: the last 14 exports with their manifests. `mihais-box-offsite` also copies them to the vps.

## Install or update

From a checkout on the mac:

```bash
rsync -a --delete --exclude node_modules infra/ mihais-box:busu-backup-src/
ssh mihais-box sudo busu-backup-src/backups/install.sh
```

The timers stay off until every credential and `RESTIC_REPOSITORY` are set. Bump `convex` in `package.json` together with `packages/backend`, and reinstall after an image bump in `infra/convex/docker-compose.yml` so the drill runs the same image.

## First setup

Secrets go from 1Password (tag `busu`) straight into the box, never through the terminal:

1. R2 bucket `busu-backups` (Standard), and an R2 API token with Object Read & Write on that bucket only. Save both keys and the account ID in 1Password as `Busu R2 backup token (mihais-box)`.
2. ```bash
   op read "op://Dev/Busu R2 backup token (mihais-box)/access key id" | ssh mihais-box 'sudo install -m 600 /dev/stdin /etc/busu-backup/credentials/r2-access-key-id'
   op read "op://Dev/Busu R2 backup token (mihais-box)/secret access key" | ssh mihais-box 'sudo install -m 600 /dev/stdin /etc/busu-backup/credentials/r2-secret-access-key'
   op item create --vault Dev --category password --title "Busu backup restic password" --tags busu --generate-password=64,letters,digits >/dev/null
   op read "op://Dev/Busu backup restic password/password" | ssh mihais-box 'sudo install -m 600 /dev/stdin /etc/busu-backup/credentials/restic-password'
   ssh mihais-box 'sudo install -m 600 /dev/stdin /etc/busu-backup/credentials/convex-admin-key' < ~/.convex-selfhost/prod-admin-key
   ssh mihais-box sudo sed -i 's/<cloudflare-account-id>/ACCOUNT_ID/' /etc/busu-backup/busu-backup.conf
   ```
3. ```bash
   ssh mihais-box sudo /opt/busu-backup/busu-backup restic init
   ssh mihais-box sudo busu-backup-src/backups/install.sh          # turns the timers on
   ssh mihais-box sudo systemctl start busu-backup busu-backup-drill # first run activates the heartbeat
   ```
4. Cloudflare billing notification on R2 storage for the whole account. The job stops uploading at `R2_BUDGET_BYTES` of its own repository, which doesn't see other buckets.

Without the restic password the R2 copy can't be read: it lives in 1Password only.

## Day to day

```bash
ssh mihais-box 'systemctl list-timers "busu-backup*"; journalctl -u busu-backup -n 20'
ssh mihais-box sudo systemctl start busu-backup                        # run now
ssh mihais-box sudo /opt/busu-backup/busu-backup ingest <export.zip>   # keep a manual export, e.g. before an image bump
ssh mihais-box sudo /opt/busu-backup/busu-backup restic snapshots
ssh mihais-box sudo ALLOW_SHRINK=1 /opt/busu-backup/busu-backup nightly # a guarded table shrank on purpose
```

## Restoring

1. Latest export: `/mnt/hdd/backups/busu-convex/daily` on mihais-box. If the box is gone, from any machine with restic, the R2 keys and the password: `restic -r s3:https://<account-id>.r2.cloudflarestorage.com/busu-backups/convex-prod restore latest --target <dir>` (`AWS_DEFAULT_REGION=auto`).
2. `python3 infra/convex/export-manifest.py <zip>`: its `archive_sha256` must match the `.json` next to the zip.
3. Into a fresh deployment: [`infra/README.md`](../README.md#restoring-into-a-fresh-deployment), from step 2. Convex env vars come from 1Password; an export doesn't carry them.

The drill imports into a container on mihais-box bound to localhost, never into dev, so prod's emails don't land on a shared deployment and dev keeps working. `journalctl -u busu-backup-drill` has each result.

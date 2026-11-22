# ETA history

Finished trip runs, ETA errors and daily ETA accuracy, kept forever in DuckDB on mihais-box (BUSU-121). Prod Convex only keeps the days it needs live. Its row count drives its memory and backup cost, so the long history lives here. The code is [`packages/history`](../../packages/history); prod's side is the internal query `history:page` (`packages/backend/convex/history.ts`).

The box pulls from prod and prod never pushes, so prod never waits on the box. A pull starts at the newest row it already has and reads windows of at most 6 hours (`_creationTime` range), so no request asks prod for more than a window. Re-pulled rows are ignored, and a day's accuracy row is replaced. If the box is off for longer than prod keeps a table, history gets a gap.

| Job (systemd on mihais-box) | When | Does | Alerts |
|---|---|---|---|
| `busu-history-pull.timer` | every 15 min (:07, :22, :37, :52) | pulls `tripRuns`, `etaErrors`, `etaAccuracyDaily`, then pings the heartbeat | Better Stack heartbeat `busu history pull` (15 min + 45 min grace) |
| `busu-history-archive.timer` | Tue 09:00 UTC | each closed service week (Mon–Sun) of runs and errors as Parquet to R2, written once; a fresh copy of the daily accuracy | ntfy via `mihais-box-failed@` |

## On the box

- `/opt/busu-history`: `busu-history` (also at `/usr/local/bin`), the package sources, `@duckdb/node-api` and a pinned `bun`
- `/etc/busu-history/busu-history.conf`: `CONVEX_URL`, `HISTORY_DB`, R2 endpoint, bucket and prefix, from [`busu-history.conf.example`](busu-history.conf.example)
- `/etc/busu-history/credentials/` (root, 0600): `convex-admin-key`, `heartbeat-url`. The R2 keys are the backup's (`/etc/busu-backup/credentials/r2-*`).
- `/srv/busu/history/history.duckdb`: the store. The pull runs with prod's tailnet address bound over `/etc/hosts`, the same way the backup does.
- R2: `busu-backups/history/<table>/week=<monday>.parquet` and `history/eta_accuracy_daily.parquet`

## Install or update

From a checkout on the mac:

```bash
rsync -a --delete --exclude node_modules --relative infra/history packages/history mihais-box:busu-history-src/
ssh mihais-box sudo busu-history-src/infra/history/install.sh
```

The timers stay off until the admin key is in place:

```bash
ssh mihais-box 'sudo install -m 600 /dev/stdin /etc/busu-history/credentials/convex-admin-key' < ~/.convex-selfhost/prod-admin-key
ssh mihais-box sudo busu-history-src/infra/history/install.sh
```

## Day to day

```bash
mise run history:pull                                   # pull now, show the log
mise run history:sql "select service_date, count(*) from trip_runs group by 1 order by 1"
ssh mihais-box sudo busu-history counts
ssh mihais-box 'systemctl list-timers "busu-history*"; journalctl -u busu-history-pull -n 20'
```

The pull, the archive and queries take turns on one lock, since DuckDB allows one writer per file. A query opens the store read-only with file access off, so it can't read or write anything else on the box.

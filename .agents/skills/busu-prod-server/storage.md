# SQLite and backup diagnosis

## Convex on disk

- One SQLite file per deployment, **rollback journal (`journal_mode=delete`), not WAL**: Litestream and other WAL streamers don't apply; a copy of a running DB is not guaranteed consistent.
- Tables `documents` (every revision: `id, ts, table_id, json_value, deleted`) and `indexes` (every index entry, ~4–5 per document). Index rows are most of the file: ~2 KB on disk per live document.
- History is capped by `DOCUMENT_RETENTION_DELAY` (prod 6 h, dev 1 h). Check it holds: revisions ≈ documents.
- To size tables, stop dev (`infra/convex/dev-box.sh down`), copy `db.sqlite3` from the `busu-convex-dev_data` volume on mihais-box and query it locally with `sqlite3 -readonly`. Table names come from `_tables` rows: `json_extract(json_value,'$.name')`. Don't run scans against prod's live file.
- `storage/exports/` keeps every export zip Convex ever made; the nightly backup deletes all but the newest.

## The nightly backup

`busu-backup.timer` on the vps, 01:30 UTC: `convex export` → checks → R2 `busu-backups/prod/daily/` (14-day lifecycle rule) → heartbeat `busu prod backup` (`infra/backups/README.md`). The export runs **inside the prod backend**: it walks every table at one snapshot and writes a zip into `storage/exports` while prod keeps serving. On the December image (`17e3bda`, BUSU-116) that takes ~30 s and peaks around 360 MiB.

The September image read SQLite ranges without a LIMIT, so memory grew with the row count and an export cost O(n²) per table. On 2026-11-21/22, ~520k documents took 19 min, pushed the backend past 3 GiB and the kernel OOM-killed it (prod 404s for ~2 h, then a reboot). If exports get slow or memory climbs again after an image bump, that bug is back: check document counts and free memory before running one by hand.

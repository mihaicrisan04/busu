import type { HistoryTable, Row, Store } from "./store";

const HOUR = 60 * 60_000;
const DAY = 24 * HOUR;

export const PAGE = 4000;
// rows younger than this may still be committing; the next pull takes them
export const SETTLE_MS = 5 * 60_000;

type Plan = { window: number | null; backfillMs: number | null };

// Runs and errors are big tables: pulled in windows, so a backfill never asks
// prod for more than a few hours at a time, from a little before what prod
// still keeps (70 and 14 days). Accuracy is a few rows a day, kept for months.
export const PLANS: Record<HistoryTable, Plan> = {
  tripRuns: { window: 6 * HOUR, backfillMs: 75 * DAY },
  etaErrors: { window: 6 * HOUR, backfillMs: 20 * DAY },
  etaAccuracyDaily: { window: null, backfillMs: null },
};

export type Page = (args: {
  table: HistoryTable;
  from: number;
  to: number;
  limit: number;
}) => Promise<Row[]>;

// Copies what prod created since the newest kept row of `table`, up to
// `SETTLE_MS` ago. Rerunning is safe: a re-pulled row is ignored or replaced.
export async function pullTable(
  store: Store,
  page: Page,
  table: HistoryTable,
  now = Date.now(),
) {
  const { window, backfillMs } = PLANS[table];
  const end = now - SETTLE_MS;
  let from = (await store.cursor(table)) ?? (backfillMs ? now - backfillMs : 0);
  let pulled = 0;
  while (from < end) {
    const to = window ? Math.min(from + window, end) : end;
    const rows = await page({ table, from, to, limit: PAGE });
    await store.write(table, rows);
    pulled += rows.length;
    if (rows.length < PAGE) {
      from = to;
      continue;
    }
    const last = rows[rows.length - 1]._creationTime;
    if (last <= from) {
      throw new Error(
        `${table}: a full page created at ${from}, can't move on`,
      );
    }
    from = last;
  }
  return pulled;
}

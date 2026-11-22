import { type HistoryTable, type Store, TABLES } from "./store";

const DAY = 24 * 60 * 60_000;
const WEEKLY: HistoryTable[] = ["tripRuns", "etaErrors"];

export type Upload = (key: string, file: string) => Promise<void>;

// Off-site copy of the store: each closed service week of runs and errors as
// its own Parquet object, written once, plus a fresh copy of the daily
// accuracy. A week counts as closed once the pull has gone a day past its end,
// so late runs of a Sunday are in it.
export async function archive(store: Store, upload: Upload) {
  const uploaded: string[] = [];
  for (const table of WEEKLY) {
    const cursor = await store.cursor(table);
    if (cursor === null) continue;
    const until = new Date(cursor - DAY).toISOString().slice(0, 10);
    for (const week of await store.unarchivedWeeks(table, until)) {
      const key = `${TABLES[table].name}/week=${week}.parquet`;
      await upload(key, await store.exportParquet(table, week));
      await store.markArchived(table, week);
      uploaded.push(key);
    }
  }
  const key = `${TABLES.etaAccuracyDaily.name}.parquet`;
  await upload(key, await store.exportParquet("etaAccuracyDaily"));
  uploaded.push(key);
  return uploaded;
}

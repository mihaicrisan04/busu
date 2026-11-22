import { afterEach, beforeEach, expect, test } from "bun:test";
import { PAGE, type Page, pullTable, SETTLE_MS } from "./pull";
import { type HistoryTable, openStore, type Row, type Store } from "./store";

const NOW = Date.UTC(2026, 10, 22, 12);
const MIN = 60_000;

let store: Store;
beforeEach(async () => {
  store = await openStore(":memory:");
});
afterEach(() => store.close());

// prod as the pull sees it: rows by creation time, paged like history:page
function prod(rows: Row[]) {
  const calls: { from: number; to: number }[] = [];
  const page: Page = async ({ from, to, limit }) => {
    calls.push({ from, to });
    return rows
      .filter((row) => row._creationTime >= from && row._creationTime < to)
      .sort((a, b) => a._creationTime - b._creationTime)
      .slice(0, limit);
  };
  return { page, calls };
}

let ids = 0;
const run = (at: number): Row => ({
  _id: `run${ids++}`,
  _creationTime: at,
  serviceDate: "2026-11-22",
  dayKind: "weekday",
  routeId: 24,
  shapeId: "24_0",
  tripId: "24_0_1",
  label: "305",
  startedAt: at - 40 * MIN,
  passes: [
    { i: 0, t: 0 },
    { i: 1, t: 95 },
  ],
});
const error = (at: number): Row => ({
  _id: `err${ids++}`,
  _creationTime: at,
  source: "learned",
  horizonSeconds: 312.5,
  errorSeconds: -41.2,
  at,
});

const kept = (table: HistoryTable) => store.count(table);

test("a first pull backfills what prod keeps, in bounded windows", async () => {
  const rows = [40, 20, 5, 1].map((days) => run(NOW - days * 24 * 60 * MIN));
  const { page, calls } = prod(rows);
  expect(await pullTable(store, page, "tripRuns", NOW)).toBe(4);
  expect(await kept("tripRuns")).toBe(4);
  expect(Math.max(...calls.map(({ from, to }) => to - from))).toBe(
    6 * 60 * MIN,
  );
});

test("the next pull starts at the newest kept row and adds only new ones", async () => {
  const rows = [run(NOW - 60 * MIN), run(NOW - 30 * MIN)];
  const { page, calls } = prod(rows);
  await pullTable(store, page, "tripRuns", NOW);
  rows.push(run(NOW + 10 * MIN));
  calls.length = 0;
  expect(await pullTable(store, page, "tripRuns", NOW + 20 * MIN)).toBe(2);
  expect(calls[0].from).toBe(NOW - 30 * MIN);
  expect(await kept("tripRuns")).toBe(3);
});

test("rows younger than the settle time wait for the next pull", async () => {
  const rows = [run(NOW - SETTLE_MS - 1), run(NOW - SETTLE_MS + 1)];
  const { page } = prod(rows);
  await pullTable(store, page, "tripRuns", NOW);
  expect(await kept("tripRuns")).toBe(1);
  await pullTable(store, page, "tripRuns", NOW + SETTLE_MS);
  expect(await kept("tripRuns")).toBe(2);
});

test("a window with more rows than a page is read page by page", async () => {
  const rows = Array.from({ length: PAGE + 500 }, (_, n) =>
    error(NOW - 60 * MIN + n * 10),
  );
  const { page } = prod(rows);
  await pullTable(store, page, "etaErrors", NOW);
  expect(await kept("etaErrors")).toBe(PAGE + 500);
});

test("a pull that dies halfway keeps its pages, and the rerun finishes without duplicates", async () => {
  const rows = [3, 2, 1].map((days) => run(NOW - days * 24 * 60 * MIN));
  const { page } = prod(rows);
  let failed = false;
  const flaky: Page = async (args) => {
    const second = rows[1]._creationTime;
    if (!failed && args.from <= second && second < args.to) {
      failed = true;
      throw new Error("connection reset");
    }
    return page(args);
  };
  await expect(pullTable(store, flaky, "tripRuns", NOW)).rejects.toThrow();
  const partial = await kept("tripRuns");
  expect(partial).toBe(1);
  await pullTable(store, page, "tripRuns", NOW);
  expect(await kept("tripRuns")).toBe(3);
});

test("rows keep their fields: passes, times and missing optionals", async () => {
  const row = run(NOW - 60 * MIN);
  await pullTable(store, prod([row]).page, "tripRuns", NOW);
  const { rows } = await store.sql(
    `select id, epoch_ms(started_at)::double, passes[2].t, scheduled_departure from trip_runs`,
  );
  expect(rows).toEqual([[row._id, row.startedAt as number, 95, null]]);
});

test("a day's accuracy rolled up again replaces the old numbers", async () => {
  const day = (at: number, maeSeconds: number): Row => ({
    _id: `acc${ids++}`,
    _creationTime: at,
    serviceDate: "2026-11-21",
    dayKind: "saturday",
    source: "learned",
    horizon: "0-5",
    samples: 900,
    maeSeconds,
    p80Seconds: 120,
    biasSeconds: 10,
  });
  const rows = [day(NOW - 120 * MIN, 60)];
  const { page } = prod(rows);
  await pullTable(store, page, "etaAccuracyDaily", NOW);
  // replaceDay deletes the day's rows and inserts new ones in one transaction
  rows.splice(0, 1, day(NOW - 60 * MIN, 45));
  await pullTable(store, page, "etaAccuracyDaily", NOW);
  const { rows: stored } = await store.sql(
    "select mae_seconds from eta_accuracy_daily",
  );
  expect(stored).toEqual([[45]]);
});

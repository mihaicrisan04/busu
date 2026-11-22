import { afterEach, beforeEach, expect, test } from "bun:test";
import { DuckDBInstance } from "@duckdb/node-api";
import { archive } from "./archive";
import { openStore, type Row, type Store } from "./store";

const DAY = 24 * 60 * 60_000;
let store: Store;
beforeEach(async () => {
  store = await openStore(":memory:");
});
afterEach(() => store.close());

let ids = 0;
// a run of `serviceDate`, pulled at `pulledAt`
const run = (serviceDate: string, pulledAt: number): Row => ({
  _id: `run${ids++}`,
  _creationTime: pulledAt,
  serviceDate,
  dayKind: "weekday",
  routeId: 24,
  shapeId: "24_0",
  tripId: "24_0_1",
  label: "305",
  startedAt: pulledAt,
  passes: [{ i: 0, t: 0 }],
});

// uploads into memory, with each Parquet file's row count
function bucket() {
  const objects = new Map<string, number>();
  const upload = async (key: string, file: string) => {
    const db = await (await DuckDBInstance.create(":memory:")).connect();
    const reader = await db.runAndReadAll(
      `select count(*)::integer as n from '${file}'`,
    );
    objects.set(key, reader.getRowObjects()[0].n as number);
  };
  return { objects, upload };
}

test("closed service weeks go up once each, the open one waits", async () => {
  const at = (date: string) => Date.parse(`${date}T12:00:00Z`);
  await store.write("tripRuns", [
    run("2026-11-09", at("2026-11-09")),
    run("2026-11-15", at("2026-11-15")),
    run("2026-11-16", at("2026-11-16")),
    run("2026-11-22", at("2026-11-23") + DAY),
  ]);
  const { objects, upload } = bucket();
  expect(await archive(store, upload)).toEqual([
    "trip_runs/week=2026-11-09.parquet",
    "trip_runs/week=2026-11-16.parquet",
    "eta_accuracy_daily.parquet",
  ]);
  expect(objects.get("trip_runs/week=2026-11-09.parquet")).toBe(2);
  expect(objects.get("trip_runs/week=2026-11-16.parquet")).toBe(2);
  expect(await archive(store, upload)).toEqual(["eta_accuracy_daily.parquet"]);
});

test("a week isn't closed until the pull is a day past its end", async () => {
  const sunday = Date.parse("2026-11-22T20:00:00Z");
  await store.write("tripRuns", [run("2026-11-22", sunday)]);
  const { upload } = bucket();
  expect(await archive(store, upload)).toEqual(["eta_accuracy_daily.parquet"]);
});

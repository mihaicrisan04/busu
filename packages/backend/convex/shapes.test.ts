/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { internal } from "./_generated/api";
import schema from "./schema";

const modules = import.meta.glob("./**/*.ts");
const newTest = () => convexTest(schema, modules);
type TestConvex = ReturnType<typeof newTest>;

type FeedPoint = {
  shape_id: string;
  shape_pt_lat: number;
  shape_pt_lon: number;
  shape_pt_sequence: number;
};

// `n` points of shape `id`; `lat` varies the geometry
const shape = (id: string, n: number, lat = 46.77): FeedPoint[] =>
  Array.from({ length: n }, (_, i) => ({
    shape_id: id,
    shape_pt_lat: lat,
    shape_pt_lon: 23.6 + i / 1000,
    shape_pt_sequence: i + 1,
  }));

let feed: FeedPoint[] = [];
let clock = Date.UTC(2026, 9, 26, 3, 37);

beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.stubEnv("TRANZY_API_BASE_URL", "https://tranzy.test");
  vi.stubEnv("TRANZY_API_KEY", "test-key");
  vi.stubEnv("TRANZY_AGENCY_ID", "2");
  vi.stubGlobal("fetch", async () => new Response(JSON.stringify(feed)));
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

// one nightly run, a day after the previous one
async function run(t: TestConvex, points: FeedPoint[]) {
  feed = points;
  clock += 86_400_000;
  vi.setSystemTime(clock);
  return t.action(internal.tranzy.shapes.fetchShapes, {});
}

const stored = (t: TestConvex) =>
  t.run(async (ctx) => {
    const counts: Record<string, number> = {};
    for (const p of await ctx.db.query("shapes").collect()) {
      counts[p.shapeId] = (counts[p.shapeId] ?? 0) + 1;
    }
    return counts;
  });

const catalog = (t: TestConvex) =>
  t.run(async (ctx) =>
    Object.fromEntries(
      (await ctx.db.query("shapeCatalog").collect()).map((c) => [
        c.shapeId,
        c.pending?.kind ?? null,
      ]),
    ),
  );

describe("fetchShapes", () => {
  test("mirrors each shape with its catalog row", async () => {
    const t = newTest();
    expect(await run(t, [...shape("a", 3), ...shape("b", 2)])).toEqual({
      outcome: "accepted",
      count: 5,
    });
    expect(await stored(t)).toEqual({ a: 3, b: 2 });
    expect(await catalog(t)).toEqual({ a: null, b: null });
  });

  test("an unchanged feed writes no points", async () => {
    const t = newTest();
    await run(t, shape("a", 3));
    const before = await t.run((ctx) => ctx.db.query("shapes").collect());
    const spy = vi.spyOn(console, "log");
    await run(t, shape("a", 3));
    expect(spy).toHaveBeenCalledWith("Shapes sync:", {
      shapes: 1,
      inserted: 0,
      updated: 0,
      deleted: 0,
      held: 0,
    });
    expect(await t.run((ctx) => ctx.db.query("shapes").collect())).toEqual(
      before,
    );
  });

  test("a shape is removed only on its second consecutive absence", async () => {
    const t = newTest();
    await run(t, [...shape("a", 3), ...shape("b", 2)]);

    await run(t, shape("a", 3));
    expect(await stored(t)).toEqual({ a: 3, b: 2 });
    expect(await catalog(t)).toEqual({ a: null, b: "remove" });

    await run(t, shape("a", 3));
    expect(await stored(t)).toEqual({ a: 3 });
    expect(await catalog(t)).toEqual({ a: null });
  });

  test("a reappearing shape clears its pending removal", async () => {
    const t = newTest();
    await run(t, [...shape("a", 3), ...shape("b", 2)]);
    await run(t, shape("a", 3));
    await run(t, [...shape("a", 3), ...shape("b", 2)]);
    await run(t, shape("a", 3));
    expect(await stored(t)).toEqual({ a: 3, b: 2 });
    expect(await catalog(t)).toEqual({ a: null, b: "remove" });
  });

  test("a sharp shrink applies only when the same geometry comes back", async () => {
    const t = newTest();
    await run(t, shape("a", 10));

    await run(t, shape("a", 5));
    expect(await stored(t)).toEqual({ a: 10 });
    expect(await catalog(t)).toEqual({ a: "shrink" });

    // a different truncation replaces the candidate instead of confirming it
    await run(t, shape("a", 5, 46.8));
    expect(await stored(t)).toEqual({ a: 10 });

    await run(t, shape("a", 5, 46.8));
    expect(await stored(t)).toEqual({ a: 5 });
    expect(await catalog(t)).toEqual({ a: null });
  });

  test("a mild shrink applies at once", async () => {
    const t = newTest();
    await run(t, shape("a", 10));
    await run(t, shape("a", 8));
    expect(await stored(t)).toEqual({ a: 8 });
  });

  test("an empty or invalid feed writes nothing", async () => {
    const t = newTest();
    await run(t, shape("a", 3));
    expect(await run(t, [])).toEqual({
      outcome: "degraded",
      reason: "empty feed",
    });
    expect(await run(t, [...shape("a", 2), ...shape("b", 5001)])).toEqual({
      outcome: "degraded",
      reason: "b has 5001 points",
    });
    expect(
      await run(t, [
        ...shape("b", 2),
        { ...shape("b", 1)[0], shape_pt_lat: 91 },
      ]),
    ).toMatchObject({ outcome: "degraded" });
    expect(await stored(t)).toEqual({ a: 3 });
    expect(await catalog(t)).toEqual({ a: null });
  });

  test("any held change makes the run degraded, a mass change says so", async () => {
    const t = newTest();
    const four = ["a", "b", "c", "d"].flatMap((id) => shape(id, 10));
    await run(t, four);
    expect(await run(t, [...shape("a", 3), ...four.slice(10)])).toMatchObject({
      outcome: "degraded",
      reason: "1 of 4 shapes held until the next run confirms",
    });
    expect(await run(t, shape("a", 10))).toMatchObject({
      outcome: "degraded",
      reason: "3 of 4 shapes held until the next run confirms (mass change)",
    });
  });

  test("a run in between restarts a pending removal", async () => {
    const t = newTest();
    await run(t, [...shape("a", 3), ...shape("b", 2)]);
    await run(t, shape("a", 3));
    await run(t, []);
    await run(t, shape("a", 3));
    expect(await stored(t)).toEqual({ a: 3, b: 2 });
    await run(t, shape("a", 3));
    expect(await stored(t)).toEqual({ a: 3 });
  });

  test("a run in between restarts a pending shrink", async () => {
    const t = newTest();
    await run(t, shape("a", 10));
    await run(t, shape("a", 5));
    await run(t, [...shape("a", 5), ...shape("b", 5001)]);
    await run(t, shape("a", 5));
    expect(await stored(t)).toEqual({ a: 10 });
    await run(t, shape("a", 5));
    expect(await stored(t)).toEqual({ a: 5 });
  });

  test("decisions read stored points, not a stale catalog", async () => {
    const t = newTest();
    // as after a rollback: points written by the old sync, no catalog row
    await t.run(async (ctx) => {
      for (const p of shape("a", 10)) {
        await ctx.db.insert("shapes", {
          shapeId: p.shape_id,
          shapePtLat: p.shape_pt_lat,
          shapePtLon: p.shape_pt_lon,
          shapePtSequence: p.shape_pt_sequence,
        });
      }
    });
    await run(t, shape("a", 3));
    expect(await stored(t)).toEqual({ a: 10 });
    expect(await catalog(t)).toEqual({ a: "shrink" });
  });
});

describe("syncShape", () => {
  test("a run older than the shape's last sync writes nothing", async () => {
    const t = newTest();
    const sync = (lat: number, runStartedAt: number) =>
      t.mutation(internal.shapes.syncShape, {
        shapeId: "a",
        points: [{ shapePtSequence: 1, shapePtLat: lat, shapePtLon: 23.6 }],
        fingerprint: String(lat),
        runStartedAt,
      });
    await sync(46.8, 2_000);
    await sync(46.7, 1_000);
    const [point] = await t.run((ctx) => ctx.db.query("shapes").collect());
    expect(point.shapePtLat).toBe(46.8);
    const [entry] = await t.run((ctx) =>
      ctx.db.query("shapeCatalog").collect(),
    );
    expect(entry.syncedAt).toBe(2_000);
  });
});

describe("removeShape", () => {
  test("is a no-op for a run older than the shape's last sync", async () => {
    const t = newTest();
    await t.mutation(internal.shapes.syncShape, {
      shapeId: "a",
      points: [{ shapePtSequence: 1, shapePtLat: 46.7, shapePtLon: 23.6 }],
      fingerprint: "x",
      runStartedAt: 2_000,
    });
    for (let i = 0; i < 2; i++) {
      expect(
        await t.mutation(internal.shapes.removeShape, {
          shapeId: "a",
          runStartedAt: 1_000,
        }),
      ).toEqual({ deleted: 0, held: false });
    }
    expect(await stored(t)).toEqual({ a: 1 });
  });

  test("deletes a legacy shape without a catalog row at once", async () => {
    const t = newTest();
    await t.run((ctx) =>
      ctx.db.insert("shapes", {
        shapeId: "legacy",
        shapePtLat: 46.7,
        shapePtLon: 23.6,
        shapePtSequence: 1,
      }),
    );
    expect(
      await t.mutation(internal.shapes.removeShape, {
        shapeId: "legacy",
        runStartedAt: Date.now(),
      }),
    ).toEqual({ deleted: 1, held: false });
    expect(await stored(t)).toEqual({});
  });
});

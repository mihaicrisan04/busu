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

  test("a held change is confirmed an hour later, not the next night", async () => {
    const t = newTest();
    await run(t, shape("a", 10));
    await run(t, shape("a", 3));
    const confirmations = () =>
      t.run(async (ctx) =>
        (await ctx.db.system.query("_scheduled_functions").collect()).map(
          (job) => ({ at: job.scheduledTime - clock, args: job.args[0] }),
        ),
      );
    expect(await confirmations()).toEqual([
      { at: 3_600_000, args: { scheduled: true, confirming: true } },
    ]);

    vi.setSystemTime(clock + 3_600_000);
    expect(
      await t.action(internal.tranzy.shapes.fetchShapes, { confirming: true }),
    ).toMatchObject({ outcome: "accepted" });
    expect(await stored(t)).toEqual({ a: 3 });
  });

  test("a confirming run that holds again leaves it to the next night", async () => {
    const t = newTest();
    await run(t, shape("a", 10));
    feed = shape("a", 3);
    vi.setSystemTime(clock + 3_600_000);
    await t.action(internal.tranzy.shapes.fetchShapes, { confirming: true });
    const scheduled = await t.run((ctx) =>
      ctx.db.system.query("_scheduled_functions").collect(),
    );
    expect(scheduled).toEqual([]);
    expect(await catalog(t)).toEqual({ a: "shrink" });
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

describe("run ordering", () => {
  const begin = (t: TestConvex, startedAt: number) =>
    t.mutation(internal.syncHealth.begin, { job: "sync-shapes", startedAt });

  test("a run that died in between restarts a pending removal", async () => {
    const t = newTest();
    await run(t, [...shape("a", 3), ...shape("b", 2)]);
    await run(t, shape("a", 3));
    // a run that began and crashed before recording anything
    clock += 3_600_000;
    await begin(t, clock);
    await run(t, shape("a", 3));
    expect(await stored(t)).toEqual({ a: 3, b: 2 });
    await run(t, shape("a", 3));
    expect(await stored(t)).toEqual({ a: 3 });
  });

  test("a run a newer one replaced writes nothing", async () => {
    const t = newTest();
    await begin(t, 1_000);
    await begin(t, 2_000);
    const point = { shapePtSequence: 1, shapePtLat: 46.7, shapePtLon: 23.6 };
    await expect(
      t.mutation(internal.shapes.syncShape, {
        shapeId: "a",
        points: [point],
        fingerprint: "x",
        runStartedAt: 1_000,
      }),
    ).rejects.toThrow("superseded");
    expect(await stored(t)).toEqual({});
  });

  test("an older run can't bring back a shape a newer one removed", async () => {
    const t = newTest();
    await run(t, [...shape("a", 3), ...shape("b", 2)]);
    await run(t, shape("a", 3));
    const older = clock + 1_000;
    await run(t, shape("a", 3));
    expect(await stored(t)).toEqual({ a: 3 });
    await expect(
      t.mutation(internal.shapes.syncShape, {
        shapeId: "b",
        points: [{ shapePtSequence: 1, shapePtLat: 46.7, shapePtLon: 23.6 }],
        fingerprint: "x",
        runStartedAt: older,
      }),
    ).rejects.toThrow("superseded");
    expect(await stored(t)).toEqual({ a: 3 });
  });
});

describe("removeLegacyShape", () => {
  test("deletes a shape stored before the catalog, never a tracked one", async () => {
    const t = newTest();
    await run(t, shape("a", 3));
    await t.run((ctx) =>
      ctx.db.insert("shapes", {
        shapeId: "legacy",
        shapePtLat: 46.7,
        shapePtLon: 23.6,
        shapePtSequence: 1,
      }),
    );
    expect(
      await t.mutation(internal.shapes.removeLegacyShape, {
        shapeId: "legacy",
      }),
    ).toEqual({ deleted: 1 });
    await expect(
      t.mutation(internal.shapes.removeLegacyShape, { shapeId: "a" }),
    ).rejects.toThrow("in the catalog");
    expect(await stored(t)).toEqual({ a: 3 });
  });
});

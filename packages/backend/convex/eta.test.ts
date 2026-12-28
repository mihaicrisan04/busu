/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { api, internal } from "./_generated/api";
import { stopArrivalRows } from "./arrivals";
import { summarizeErrors } from "./etaAccuracy";
import {
  ALL_HOURS,
  addSample,
  advance,
  buildChain,
  hourBucket,
  lastFixAt,
  predictSeconds,
  project,
  segmentSamples,
  stopPasses,
} from "./etaModel";
import { loadNetwork } from "./network";
import schema from "./schema";
import { vehicleMoves } from "./vehicles";

const modules = import.meta.glob("./**/*.ts");
const newTest = () => convexTest(schema, modules);
type TestConvex = ReturnType<typeof newTest>;

// Monday 2026-11-02 12:00 in Bucharest
const NOW = Date.UTC(2026, 10, 2, 10);
const MONDAY_NOON = hourBucket({ serviceDay: "lv", minutes: 12 * 60 });

// five stops due north, 0.005° (≈ 556 m) apart
const LATS = [46.74, 46.745, 46.75, 46.755, 46.76];
const STOP_KM = 0.556;
const stops = LATS.map((lat, i) => ({
  stopId: 100 + i,
  name: `Stop ${i}`,
  lat,
  lon: 23.6,
}));
const chain = buildChain(stops);

async function seedLine(t: TestConvex) {
  await t.run(async (ctx) => {
    await ctx.db.insert("agencies", {
      agencyId: 2,
      agencyName: "CTP Cluj",
      agencyTimezone: "Europe/Bucharest",
    });
    await ctx.db.insert("routes", {
      routeId: 25,
      agencyId: 2,
      routeShortName: "25",
      routeLongName: "",
      routeType: 3,
    });
    await ctx.db.insert("trips", {
      routeId: 25,
      tripId: "25_0",
      tripHeadsign: "Unirii",
      directionId: 0,
      shapeId: "S25",
    });
    for (const [i, stop] of stops.entries()) {
      await ctx.db.insert("stops", {
        stopId: stop.stopId,
        stopName: stop.name,
        stopLat: stop.lat,
        stopLon: stop.lon,
      });
      await ctx.db.insert("stopTimes", {
        tripId: "25_0",
        stopId: stop.stopId,
        stopSequence: i,
      });
    }
  });
}

const insertVehicle = (
  t: TestConvex,
  label: string,
  lat: number,
  at = NOW,
  lon = 23.6,
) =>
  t.run((ctx) =>
    ctx.db.insert("vehicles", {
      label,
      latitude: lat,
      longitude: lon,
      timestamp: new Date(at).toISOString(),
      routeId: 25,
      tripId: "25_0",
    }),
  );

// line 25 calling these stops in order, stop 10i placed at `place(i)`:
// along the equator 0.005° (≈ 556 m) apart unless said otherwise
async function seedCalls(
  t: TestConvex,
  calls: number[],
  place = (i: number): [number, number] => [0, i * 0.005],
) {
  await seedLine(t);
  await t.run(async (ctx) => {
    for (const row of await ctx.db.query("stops").collect()) {
      const [stopLat, stopLon] = place(row.stopId - 100);
      await ctx.db.patch(row._id, { stopLat, stopLon });
    }
    for (const row of await ctx.db.query("stopTimes").collect()) {
      await ctx.db.delete(row._id);
    }
    for (const [i, stopId] of calls.entries()) {
      await ctx.db.insert("stopTimes", {
        tripId: "25_0",
        stopId,
        stopSequence: i,
      });
    }
  });
}

// bus 851 fixed at these [lat, lon] points, one every `stepMs`; the last
// fix's time
async function learnPath(
  t: TestConvex,
  points: [number, number][],
  stepMs = 20_000,
) {
  for (let i = 1; i < points.length; i++) {
    const [fromLat, fromLon] = points[i - 1];
    const [toLat, toLon] = points[i];
    vi.setSystemTime(NOW + i * stepMs);
    await t.mutation(internal.etaLearning.learn, {
      moves: [
        {
          label: "851",
          tripId: "25_0",
          from: { lat: fromLat, lon: fromLon, at: NOW + (i - 1) * stepMs },
          to: { lat: toLat, lon: toLon, at: NOW + i * stepMs },
        },
      ],
    });
  }
  return NOW + (points.length - 1) * stepMs;
}

// bus 851, last fixed at `from` on 25_0 at `at`, shows up 20 s later on its
// next trip at `to`
const switchTrip = (
  t: TestConvex,
  [fromLat, fromLon]: [number, number],
  [toLat, toLon]: [number, number],
  at: number,
) => {
  vi.setSystemTime(at + 20_000);
  return t.mutation(internal.etaLearning.learn, {
    moves: [
      {
        label: "851",
        tripId: "25_0",
        from: { lat: fromLat, lon: fromLon, at },
        to: { lat: toLat, lon: toLon, at: at + 20_000 },
        endsTrip: true,
      },
    ],
  });
};

const progress = (t: TestConvex) =>
  t.run((ctx) => ctx.db.query("etaProgress").first());

const learnedSeconds = (t: TestConvex) =>
  t.run(async (ctx) =>
    Object.fromEntries(
      (await ctx.db.query("segmentStats").collect())
        .filter((s) => s.bucket === ALL_HOURS)
        .map((s) => [`${s.fromStopId}-${s.toStopId}`, s.seconds]),
    ),
  );

beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(NOW);
});

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe("etaModel", () => {
  test("projects a position onto the stop chain", () => {
    const position = project(chain, 46.7475, 23.601);
    expect(position?.segIdx).toBe(1);
    expect(position?.fraction).toBeCloseTo(0.5, 2);
    expect(position?.progressKm).toBeCloseTo(1.5 * STOP_KM, 2);
    expect(position?.offKm).toBeCloseTo(0.076, 2);
  });

  test("interpolates the moment each stop was passed", () => {
    const passes = stopPasses(
      chain,
      { progressKm: 0.5 * STOP_KM, at: 0 },
      { progressKm: 2.5 * STOP_KM, at: 120_000 },
    );
    expect(passes.map((p) => p.stopIdx)).toEqual([1, 2]);
    expect(passes[0].at).toBeCloseTo(30_000, -2);
    expect(passes[1].at).toBeCloseTo(90_000, -2);
    expect(
      stopPasses(
        chain,
        { progressKm: 2, at: 0 },
        { progressKm: 1, at: 20_000 },
      ),
    ).toEqual([]);
  });

  test("splits time across skipped stops and drops implausible speeds", () => {
    const split = segmentSamples(chain, 1, 0, 3, 120_000);
    expect(split.map((s) => [s.fromStopId, s.toStopId])).toEqual([
      [101, 102],
      [102, 103],
    ]);
    expect(split[0].seconds).toBeCloseTo(60, 0);
    // 556 m in 10 s is 200 km/h; in 30 min it's a parked bus
    expect(segmentSamples(chain, 0, 0, 1, 10_000)).toEqual([]);
    expect(segmentSamples(chain, 0, 0, 1, 30 * 60_000)).toEqual([]);
    expect(segmentSamples(chain, 0, 0, 4, 240_000)).toEqual([]);
  });

  test("the running estimate shrugs off an outlier once it has samples", () => {
    let estimate = addSample(undefined, 60);
    estimate = addSample(estimate, 70);
    estimate = addSample(estimate, 50);
    expect(estimate).toEqual({ seconds: 60, samples: 3 });
    const after = addSample(estimate, 600);
    expect(after.seconds).toBeLessThanOrEqual(60 + 0.25 * 60);
  });

  test("predicts with learned segments only where every one is known", () => {
    const position = project(chain, 46.7425, 23.6);
    if (!position) throw new Error("no projection");
    const estimate = predictSeconds(chain, position, 3, () => undefined);
    expect(estimate.source).toBe("estimate");
    expect(estimate.seconds).toBeCloseTo(((2.5 * STOP_KM) / 18) * 3600, -1);

    const learned = predictSeconds(chain, position, 3, () => 40);
    expect(learned).toEqual({ seconds: 100, source: "learned" });

    const partly = predictSeconds(chain, position, 3, (from) =>
      from === 101 ? 40 : undefined,
    );
    expect(partly.source).toBe("estimate");
  });

  test("follows a circular route onto its closing leg", () => {
    const loop = buildChain(
      [
        [0, 0],
        [0, 0.01],
        [0.01, 0.01],
        [0, 0],
      ].map(([lat, lon], i) => ({ stopId: i, name: `${i}`, lat, lon })),
    );
    const from = project(loop, 0.005, 0.005, 2);
    const to = from && advance(loop, from, 0.001, 0.001);
    expect(to?.segIdx).toBe(2);
    expect(to?.progressKm).toBeGreaterThan(from?.progressKm ?? Infinity);
  });

  test("buckets share weekday hours and split weekends", () => {
    expect(hourBucket({ serviceDay: "lv", minutes: 8 * 60 + 30 })).toBe(8);
    expect(hourBucket({ serviceDay: "s", minutes: 8 * 60 })).toBe(32);
    expect(hourBucket({ serviceDay: "d", minutes: 25 * 60 })).toBe(49);
  });
});

describe("vehicleMoves", () => {
  const fix = (label: string, lat: number, at: number, tripId = "25_0") => ({
    label,
    tripId,
    latitude: lat,
    longitude: 23.6,
    timestamp: new Date(at).toISOString(),
  });

  test("pairs fixes of the same vehicle, onto its next trip too", () => {
    const moves = vehicleMoves(
      [
        fix("1", 46.74, NOW - 20_000),
        fix("2", 46.74, NOW - 20_000),
        fix("3", 46.74, NOW - 20_000, "other"),
        fix("4", 46.74, NOW - 10 * 60_000),
        fix("5", 46.74, NOW),
      ],
      [
        fix("1", 46.741, NOW),
        fix("2", 46.74, NOW - 20_000), // no new fix
        fix("3", 46.741, NOW),
        fix("4", 46.741, NOW),
        fix("5", 46.741, NOW),
        fix("6", 46.741, NOW),
      ],
      NOW,
    );
    expect(moves).toEqual([
      {
        label: "1",
        tripId: "25_0",
        from: { lat: 46.74, lon: 23.6, at: NOW - 20_000 },
        to: { lat: 46.741, lon: 23.6, at: NOW },
      },
      {
        label: "3",
        tripId: "other",
        from: { lat: 46.74, lon: 23.6, at: NOW - 20_000 },
        to: { lat: 46.741, lon: 23.6, at: NOW },
        endsTrip: true,
      },
    ]);
  });
});

describe("learn", () => {
  // a bus doing one stop a minute, a fix every 20 s, starting mid-segment 0
  const drive = async (t: TestConvex, label: string, ticks: number) => {
    const latAt = (i: number) => 46.7425 + (i * 0.005) / 3;
    for (let i = 0; i < ticks; i++) {
      vi.setSystemTime(NOW + (i + 1) * 20_000);
      await t.mutation(internal.etaLearning.learn, {
        moves: [
          {
            label,
            tripId: "25_0",
            from: { lat: latAt(i), lon: 23.6, at: NOW + i * 20_000 },
            to: { lat: latAt(i + 1), lon: 23.6, at: NOW + (i + 1) * 20_000 },
          },
        ],
      });
    }
  };

  test("records the time between stop passes per hour and across hours", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    await drive(t, "851", 9); // passes stops 1, 2 and 3

    const stats = await t.run((ctx) => ctx.db.query("segmentStats").collect());
    expect(
      stats.map((s) => [s.bucket, s.fromStopId, s.toStopId, s.samples]).sort(),
    ).toEqual(
      [
        [ALL_HOURS, 101, 102, 1],
        [ALL_HOURS, 102, 103, 1],
        [MONDAY_NOON, 101, 102, 1],
        [MONDAY_NOON, 102, 103, 1],
      ].sort(),
    );
    for (const s of stats) expect(s.seconds).toBeCloseTo(60, 0);
    expect(
      await t.run((ctx) => ctx.db.query("etaProgress").first()),
    ).toMatchObject({ label: "851", tripId: "25_0", passedIdx: 3 });
  });

  test("starts over when the vehicle changes trip", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    await t.run((ctx) =>
      ctx.db.insert("etaProgress", {
        label: "851",
        tripId: "previous",
        passedIdx: 0,
        passedAt: NOW - 60_000,
        updatedAt: NOW - 60_000,
      }),
    );
    await drive(t, "851", 3); // passes stop 1 only
    expect(
      await t.run((ctx) => ctx.db.query("segmentStats").collect()),
    ).toEqual([]);
  });

  test("checks sampled predictions against the observed pass", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0); // always predict the next stop
    await drive(t, "851", 9);

    const errors = await t.run((ctx) => ctx.db.query("etaErrors").collect());
    expect(errors.length).toBeGreaterThan(0);
    // 18 km/h is slower than this bus: it always comes early
    for (const e of errors) {
      expect(e.source).toBe("estimate");
      expect(e.errorSeconds).toBeLessThan(0);
      expect(e).toMatchObject({
        routeId: 25,
        serviceDate: "2026-11-02",
        slot: 24,
      });
      expect(stops.map((s) => s.stopId)).toContain(e.stopId);
    }
    const accuracy = await t.query(internal.etaAccuracy.etaAccuracy, {});
    expect(accuracy).toEqual([
      expect.objectContaining({
        source: "estimate",
        horizon: "0-5 min",
        samples: errors.length,
      }),
    ]);
  });

  const segmentRows = (t: TestConvex) =>
    t.run(async (ctx) =>
      (await ctx.db.query("segmentStats").collect())
        .filter((s) => s.bucket === ALL_HOURS)
        .map((s) => [s.fromStopId, s.toStopId, s.samples])
        .sort(),
    );

  test("learns the next run of the same trip, after a gap or a finished run", async () => {
    for (const previous of [
      { passedIdx: 4, passedAt: NOW - 60_000 }, // finished the trip
      { passedIdx: 3, passedAt: NOW - 20 * 60_000 }, // lost track of it
      { passedIdx: 3, passedAt: NOW - 60_000 }, // now back behind it
    ]) {
      const t = newTest();
      await seedLine(t);
      vi.spyOn(Math, "random").mockReturnValue(0.99);
      await t.run((ctx) =>
        ctx.db.insert("etaProgress", {
          label: "851",
          tripId: "25_0",
          ...previous,
          updatedAt: previous.passedAt,
        }),
      );
      await drive(t, "851", 9);
      expect(await segmentRows(t)).toEqual([
        [101, 102, 1],
        [102, 103, 1],
      ]);
    }
  });

  test("learns the first segment from the moment the bus leaves its terminal", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    const step = 0.005 / 3; // a third of a segment per 20 s fix
    const lats = [46.74, 46.74, 46.74, 46.74 + step, 46.74 + 2 * step];
    lats.push(46.74 + 3 * step, 46.74 + 4 * step);
    for (let i = 1; i < lats.length; i++) {
      vi.setSystemTime(NOW + i * 20_000);
      await t.mutation(internal.etaLearning.learn, {
        moves: [
          {
            label: "851",
            tripId: "25_0",
            from: { lat: lats[i - 1], lon: 23.6, at: NOW + (i - 1) * 20_000 },
            to: { lat: lats[i], lon: 23.6, at: NOW + i * 20_000 },
          },
        ],
      });
    }
    const [first] = await t.run((ctx) =>
      ctx.db.query("segmentStats").collect(),
    );
    expect(first).toMatchObject({ fromStopId: 100, toStopId: 101 });
    // the 40 s of layover at the terminal don't count
    expect(first.seconds).toBeCloseTo(60, 0);
  });

  test("a learn job that runs late doesn't undo newer progress", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    const latAt = (i: number) => 46.7425 + (i * 0.005) / 3;
    const move = (i: number) => ({
      label: "851",
      tripId: "25_0",
      from: { lat: latAt(i), lon: 23.6, at: NOW + i * 20_000 },
      to: { lat: latAt(i + 1), lon: 23.6, at: NOW + (i + 1) * 20_000 },
    });
    vi.setSystemTime(NOW + 200_000);
    const learn = (i: number) =>
      t.mutation(internal.etaLearning.learn, { moves: [move(i)] });
    // the sync after stop 3 is learned before the one leading up to it
    for (const i of [0, 1, 2, 3, 4, 5, 7]) await learn(i);
    const progress = () => t.run((ctx) => ctx.db.query("etaProgress").first());
    const passedStop3 = await progress();
    expect(passedStop3).toMatchObject({ passedIdx: 3 });

    expect(await learn(6)).toMatchObject({ outOfOrder: 1 });
    expect(await learn(2)).toMatchObject({ outOfOrder: 1 });
    expect(await progress()).toEqual(passedStop3);
    expect(await segmentRows(t)).toEqual([
      [101, 102, 1],
      [102, 103, 1],
    ]);
  });
});

describe("summarizeErrors", () => {
  test("MAE, p80 and bias per source and horizon", () => {
    const rows = [10, -20, 30, -40, 100].map((errorSeconds) => ({
      source: "learned" as const,
      horizonSeconds: 400,
      errorSeconds,
    }));
    expect(summarizeErrors(rows)).toEqual([
      {
        source: "learned",
        horizon: "5-10 min",
        samples: 5,
        maeSeconds: 40,
        p80Seconds: 40,
        biasSeconds: 16,
      },
    ]);
  });
});

describe("stopArrivals", () => {
  test("estimates from the flat speed until segments are learned", async () => {
    const t = newTest();
    await seedLine(t);
    const fixAt = NOW - 30_000;
    await insertVehicle(t, "851", 46.7425, fixAt);

    const [estimate] = await t.query(api.queries.stopArrivals, {
      stopId: 103,
    });
    expect(estimate).toMatchObject({
      label: "851",
      routeShortName: "25",
      etaSource: "estimate",
      positionAt: fixAt,
      // 1.39 km at 18 km/h is 278 s, counted from the fix 30 s ago
      etaMinutes: 4,
      stopsAway: 2,
    });
    expect(Object.keys(estimate)).not.toContain("arrivesAt");

    await t.run(async (ctx) => {
      for (const [from, to] of [
        [100, 101],
        [101, 102],
        [102, 103],
      ]) {
        await ctx.db.insert("segmentStats", {
          routeId: 25,
          shapeId: "S25",
          fromStopId: from,
          toStopId: to,
          bucket: ALL_HOURS,
          seconds: 60,
          samples: 3,
          updatedAt: NOW,
        });
      }
    });
    const [learned] = await t.query(api.queries.stopArrivals, { stopId: 103 });
    // 30 + 60 + 60 s from the fix, 30 s ago
    expect(learned).toMatchObject({ etaSource: "learned", etaMinutes: 2 });
  });

  test("keeps a bus at the stop and drops one past it", async () => {
    const t = newTest();
    await seedLine(t);
    await insertVehicle(t, "at", 46.7552);
    await insertVehicle(t, "past", 46.758);
    const rows = await t.query(api.queries.stopArrivals, { stopId: 103 });
    expect(rows).toEqual([
      expect.objectContaining({ label: "at", etaMinutes: 0, stopsAway: 0 }),
    ]);
  });

  test("a bus beside the stop but off to the side isn't at it", async () => {
    const t = newTest();
    await seedLine(t);
    // level with stop 3, 270 m and 760 m east of the route
    await insertVehicle(t, "aside", 46.755, NOW, 23.6035);
    await insertVehicle(t, "street over", 46.755, NOW, 23.61);
    const rows = await t.run(async (ctx) =>
      stopArrivalRows(ctx, await loadNetwork(ctx, Date.now()), 103),
    );
    expect(rows).toEqual([
      expect.objectContaining({ label: "aside", atStop: false }),
    ]);
  });

  test("on a trip that comes back the same way, a bus is where its run is", async () => {
    const t = newTest();
    await seedLine(t);
    // out along the line and back: 100 101 102 101 100
    await t.run(async (ctx) => {
      await ctx.db.insert("trips", {
        routeId: 25,
        tripId: "25_loop",
        tripHeadsign: "Loop",
        directionId: 0,
        shapeId: "S25L",
      });
      for (const [i, stopId] of [100, 101, 102, 101, 100].entries()) {
        await ctx.db.insert("stopTimes", {
          tripId: "25_loop",
          stopId,
          stopSequence: i,
        });
      }
      await ctx.db.insert("vehicles", {
        label: "851",
        latitude: 46.747,
        longitude: 23.6,
        timestamp: new Date(NOW).toISOString(),
        routeId: 25,
        tripId: "25_loop",
      });
      // it went past the far end a minute ago, on its way back
      await ctx.db.insert("etaProgress", {
        label: "851",
        tripId: "25_loop",
        passedIdx: 2,
        passedAt: NOW - 60_000,
        updatedAt: NOW - 60_000,
      });
    });
    const back = await t.query(api.queries.stopArrivals, { stopId: 101 });
    // 222 m to go on the way back, not 890 m from the way out
    expect(back).toEqual([
      expect.objectContaining({ label: "851", etaMinutes: 1, stopsAway: 0 }),
    ]);
    expect(await t.query(api.queries.stopArrivals, { stopId: 102 })).toEqual(
      [],
    );
  });
});

describe("a trip out and back along the same street", () => {
  // called 100 101 102 101 100
  const seedOutAndBack = (t: TestConvex) =>
    seedCalls(t, [100, 101, 102, 101, 100]);

  // a fix every 20 s at these longitudes
  const learnAlong = (t: TestConvex, lons: number[]) =>
    learnPath(
      t,
      lons.map((lon) => [0, lon]),
    );

  test("turns at the far end without a fix right at it", async () => {
    const t = newTest();
    await seedOutAndBack(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    const lons = [0, 0.0025, 0.0051, 0.0075, 0.0099, 0.008, 0.007, 0.006];
    const at = await learnAlong(t, lons);

    expect(await progress(t)).toMatchObject({ passedIdx: 2 });
    const learned = await t.run(async (ctx) =>
      (await ctx.db.query("segmentStats").collect())
        .filter((s) => s.bucket === ALL_HOURS)
        .map((s) => [s.fromStopId, s.toStopId])
        .sort(),
    );
    expect(learned).toEqual([
      [100, 101],
      [101, 102],
    ]);

    await insertVehicle(t, "851", 0, at, 0.006);
    expect(await t.query(api.queries.stopArrivals, { stopId: 102 })).toEqual(
      [],
    );
    expect(await t.query(api.queries.stopArrivals, { stopId: 101 })).toEqual([
      expect.objectContaining({ label: "851", stopsAway: 0 }),
    ]);
  });

  test("keeps its run through a long layover in sight", async () => {
    const t = newTest();
    await seedOutAndBack(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    await t.run((ctx) =>
      ctx.db.insert("etaProgress", {
        label: "851",
        tripId: "25_0",
        passedIdx: 2,
        passedAt: NOW,
        fixAt: NOW,
        updatedAt: NOW,
      }),
    );
    // an hour just past the far end, on the way back
    const at = await learnAlong(t, Array(181).fill(0.0095));

    const run = await progress(t);
    expect(run).toMatchObject({ passedIdx: 2 });
    expect(at - lastFixAt(run ?? {})).toBeLessThan(5 * 60_000);
    await insertVehicle(t, "851", 0, at, 0.0095);
    expect(await t.query(api.queries.stopArrivals, { stopId: 102 })).toEqual(
      [],
    );
    expect(await t.query(api.queries.stopArrivals, { stopId: 101 })).toEqual([
      expect.objectContaining({ label: "851", stopsAway: 1 }),
    ]);
  });

  test("turns after a slow turnaround short of the far end", async () => {
    const t = newTest();
    await seedOutAndBack(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    // 11 m short of stop 102 at 80 s, then back 22 m every fix
    const back = Array.from({ length: 15 }, (_, i) => 0.0099 - (i + 1) * 2e-4);
    const at = await learnAlong(t, [
      0,
      0.0025,
      0.0051,
      0.0075,
      0.0099,
      ...back,
    ]);

    expect(await progress(t)).toMatchObject({ passedIdx: 2 });
    // passed 101 at 39.2 s and turned at 102 when it got closest, at 80 s
    expect((await learnedSeconds(t))["101-102"]).toBeCloseTo(80 - 39.23, 1);
    await insertVehicle(t, "851", 0, at, back[back.length - 1]);
    expect(await t.query(api.queries.stopArrivals, { stopId: 102 })).toEqual(
      [],
    );
    expect(await t.query(api.queries.stopArrivals, { stopId: 101 })).toEqual([
      expect.objectContaining({ label: "851", stopsAway: 0 }),
    ]);
  });

  test("backing up halfway out isn't a turn", async () => {
    const t = newTest();
    await seedOutAndBack(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    // 111 m back along the way out, then on again
    const at = await learnAlong(t, [0, 0.0025, 0.0051, 0.0075, 0.0065, 0.0075]);

    expect(await progress(t)).toMatchObject({ passedIdx: 1 });
    await insertVehicle(t, "851", 0, at, 0.0075);
    expect(await t.query(api.queries.stopArrivals, { stopId: 102 })).toEqual([
      expect.objectContaining({ label: "851", etaMinutes: 1 }),
    ]);
  });
});

describe("a bus along other routes", () => {
  test("backs up before a stop, drives on and passes it when it gets there", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    // past 101 at 25 s, 55 m short of 102 at 80 s, back 333 m, then on
    // through 102 at 153 s
    const lats = [
      46.7425, 46.7445, 46.7465, 46.748, 46.7495, 46.748, 46.7465, 46.748,
      46.751,
    ];
    await learnPath(
      t,
      lats.map((lat) => [lat, 23.6]),
    );

    expect(await progress(t)).toMatchObject({ passedIdx: 2 });
    expect((await learnedSeconds(t))["101-102"]).toBeCloseTo(153.33 - 25, 1);
  });

  test("learns every leg of a circular route, the closing one too", async () => {
    const t = newTest();
    const corners: [number, number][] = [
      [0, 0],
      [0, 0.005],
      [0.005, 0.005],
      [0.005, 0],
      [0, 0.02],
    ];
    await seedCalls(t, [100, 101, 102, 103, 100], (i) => corners[i]);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    await learnPath(
      t,
      [
        [0, 0.0001],
        [0, 0.0025],
        [0.0025, 0.005],
        [0.005, 0.0025],
        [0.0025, 0],
        [-0.0003, 0],
      ],
      60_000,
    );

    expect(await progress(t)).toMatchObject({ passedIdx: 4 });
    expect(Object.keys(await learnedSeconds(t)).sort()).toEqual([
      "100-101",
      "101-102",
      "102-103",
      "103-100",
    ]);
  });

  test("learns each of a run of short segments it crosses", async () => {
    const t = newTest();
    // stops 30 m apart
    await seedCalls(t, [100, 101, 102, 103, 104], (i) => [0, i * 2.7e-4]);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    await learnPath(
      t,
      [
        [0, 9e-5],
        [0, 6.75e-4],
        [0, 9.45e-4],
      ],
      10_000,
    );

    expect(await progress(t)).toMatchObject({ passedIdx: 3 });
    expect(Object.keys(await learnedSeconds(t)).sort()).toEqual([
      "100-101",
      "101-102",
      "102-103",
    ]);
  });

  test("moves that share their boundary fix each count", async () => {
    const t = newTest();
    await seedCalls(t, [100, 101, 102, 103, 104]);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    await learnPath(
      t,
      [0, 0.0025, 0.0051, 0.0075, 0.0101].map((lon) => [0, lon]),
    );
    expect(await progress(t)).toMatchObject({ passedIdx: 2 });
  });
});

describe("a run onto the next trip", () => {
  // one fix every 20 s, a third of a segment apart, from mid-segment 0 to
  // 55 m short of the last stop (46.76)
  const lats = [46.7425, 46.7445, 46.7465, 46.748, 46.7495, 46.751, 46.7525];
  lats.push(46.754, 46.7555, 46.757, 46.7585, 46.7595);
  const toTerminal = (t: TestConvex) =>
    learnPath(
      t,
      lats.map((lat) => [lat, 23.6]),
    );

  test("passes the last stop when the switch finds the bus at it", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    const at = await toTerminal(t);
    expect(await progress(t)).toMatchObject({ passedIdx: 3 });

    // 33 m short of the stop, never past it
    await switchTrip(t, [46.7595, 23.6], [46.7597, 23.6], at);
    expect(await progress(t)).toMatchObject({
      tripId: "25_0",
      passedIdx: 4,
      passedAt: at + 20_000,
    });
    expect(Object.keys(await learnedSeconds(t))).toContain("103-104");
  });

  test("times the last stop along the way when the switch is past it", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    const at = await toTerminal(t);
    // 55 m short, then 55 m past: halfway between the fixes
    await switchTrip(t, [46.7595, 23.6], [46.7605, 23.6], at);
    const run = await progress(t);
    expect(run).toMatchObject({ passedIdx: 4 });
    expect(((run?.passedAt ?? 0) - at) / 1000).toBeCloseTo(10, 0);
  });

  test("a switch mid-route leaves the run where it was", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    const at = await learnPath(
      t,
      lats.slice(0, 6).map((lat) => [lat, 23.6]),
    );
    const before = await progress(t);
    expect(before).toMatchObject({ passedIdx: 2 });

    expect(
      await switchTrip(t, [46.751, 23.6], [46.7525, 23.6], at),
    ).toMatchObject({ samples: 0, progressWritten: 0 });
    // or far off it, beside the last stop's street
    await switchTrip(t, [46.751, 23.6], [46.76, 23.61], at);
    expect(await progress(t)).toEqual(before);
  });

  test("an out-and-back trip ends back at its first stop, not as it leaves", async () => {
    const t = newTest();
    // called 100 101 102 101 100 along the equator
    await seedCalls(t, [100, 101, 102, 101, 100]);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    const lons = [0, 0.0025, 0.0051, 0.0075, 0.0099, 0.008, 0.006, 0.004];
    lons.push(0.0025, 0.0012);
    const at = await learnPath(
      t,
      lons.map((lon) => [0, lon]),
    );
    expect(await progress(t)).toMatchObject({ passedIdx: 3 });
    await switchTrip(t, [0, 0.0012], [0, 0.0004], at);
    expect(await progress(t)).toMatchObject({ passedIdx: 4 });

    const leaving = newTest();
    await seedCalls(leaving, [100, 101, 102, 101, 100]);
    const left = await learnPath(leaving, [
      [0, 0],
      [0, 0.0012],
    ]);
    expect(await progress(leaving)).toMatchObject({ passedIdx: 0 });
    await switchTrip(leaving, [0, 0.0012], [0, 0.0004], left);
    expect(await progress(leaving)).toMatchObject({ passedIdx: 0 });
  });
});

describe("wake", () => {
  // holds back the vehicles fetch it schedules
  beforeEach(() => {
    vi.useFakeTimers({ now: NOW });
  });

  const vehiclesAcceptedAt = (t: TestConvex, at: number) =>
    t.run((ctx) =>
      ctx.db.insert("syncHealth", {
        job: "sync-vehicles",
        lastAttemptStartedAt: at,
        lastAcceptedAt: at,
        consecutiveFailures: 0,
      }),
    );

  test("is idle until the vehicles sync has fresh positions", async () => {
    const t = newTest();
    expect(await t.mutation(api.activity.wake, {})).toEqual({ wasIdle: true });
    expect(
      await t.run((ctx) => ctx.db.query("clientActivity").first()),
    ).toMatchObject({ lastSeenAt: NOW });
  });

  test("reads fresh positions as awake and old ones as idle", async () => {
    const fresh = newTest();
    await vehiclesAcceptedAt(fresh, NOW - 20_000);
    expect(await fresh.mutation(api.activity.wake, {})).toEqual({
      wasIdle: false,
    });

    const stale = newTest();
    await vehiclesAcceptedAt(stale, NOW - 3 * 60_000);
    expect(await stale.mutation(api.activity.wake, {})).toEqual({
      wasIdle: true,
    });
  });

  test("a running Live Activity keeps the realtime sync on", async () => {
    const t = newTest();
    expect(await t.query(internal.activity.isClientActive, {})).toBe(false);
    await seedLine(t);
    await t.mutation(api.liveActivities.start, {
      platform: "ios",
      pushToken: "ab".repeat(32),
      kind: "station",
      stopId: 103,
      stationName: "Stop 3",
      expiresAt: NOW + 30 * 60_000,
    });
    expect(await t.query(internal.activity.isClientActive, {})).toBe(true);
  });
});

describe("a Live Activity following a bus", () => {
  test("its end is deleted by the deadline even when signing fails", async () => {
    vi.useFakeTimers();
    vi.setSystemTime(NOW);
    const t = newTest();
    await seedLine(t);
    // the bus is at the stop it's followed to: the activity is done
    const vehicleId = await insertVehicle(t, "851", 46.755);
    await t.mutation(api.liveActivities.start, {
      platform: "ios",
      pushToken: "ab".repeat(32),
      kind: "bus",
      vehicleId,
      stopId: 103,
      stationName: "Stop 3",
      expiresAt: NOW + 8 * 3600_000,
    });
    for (const name of [
      "APNS_KEY_ID",
      "APNS_TEAM_ID",
      "APNS_PRIVATE_KEY",
      "APNS_TOPIC",
      "APNS_HOST",
    ]) {
      vi.stubEnv(name, "not a key");
    }
    try {
      await expect(
        t.action(internal.liveActivities.push, {}),
      ).rejects.toThrow();
      const rows = await t.run((ctx) =>
        ctx.db.query("liveActivities").collect(),
      );
      expect(rows).toHaveLength(1);
      const [ending] = rows;
      expect(ending.endingSince).toBeGreaterThanOrEqual(NOW);
      expect(ending.endingSince).toBeLessThan(NOW + 1000);

      await t.finishAllScheduledFunctions(vi.runAllTimers);
      expect(Date.now()).toBe((ending.endingSince ?? 0) + 5 * 60_000);
      expect(
        await t.run((ctx) => ctx.db.query("liveActivities").collect()),
      ).toEqual([]);
    } finally {
      vi.unstubAllEnvs();
    }
  });
});

describe("trip runs", () => {
  // bus 851 from stop 0 north, a third of a segment per 20 s fix: a stop a
  // minute; `beyond` thirds further than stop 4
  const northFrom = (fromThird: number, toThird: number) =>
    Array.from(
      { length: toThird - fromThird + 1 },
      (_, k): [number, number] => [46.74 + ((fromThird + k) * 0.005) / 3, 23.6],
    );
  const runs = (t: TestConvex) =>
    t.run((ctx) => ctx.db.query("tripRuns").collect());

  const seedTimetable = (
    t: TestConvex,
    inDepartures: string[],
    inStopName = "Stop 0",
  ) =>
    t.run((ctx) =>
      ctx.db.insert("schedules", {
        routeShortName: "25",
        serviceDay: "lv",
        routeLongName: "Stop 0 - Stop 4",
        serviceName: "Luni-Vineri",
        serviceStart: "01.09.2026",
        inStopName,
        outStopName: "Stop 4",
        inDepartures,
        outDepartures: [],
        syncedAt: 0,
      }),
    );

  test("a finished run is written once, matched to its departure", async () => {
    const t = newTest();
    await seedLine(t);
    await seedTimetable(t, ["11:40", "11:50", "12:00", "12:10"]);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    // past stop 4, then waiting at the terminal
    await learnPath(t, [...northFrom(0, 13), [46.7617, 23.6], [46.7617, 23.6]]);

    const [run, ...others] = await runs(t);
    expect(others).toEqual([]);
    expect(run).toMatchObject({
      serviceDate: "2026-11-02",
      dayKind: "weekday",
      routeId: 25,
      shapeId: "S25",
      tripId: "25_0",
      label: "851",
      startedAt: NOW,
      scheduledDeparture: NOW,
    });
    expect(run.passes.map((p) => p.i)).toEqual([0, 1, 2, 3, 4]);
    run.passes.forEach((p, k) => {
      expect(p.t).toBeCloseTo(60 * k, -1);
    });
    expect((await progress(t))?.run).toBeUndefined();
  });

  test("leaves the departure out without a confident match", async () => {
    for (const [departures, terminal] of [
      [["08:00", "09:00"], "Stop 0"],
      [["11:50", "12:00", "12:10"], "Not a stop of this trip"],
    ] as const) {
      const t = newTest();
      await seedLine(t);
      await seedTimetable(t, [...departures], terminal);
      vi.spyOn(Math, "random").mockReturnValue(0.99);
      await learnPath(t, [...northFrom(0, 13), [46.7617, 23.6]]);
      const [run] = await runs(t);
      expect(run.scheduledDeparture).toBeUndefined();
    }
  });

  test("a run that switches trip at the terminal keeps its last pass", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    // 185 m short of stop 4, then shown on the next trip 33 m short of it
    const at = await learnPath(t, northFrom(0, 11));
    await switchTrip(t, [46.7583, 23.6], [46.7597, 23.6], at);
    expect((await progress(t))?.run?.passes.map((p) => p.i)).toEqual([
      0, 1, 2, 3, 4,
    ]);
  });

  test("a departure another run already claimed stays unmatched", async () => {
    const t = newTest();
    await seedLine(t);
    await seedTimetable(t, ["11:40", "11:50", "12:00", "12:10"]);
    await t.run((ctx) =>
      ctx.db.insert("tripRuns", {
        serviceDate: "2026-11-02",
        dayKind: "weekday",
        routeId: 25,
        shapeId: "S25",
        tripId: "25_0",
        label: "105",
        startedAt: NOW - 2 * 60_000,
        scheduledDeparture: NOW,
        passes: [],
      }),
    );
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    await learnPath(t, [...northFrom(0, 13), [46.7617, 23.6]]);
    const run = (await runs(t)).find((r) => r.label === "851");
    expect(run).toMatchObject({ startedAt: NOW });
    expect(run?.scheduledDeparture).toBeUndefined();
  });

  test("a bus that goes quiet mid-run is written down once", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    const lastFix = await learnPath(t, northFrom(0, 10)); // stops 0–3
    expect(await runs(t)).toEqual([]);

    const otherBus = async (at: number) => {
      vi.setSystemTime(at);
      return t.mutation(internal.etaLearning.learn, {
        moves: [
          {
            label: "852",
            tripId: "25_0",
            from: { lat: 46.74, lon: 23.6, at: at - 20_000 },
            to: { lat: 46.74, lon: 23.6, at },
          },
        ],
      });
    };
    expect(await otherBus(lastFix + 5 * 60_000)).toMatchObject({
      runsSaved: 0,
    });
    expect(await otherBus(lastFix + 11 * 60_000)).toMatchObject({
      runsSaved: 1,
    });
    await otherBus(lastFix + 12 * 60_000);

    const saved = await runs(t);
    expect(saved).toHaveLength(1);
    expect(saved[0].passes.map((p) => p.i)).toEqual([0, 1, 2, 3]);
    expect((await progress(t))?.run).toBeUndefined();
  });

  test("a run that starts over writes the one before", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    // stops 0–2, then seen back at the terminal leaving again
    await learnPath(t, [...northFrom(0, 7), ...northFrom(0, 4)]);

    const [run, ...others] = await runs(t);
    expect(others).toEqual([]);
    expect(run.passes.map((p) => p.i)).toEqual([0, 1, 2]);
    expect((await progress(t))?.run?.passes.map((p) => p.i)).toEqual([0, 1]);
  });

  test("keeps runs with too few passes out", async () => {
    const t = newTest();
    await seedLine(t);
    vi.spyOn(Math, "random").mockReturnValue(0.99);
    await learnPath(t, [...northFrom(0, 4), ...northFrom(0, 1)]);
    expect(await runs(t)).toEqual([]);
  });

  const DAY = 24 * 3600_000;
  // a row created that many days before NOW; oldest first, creation times
  // only move forward
  const insertAged = async (
    t: TestConvex,
    table: "tripRuns" | "etaErrors",
    days: number,
  ) => {
    vi.setSystemTime(NOW - days * DAY);
    await t.run(async (ctx) => {
      if (table === "tripRuns") {
        await ctx.db.insert("tripRuns", {
          serviceDate: "2026-11-01",
          dayKind: "sunday",
          routeId: 25,
          shapeId: "S25",
          tripId: "25_0",
          label: "851",
          startedAt: Date.now(),
          passes: [],
        });
      } else {
        await ctx.db.insert("etaErrors", {
          source: "learned",
          horizonSeconds: 120,
          errorSeconds: 10,
          at: Date.now(),
        });
      }
    });
    vi.setSystemTime(NOW);
  };
  const agesInDays = async (t: TestConvex, table: "tripRuns" | "etaErrors") =>
    (await t.run((ctx) => ctx.db.query(table).collect()))
      .map((row) => Math.round((NOW - row._creationTime) / DAY))
      .sort((a, b) => a - b);
  const cleanUp = async (t: TestConvex, args: { olderBy?: number } = {}) => {
    await t.mutation(internal.etaLearning.cleanup, args);
    await t.finishAllScheduledFunctions(vi.runAllTimers);
  };

  test("cleanup keeps a week of runs and three days of errors", async () => {
    vi.useFakeTimers();
    const t = newTest();
    for (const days of [8, 6]) await insertAged(t, "tripRuns", days);
    for (const days of [4, 2]) await insertAged(t, "etaErrors", days);
    await cleanUp(t);

    expect(await agesInDays(t, "tripRuns")).toEqual([6]);
    expect(await agesInDays(t, "etaErrors")).toEqual([2]);
  });

  test("cleanup reaches three days past what's kept, an older backlog takes a longer run", async () => {
    vi.useFakeTimers();
    const t = newTest();
    await insertAged(t, "tripRuns", 10.5);
    await cleanUp(t);
    expect(await runs(t)).toHaveLength(1);

    await cleanUp(t, { olderBy: 4 * DAY });
    expect(await runs(t)).toEqual([]);
  });

  test("cleanup takes an hour with more rows than one batch in several runs", async () => {
    vi.useFakeTimers();
    const t = newTest();
    vi.setSystemTime(NOW - 4 * DAY);
    await t.run(async (ctx) => {
      for (let i = 0; i < 2001; i++) {
        await ctx.db.insert("etaErrors", {
          source: "learned",
          horizonSeconds: 120,
          errorSeconds: 10,
          at: Date.now(),
        });
      }
    });
    vi.setSystemTime(NOW);
    await cleanUp(t);

    expect(await agesInDays(t, "etaErrors")).toEqual([]);
  });

  test("cleanup writes a run before deleting its progress, on the day it started", async () => {
    vi.useFakeTimers();
    const t = newTest();
    // Monday 00:10 in Cluj is the end of Sunday's service day
    const startedAt = Date.UTC(2026, 10, 1, 22, 10);
    vi.setSystemTime(startedAt - 6 * DAY);
    await t.run((ctx) =>
      ctx.db.insert("tripRuns", {
        serviceDate: "2026-08-23",
        dayKind: "sunday",
        routeId: 25,
        shapeId: "S25",
        tripId: "25_0",
        label: "851",
        startedAt: Date.now(),
        passes: [],
      }),
    );
    vi.setSystemTime(NOW);
    await seedLine(t);
    await t.run((ctx) =>
      ctx.db.insert("etaProgress", {
        label: "851",
        tripId: "25_0",
        passedIdx: 2,
        passedAt: startedAt + 120_000,
        run: {
          startedAt,
          routeId: 25,
          shapeId: "S25",
          passes: [
            { i: 0, t: 0 },
            { i: 1, t: 60 },
            { i: 2, t: 120 },
          ],
        },
        updatedAt: startedAt + 120_000,
      }),
    );
    vi.setSystemTime(startedAt + 2 * DAY);
    await cleanUp(t);

    expect(await progress(t)).toBeNull();
    expect(await runs(t)).toEqual([
      expect.objectContaining({
        serviceDate: "2026-11-01",
        dayKind: "sunday",
        startedAt,
      }),
    ]);
  });
});

describe("accuracy rollup", () => {
  const insertError = (
    t: TestConvex,
    serviceDate: string,
    source: "learned" | "estimate",
    horizonSeconds: number,
    errorSeconds: number,
  ) =>
    t.run((ctx) =>
      ctx.db.insert("etaErrors", {
        source,
        horizonSeconds,
        errorSeconds,
        at: NOW,
        serviceDate,
      }),
    );

  test("rolls yesterday up by source and horizon, replacing a rerun", async () => {
    const t = newTest();
    for (const error of [10, -20, 30, 40, 50]) {
      await insertError(t, "2026-11-01", "learned", 120, error);
    }
    await insertError(t, "2026-11-01", "estimate", 400, 100);
    await insertError(t, "2026-11-01", "estimate", 25 * 60, 500);
    await insertError(t, "2026-11-02", "learned", 120, 999);

    await t.action(internal.etaAccuracy.rollupDay, {});
    await t.action(internal.etaAccuracy.rollupDay, {
      serviceDate: "2026-11-01",
    });

    expect(await t.query(internal.etaAccuracy.accuracyTrend, {})).toEqual([
      {
        serviceDate: "2026-11-01",
        dayKind: "sunday",
        source: "estimate",
        horizon: "5-10 min",
        samples: 1,
        maeSeconds: 100,
        p80Seconds: 100,
        biasSeconds: 100,
      },
      {
        serviceDate: "2026-11-01",
        dayKind: "sunday",
        source: "learned",
        horizon: "0-5 min",
        samples: 5,
        maeSeconds: 30,
        p80Seconds: 40,
        biasSeconds: 22,
      },
    ]);
  });

  test("a rerun with no errors left keeps the day, past retention it refuses", async () => {
    const t = newTest();
    await insertError(t, "2026-11-01", "learned", 120, 10);
    await t.action(internal.etaAccuracy.rollupDay, {});
    await t.run(async (ctx) => {
      for (const row of await ctx.db.query("etaErrors").collect()) {
        await ctx.db.delete(row._id);
      }
    });
    await t.action(internal.etaAccuracy.rollupDay, {});
    expect(await t.query(internal.etaAccuracy.accuracyTrend, {})).toEqual([
      expect.objectContaining({ serviceDate: "2026-11-01", samples: 1 }),
    ]);

    await t.action(internal.etaAccuracy.rollupDay, {
      serviceDate: "2026-10-31",
    });
    await expect(
      t.action(internal.etaAccuracy.rollupDay, { serviceDate: "2026-10-30" }),
    ).rejects.toThrow("past the 3 days");
  });
});

describe("busStopEtas", () => {
  test("each stop ahead of the bus gets the minutes stopArrivals gives it", async () => {
    const t = newTest();
    await seedLine(t);
    // between stops 1 and 2
    const bus = await insertVehicle(t, "851", 46.7475, NOW - 30_000);

    const etas = await t.query(api.queries.busStopEtas, { vehicleId: bus });
    expect(etas.map((e) => e.stopId)).toEqual([102, 103, 104]);
    // 278 m, 834 m and 1.39 km at 18 km/h, from the fix 30 s ago
    expect(etas.map((e) => e.etaMinutes)).toEqual([0, 2, 4]);
    for (const { stopId, etaMinutes } of etas) {
      const [arrival] = await t.query(api.queries.stopArrivals, { stopId });
      expect(etaMinutes).toBe(arrival.etaMinutes);
    }
  });

  test("an unknown or parked bus has none", async () => {
    const t = newTest();
    await seedLine(t);
    const parked = await insertVehicle(t, "851", 46.7475, NOW - 60 * 60_000);
    expect(
      await t.query(api.queries.busStopEtas, { vehicleId: parked }),
    ).toEqual([]);
    expect(
      await t.query(api.queries.busStopEtas, { vehicleId: "nope" }),
    ).toEqual([]);
  });
});

/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { api, internal } from "./_generated/api";
import { summarizeErrors } from "./etaLearning";
import {
  ALL_HOURS,
  addSample,
  buildChain,
  hourBucket,
  predictSeconds,
  project,
  segmentSamples,
  stopPasses,
} from "./etaModel";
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

const insertVehicle = (t: TestConvex, label: string, lat: number, at = NOW) =>
  t.run((ctx) =>
    ctx.db.insert("vehicles", {
      label,
      latitude: lat,
      longitude: 23.6,
      timestamp: new Date(at).toISOString(),
      routeId: 25,
      tripId: "25_0",
    }),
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

  test("pairs fixes of the same vehicle on the same trip", () => {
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
    }
    const accuracy = await t.query(internal.etaLearning.etaAccuracy, {});
    expect(accuracy).toEqual([
      expect.objectContaining({
        source: "estimate",
        horizon: "0-5 min",
        samples: errors.length,
      }),
    ]);
  });

  test("says whether Live Activities need pushes", async () => {
    const t = newTest();
    expect(
      await t.mutation(internal.etaLearning.learn, { moves: [] }),
    ).toMatchObject({ liveActivities: false });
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
});

describe("wake", () => {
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
    await t.mutation(api.liveActivities.start, {
      platform: "ios",
      pushToken: "ab",
      kind: "station",
      stopId: 103,
      stationName: "Stop 3",
      expiresAt: NOW + 30 * 60_000,
    });
    expect(await t.query(internal.activity.isClientActive, {})).toBe(true);
  });
});

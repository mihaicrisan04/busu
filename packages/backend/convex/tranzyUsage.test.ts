/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { internal } from "./_generated/api";
import schema from "./schema";
import { DAILY_BUDGET, projectedRequests, throttleFor } from "./tranzy/usage";

const modules = import.meta.glob("./**/*.ts");
const newTest = () => convexTest(schema, modules);
type TestConvex = ReturnType<typeof newTest>;

// Wednesday 2026-11-04 in Cluj (UTC+2)
const cluj = (hour: number, minute = 0) =>
  Date.UTC(2026, 10, 4, hour - 2, minute);
const NOON = cluj(12);
// at noon 12.5 service hours are left: 2250 vehicle calls at 20 s, 1125 at
// 40 s, 150 trips; 00:30–03:00 held for clients at 20 s, 480 calls; and 3
// hourly static calls in each of the day's 15 hours left
const NIGHT = 450 + 30;
const FULL_FITS = DAILY_BUDGET - 2250 - 150 - NIGHT - 45;
const SLOW_FITS = DAILY_BUDGET - 1125 - 150 - NIGHT - 45;

beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(NOON);
});
afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe("projectedRequests", () => {
  test("a whole always-on day with clients all night fits the quota", () => {
    // 3600 vehicles and 240 trips through service hours, 4 night hours of
    // clients at the full rate (720 + 48), 24 × 3 hourly static calls and
    // the daily shapes and agencies
    expect(projectedRequests(0, cluj(3))).toBe(3840 + 768 + 72 + 2);
    expect(projectedRequests(0, cluj(3))).toBeLessThanOrEqual(DAILY_BUDGET);
    // from 04:30: 22 hourly rounds of static calls left, daily ones too
    expect(projectedRequests(0, cluj(4, 30))).toBe(3840 + NIGHT + 66 + 2);
    expect(projectedRequests(0, NOON)).toBe(DAILY_BUDGET - FULL_FITS);
    expect(projectedRequests(0, NOON, "slow")).toBe(DAILY_BUDGET - SLOW_FITS);
    expect(projectedRequests(100, NOON, "off")).toBe(100 + NIGHT + 45);
    // 01:00 the night after: only what clients may still use is left
    expect(projectedRequests(0, cluj(25))).toBe(360 + 24 + 6);
  });
});

describe("throttleFor", () => {
  test("widens the vehicles cadence as the day runs over budget", () => {
    expect(throttleFor(FULL_FITS, NOON)).toBe("full");
    expect(throttleFor(FULL_FITS + 1, NOON)).toBe("slow");
    expect(throttleFor(SLOW_FITS, NOON)).toBe("slow");
    expect(throttleFor(SLOW_FITS + 1, NOON)).toBe("off");
  });

  test("never goes back to a fuller cadence the same day", () => {
    expect(throttleFor(0, NOON, "slow")).toBe("slow");
    expect(throttleFor(0, NOON, "off")).toBe("off");
  });
});

describe("alwaysOnAllowed", () => {
  const used = (t: TestConvex, requests: number) =>
    t.run((ctx) =>
      ctx.db.insert("tranzyUsage", { serviceDate: "2026-11-04", requests }),
    );
  const vehiclesTriedAt = (t: TestConvex, at: number) =>
    t.run(async (ctx) => {
      const row = await ctx.db.query("syncHealth").first();
      if (row) await ctx.db.patch(row._id, { lastAttemptStartedAt: at });
      else {
        await ctx.db.insert("syncHealth", {
          job: "sync-vehicles",
          lastAttemptStartedAt: at,
          consecutiveFailures: 0,
        });
      }
    });
  const allowed = (t: TestConvex, job: "sync-vehicles" | "sync-trips") =>
    t.mutation(internal.tranzy.usage.alwaysOnAllowed, { job });

  test("within budget, every tick runs", async () => {
    const t = newTest();
    await used(t, FULL_FITS);
    await vehiclesTriedAt(t, NOON - 20_000);
    expect(await allowed(t, "sync-vehicles")).toBe(true);
  });

  test("over budget the vehicles sync runs every other tick, logged once", async () => {
    const t = newTest();
    const warn = vi.spyOn(console, "warn").mockImplementation(() => {});
    await used(t, SLOW_FITS);
    await vehiclesTriedAt(t, NOON - 20_000);
    expect(await allowed(t, "sync-vehicles")).toBe(false);
    expect(await allowed(t, "sync-trips")).toBe(true);
    await vehiclesTriedAt(t, NOON - 40_000);
    expect(await allowed(t, "sync-vehicles")).toBe(true);
    expect(warn).toHaveBeenCalledTimes(1);
    expect(await t.query(internal.tranzy.usage.today, {})).toMatchObject({
      requests: SLOW_FITS,
      throttle: "slow",
      projected: DAILY_BUDGET,
    });
  });

  test("far over budget the always-on syncs stop", async () => {
    const t = newTest();
    vi.spyOn(console, "warn").mockImplementation(() => {});
    await used(t, SLOW_FITS + 1);
    expect(await allowed(t, "sync-vehicles")).toBe(false);
    expect(await allowed(t, "sync-trips")).toBe(false);
  });

  test("each request is counted on its service day", async () => {
    const t = newTest();
    await t.mutation(internal.tranzy.usage.countRequest, {});
    vi.setSystemTime(cluj(26, 30)); // 00:30 the night after, same service day
    await t.mutation(internal.tranzy.usage.countRequest, {});
    expect(await t.query(internal.tranzy.usage.today, {})).toMatchObject({
      serviceDate: "2026-11-04",
      requests: 2,
    });
  });
});

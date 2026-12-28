/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { describe, expect, test } from "vitest";
import { api, internal } from "./_generated/api";
import schema from "./schema";

const modules = import.meta.glob("./**/*.ts");

const vehicle = (label: string | null, latitude: number) => ({
  id: 1,
  label,
  latitude,
  longitude: 23.6,
  timestamp: "2026-09-25T20:00:00.000Z",
  speed: 0,
  route_id: 1,
  trip_id: "1_0",
  vehicle_type: 3,
  bike_accessible: null,
  wheelchair_accessible: null,
});

describe("updateVehicles", () => {
  test("skips unchanged rows, patches moved ones, deletes departed ones", async () => {
    const t = convexTest(schema, modules);
    const update = (vehicles: ReturnType<typeof vehicle>[]) =>
      t.mutation(internal.vehicles.updateVehicles, {
        vehicles,
        runStartedAt: Date.now(),
      });

    expect(
      await update([vehicle("1", 46.7), vehicle("2", 46.7)]),
    ).toMatchObject({
      inserted: 2,
      updated: 0,
      deleted: 0,
    });
    expect(
      await update([vehicle("1", 46.7), vehicle("2", 46.7)]),
    ).toMatchObject({
      inserted: 0,
      updated: 0,
      deleted: 0,
    });
    expect(await update([vehicle("1", 46.8)])).toMatchObject({
      inserted: 0,
      updated: 1,
      deleted: 1,
    });
    const rows = await t.run((ctx) => ctx.db.query("vehicles").collect());
    expect(rows.map((r) => [r.label, r.latitude])).toEqual([["1", 46.8]]);
  });

  test("ignores unlabeled vehicles and empty feeds", async () => {
    const t = convexTest(schema, modules);
    const update = (vehicles: ReturnType<typeof vehicle>[]) =>
      t.mutation(internal.vehicles.updateVehicles, {
        vehicles,
        runStartedAt: Date.now(),
      });
    await update([vehicle("1", 46.7), vehicle(null, 46.7)]);
    await update([vehicle(null, 46.7)]);
    await update([]);
    const rows = await t.run((ctx) => ctx.db.query("vehicles").collect());
    expect(rows.map((r) => r.label)).toEqual(["1"]);
  });
});

describe("liveVehicles", () => {
  test("hides vehicles with a stale fix", async () => {
    const t = convexTest(schema, modules);
    const now = Date.now();
    await t.run(async (ctx) => {
      await ctx.db.insert("routes", {
        routeId: 1,
        agencyId: 2,
        routeShortName: "M43",
        routeLongName: "",
        routeType: 3,
      });
      for (const [label, ageMs] of [
        ["fresh", 60_000],
        ["stale", 10 * 60_000],
      ] as const) {
        await ctx.db.insert("vehicles", {
          label,
          routeId: 1,
          latitude: 46.7,
          longitude: 23.6,
          timestamp: new Date(now - ageMs).toISOString(),
        });
      }
    });
    const live = await t.query(api.queries.liveVehicles, {});
    expect(live.map((v) => v.label)).toEqual(["fresh"]);
    const { vehicles } = await t.query(api.queries.liveFleet, {});
    expect(vehicles.labels).toEqual(["fresh"]);
  });
});

test("liveFleet sends nothing odd when no bus is out", async () => {
  const fleet = await convexTest(schema, modules).query(
    api.queries.liveFleet,
    {},
  );
  expect(fleet.newestFix).toBe(0);
  expect(Object.values(fleet.vehicles)).toEqual(Array(7).fill([]));
});

/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { liveSnapshot } from "./live";
import schema from "./schema";

const modules = import.meta.glob("./**/*.ts");
const NOW = Date.parse("2026-11-26T10:00:00Z");

describe("liveSnapshot", () => {
  const fix = { routeId: 82, latitude: 46.770123456, longitude: 23.589987654 };

  test("one row per vehicle, with metre-level coordinates", () => {
    expect(liveSnapshot([{ ...fix, label: "851", tripId: "82_1" }])).toEqual({
      vehicles: [
        {
          label: "851",
          routeId: 82,
          tripId: "82_1",
          lat: 46.77012,
          lon: 23.58999,
        },
      ],
    });
  });

  test("a vehicle without a trip keeps its route; one without a label is left out", () => {
    expect(liveSnapshot([{ ...fix, label: "12" }, fix]).vehicles).toEqual([
      { label: "12", routeId: 82, tripId: null, lat: 46.77012, lon: 23.58999 },
    ]);
  });
});

describe("GET /live.json", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(NOW);
  });
  afterEach(() => {
    vi.useRealTimers();
  });

  test("serves the vehicles on the map, lets the CDN keep them for a few seconds and wakes nothing", async () => {
    const t = convexTest(schema, modules);
    await t.run(async (ctx) => {
      await ctx.db.insert("routes", {
        routeId: 82,
        agencyId: 2,
        routeShortName: "24",
        routeLongName: "Bucium - Unirii",
        routeType: 3,
      });
      const fix = { routeId: 82, latitude: 46.77, longitude: 23.59 };
      await ctx.db.insert("vehicles", {
        ...fix,
        label: "851",
        tripId: "82_0",
        timestamp: "2026-11-26T09:59:50Z",
      });
      await ctx.db.insert("vehicles", {
        ...fix,
        label: "parked",
        timestamp: "2026-11-26T08:00:00Z",
      });
    });

    const response = await t.fetch("/live.json");

    expect(response.status).toBe(200);
    expect(response.headers.get("CDN-Cache-Control")).toBe("max-age=5");
    expect(await response.json()).toEqual({
      vehicles: [
        { label: "851", routeId: 82, tripId: "82_0", lat: 46.77, lon: 23.59 },
      ],
    });
    const activity = await t.run((ctx) =>
      ctx.db.query("clientActivity").collect(),
    );
    expect(activity).toEqual([]);
  });
});

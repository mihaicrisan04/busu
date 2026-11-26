/// <reference types="vite/client" />

import rateLimiter from "@convex-dev/rate-limiter/test";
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

  test("a vehicle without a trip or without a label is left out", () => {
    const vehicles = [
      { ...fix, label: "12" },
      { ...fix, tripId: "82_0" },
    ];
    expect(liveSnapshot(vehicles).vehicles).toEqual([]);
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
    rateLimiter.register(t);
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

  test("turns a query string away, since each one would be a new CDN entry", async () => {
    const t = convexTest(schema, modules);
    rateLimiter.register(t);

    const response = await t.fetch("/live.json?x=1");

    expect(response.status).toBe(400);
    expect(response.headers.get("CDN-Cache-Control")).toBeNull();
  });

  test("a caller going around the CDN is asked to wait", async () => {
    const t = convexTest(schema, modules);
    rateLimiter.register(t);
    const ask = () =>
      t.fetch("/live.json", { headers: { "x-forwarded-for": "203.0.113.7" } });

    for (let i = 0; i < 15; i++) expect((await ask()).status).toBe(200);
    const refused = await ask();
    expect(refused.status).toBe(429);
    expect(refused.headers.get("Retry-After")).toBe("2");
  });

  test("a caller over its limit takes nothing from everyone else", async () => {
    const t = convexTest(schema, modules);
    rateLimiter.register(t);
    const ask = (client: string) =>
      t.fetch("/live.json", { headers: { "x-forwarded-for": client } });

    // the global bucket holds 60: one caller hammering must not empty it
    for (let i = 0; i < 100; i++) await ask("203.0.113.7");

    for (let i = 0; i < 3; i++) {
      for (let j = 0; j < 15; j++) {
        expect((await ask(`198.51.100.${i}`)).status).toBe(200);
      }
    }
  });
});

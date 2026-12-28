/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { api } from "./_generated/api";
import { encodePolyline } from "./polyline";
import schema from "./schema";

// Every public function the apps and the landing decode, run on a realistic
// network so its `returns` validator is exercised, with each answer kept in
// fixtures/ for the client decoder tests. A changed shape fails here: rerun
// with `bun run test -u` and update the iOS and Android decoders with it.

const modules = import.meta.glob("./**/*.ts");
const newTest = () => convexTest(schema, modules);
type TestConvex = ReturnType<typeof newTest>;

// Monday 2026-11-02 12:00 in Cluj
const NOW = Date.UTC(2026, 10, 2, 10);

beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(NOW);
});
afterEach(() => vi.useRealTimers());

const STOPS = [
  { stopId: 401, stopName: "Str. Bucium", stopLat: 46.74 },
  { stopId: 402, stopName: "Calea Turzii", stopLat: 46.745, stopCode: "CT1" },
  { stopId: 403, stopName: "Spitalul de Copii", stopLat: 46.75 },
  { stopId: 404, stopName: "Piața Mihai Viteazu", stopLat: 46.755 },
  { stopId: 405, stopName: "P-ța Unirii", stopLat: 46.76 },
];

async function seed(t: TestConvex) {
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
      routeLongName: "Str. Bucium - P-ța Unirii",
      routeType: 3,
      routeColor: "#E4002B",
    });
    await ctx.db.insert("routes", {
      routeId: 3,
      agencyId: 2,
      routeShortName: "3",
      routeLongName: "Str. Bucium - Piața Mihai Viteazu",
      routeType: 11,
    });
    for (const stop of STOPS) {
      await ctx.db.insert("stops", { ...stop, stopLon: 23.6, locationType: 0 });
    }
    const trips = [
      { routeId: 25, tripId: "25_0", directionId: 0, headsign: "P-ța Unirii" },
      { routeId: 25, tripId: "25_1", directionId: 1, headsign: "Str. Bucium" },
      { routeId: 3, tripId: "3_0", directionId: 0, headsign: "Mihai Viteazu" },
    ];
    for (const trip of trips) {
      const shapeId = `S${trip.tripId}`;
      await ctx.db.insert("trips", {
        routeId: trip.routeId,
        tripId: trip.tripId,
        tripHeadsign: trip.headsign,
        directionId: trip.directionId,
        shapeId,
        wheelchairAccessible: 1,
      });
      const calls = trip.tripId === "3_0" ? STOPS.slice(0, 4) : STOPS;
      const ordered = trip.directionId === 0 ? calls : [...calls].reverse();
      for (const [i, stop] of ordered.entries()) {
        await ctx.db.insert("stopTimes", {
          tripId: trip.tripId,
          stopId: stop.stopId,
          stopSequence: i + 1,
          ...(i === 0 && { arrivalTime: "05:00:00" }),
        });
        await ctx.db.insert("shapes", {
          shapeId,
          shapePtLat: stop.stopLat,
          shapePtLon: 23.6,
          shapePtSequence: i + 1,
          ...(i > 0 && { shapeDistTraveled: i * 556 }),
        });
      }
    }
    for (const [routeShortName, routeLongName, outStopName] of [
      ["25", "Str. Bucium - P-ța Unirii", "P-ța Unirii"],
      ["3", "Str. Bucium - Piața Mihai Viteazu", "Piața Mihai Viteazu"],
    ]) {
      await ctx.db.insert("schedules", {
        routeShortName,
        serviceDay: "lv",
        routeLongName,
        serviceName: "Luni-Vineri",
        serviceStart: "02.11.2026",
        inStopName: "Str. Bucium",
        outStopName,
        inDepartures: ["05:30", "11:50", "12:10", "23:40"],
        outDepartures: ["06:00", "12:20"],
        syncedAt: NOW - 3_600_000,
      });
    }
    // between the 2nd and 3rd stop of 25_0, seen 30 s ago
    await ctx.db.insert("vehicles", {
      vehicleId: 851,
      label: "851",
      latitude: 46.7475,
      longitude: 23.6,
      timestamp: new Date(NOW - 30_000).toISOString(),
      speed: 21,
      routeId: 25,
      tripId: "25_0",
      vehicleType: 3,
      wheelchairAccessible: "WHEELCHAIR_ACCESSIBLE",
      bikeAccessible: "BIKE_INACCESSIBLE",
    });
  });
}

const ID = "jd7c5wq0k4y1m8g2z6r3t9n5xs7a2b4c";

// Ids and creation times differ per run; the decoders only need their type.
function stable(value: unknown): unknown {
  if (Array.isArray(value)) return value.map(stable);
  if (value === null || typeof value !== "object") return value;
  return Object.fromEntries(
    Object.entries(value).map(([key, field]) => {
      if (key === "_creationTime") return [key, NOW];
      if ((key === "_id" || key === "vehicleId") && typeof field === "string")
        return [key, ID];
      return [key, stable(field)];
    }),
  );
}

// JSON as biome formats it: short arrays of plain values, or of arrays of
// them, on one line
function toJson(value: unknown, indent = "", prefix = ""): string {
  if (value === null || typeof value !== "object") return JSON.stringify(value);
  const inner = `${indent}  `;
  if (Array.isArray(value)) {
    if (value.length === 0) return "[]";
    const plain = value
      .flat()
      .every((item) => item === null || typeof item !== "object");
    const inline = `[${value.map((item) => toJson(item)).join(", ")}]`;
    if (plain && indent.length + prefix.length + inline.length + 1 <= 80)
      return inline;
    return `[\n${value.map((item) => inner + toJson(item, inner)).join(",\n")}\n${indent}]`;
  }
  const entries = Object.entries(value);
  if (entries.length === 0) return "{}";
  const fields = entries.map(([key, field]) => {
    const name = `${JSON.stringify(key)}: `;
    return inner + name + toJson(field, inner, name);
  });
  return `{\n${fields.join(",\n")}\n${indent}}`;
}

const matchesFixture = (name: string, value: unknown) =>
  expect(`${toJson(stable(value))}\n`).toMatchFileSnapshot(
    `./fixtures/${name}.json`,
  );

describe("public responses", () => {
  test("queries", async () => {
    const t = newTest();
    await seed(t);

    const vehicles = await t.query(api.queries.liveVehicles, {});
    expect(vehicles).toHaveLength(1);
    await matchesFixture("liveVehicles", vehicles);
    const fleet = await t.query(api.queries.liveFleet, {});
    await matchesFixture("liveFleet", {
      ...fleet,
      vehicles: { ...fleet.vehicles, ids: fleet.vehicles.ids.map(() => ID) },
    });

    const arrivals = await t.query(api.queries.stopArrivals, { stopId: 404 });
    expect(arrivals).toEqual([
      expect.objectContaining({ label: "851", stopsAway: 1 }),
    ]);
    await matchesFixture("stopArrivals", arrivals);

    const day = await t.query(api.queries.stopDayTimetable, {
      stopId: 403,
      now: NOW,
    });
    expect(day.length).toBeGreaterThan(1);
    await matchesFixture("stopDayTimetable", day);

    await matchesFixture("routes", await t.query(api.queries.routes, {}));
    await matchesFixture(
      "daySchedules",
      await t.query(api.queries.daySchedules, { serviceDay: "lv" }),
    );
    await matchesFixture(
      "routeBundle",
      await t.query(api.queries.routeBundle, { routeId: 25, tripId: "25_1" }),
    );
    expect(
      await t.query(api.queries.routeBundle, {
        routeId: 25,
        includeShapes: false,
      }),
    ).toMatchObject({ shapes: [{ points: [] }, { points: [] }] });
    const line = { routeId: 25, tripId: "25_1" };
    const plain = await t.query(api.queries.routeBundle, line);
    const encoded = await t.query(api.queries.routeBundle, {
      ...line,
      encodedShapes: true,
    });
    expect(encoded).toEqual({
      ...plain,
      shapes: plain?.shapes.map((shape) => ({
        ...shape,
        points: [],
        polyline: encodePolyline(
          shape.points.map((p) => [p.shapePtLat, p.shapePtLon]),
        ),
      })),
    });
    expect(
      await t.query(api.queries.routeBundle, { ...line, includeStops: false }),
    ).toEqual({ ...plain, stops: [] });
    expect(await t.query(api.queries.routeBundle, { routeId: 99 })).toBeNull();
  });

  test("actions", async () => {
    const t = newTest();
    await seed(t);

    await matchesFixture(
      "getAllStops",
      await t.action(api.actions.getAllStops, {}),
    );
    await matchesFixture(
      "getAllRoutes",
      await t.action(api.actions.getAllRoutes, {}),
    );
    await matchesFixture(
      "getRouteBundle",
      await t.action(api.actions.getRouteBundle, { routeId: 3 }),
    );
    await matchesFixture(
      "getRouteBundleEncoded",
      await t.action(api.actions.getRouteBundle, {
        routeId: 3,
        encodedShapes: true,
        includeStops: false,
      }),
    );
    await matchesFixture(
      "getRouteSchedule",
      await t.action(api.actions.getRouteSchedule, { routeShortName: "25" }),
    );
    await matchesFixture(
      "getDaySchedules",
      await t.action(api.actions.getDaySchedules, { serviceDay: "lv" }),
    );
    await matchesFixture(
      "getChangedSchedules",
      await t.action(api.actions.getChangedSchedules, {
        have: [{ syncedAt: NOW - 3_600_000, keys: ["3:lv", "99:lv"] }],
      }),
    );
    const stopRoutes = await t.action(api.actions.getStopRoutes, {
      stopIds: [403, 405],
    });
    expect(stopRoutes.map((row) => row.routes.length)).toEqual([2, 1]);
    await matchesFixture("getStopRoutes", stopRoutes);
    await matchesFixture(
      "getStopRouteIds",
      await t.action(api.actions.getStopRouteIds, { stopIds: [403, 405] }),
    );
    const passes = await t.action(api.actions.getStopTimetable, {
      stopId: 403,
    });
    expect(passes.length).toBeGreaterThan(1);
    await matchesFixture("getStopTimetable", passes);
  });

  test("route ids per stop name the same lines, in the same order", async () => {
    const t = newTest();
    await seed(t);
    await t.run(async (ctx) => {
      // a stop no line serves, a trip whose line is gone, one stop time whose
      // trip is gone, and a line calling twice at one stop
      await ctx.db.insert("trips", {
        routeId: 99,
        tripId: "99_0",
        tripHeadsign: "Gone",
        directionId: 0,
        shapeId: "S99_0",
      });
      for (const [tripId, stopId] of [
        ["99_0", 403],
        ["missing", 403],
        ["3_0", 403],
        ["3_0", 405],
      ] as const)
        await ctx.db.insert("stopTimes", { tripId, stopId, stopSequence: 9 });
    });

    const stopIds = [405, 777, 401, 403, 402, 404, 403];
    const routes = new Map(
      (await t.query(api.queries.routes, {})).map((r) => [r.routeId, r]),
    );
    const rows = await t.action(api.actions.getStopRouteIds, { stopIds });
    const joined = rows.map(([stopId, ...routeIds]) => ({
      stopId,
      routes: routeIds.map((routeId) => ({
        routeId,
        routeShortName: routes.get(routeId)?.routeShortName,
        routeType: routes.get(routeId)?.routeType,
      })),
    }));

    const sorted = [401, 402, 403, 404, 405, 777];
    expect(joined).toEqual(
      await t.action(api.actions.getStopRoutes, { stopIds: sorted }),
    );
    expect(rows[rows.length - 1]).toEqual([777]);
    expect(rows.find(([id]) => id === 405)).toEqual([405, 25, 3]);
  });

  test("mutations", async () => {
    // holds back the vehicles fetch a waking heartbeat schedules
    vi.useFakeTimers({ now: Date.now() });
    const t = newTest();
    expect(await t.mutation(api.activity.heartbeat, {})).toBeNull();
    await matchesFixture("wake", await t.mutation(api.activity.wake, {}));
  });
});

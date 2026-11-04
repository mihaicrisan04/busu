/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { describe, expect, test } from "vitest";
import { api } from "./_generated/api";
import type { Id } from "./_generated/dataModel";
import schema from "./schema";
import { nextPass, serviceClock, terminalDepartures } from "./timetable";

const modules = import.meta.glob("./**/*.ts");

const schedule = {
  routeShortName: "25",
  serviceDay: "lv",
  routeLongName: "Bucium - Unirii",
  serviceName: "Luni-Vineri",
  serviceStart: "01.09.2026",
  inStopName: "Disp. Bucium",
  outStopName: "Str. Unirii",
  inDepartures: ["07:00", "08:00", "23:50", "00:20"],
  outDepartures: ["07:30"],
  syncedAt: 0,
};

describe("serviceClock", () => {
  test("reads the city's clock, not UTC", () => {
    // Monday 2026-11-02 06:30 UTC is 08:30 in Bucharest
    const clock = serviceClock(
      Date.UTC(2026, 10, 2, 6, 30),
      "Europe/Bucharest",
    );
    expect(clock).toEqual({ serviceDay: "lv", minutes: 8 * 60 + 30 });
  });

  test("keeps the night after a Saturday on Saturday's timetable", () => {
    // Sunday 2026-11-01 01:10 in Bucharest
    const clock = serviceClock(
      Date.UTC(2026, 9, 31, 23, 10),
      "Europe/Bucharest",
    );
    expect(clock).toEqual({ serviceDay: "s", minutes: 25 * 60 + 10 });
  });
});

describe("terminalDepartures", () => {
  const row = { ...schedule, _id: "x" as Id<"schedules">, _creationTime: 0 };

  test("follows direction 0 to the in terminal by default, unmatched", () => {
    expect(terminalDepartures(row, "Somewhere", 0)).toEqual({
      departures: schedule.inDepartures,
      matched: false,
    });
  });

  test("lets the first stop's name override the direction", () => {
    expect(terminalDepartures(row, "Str. Unirii", 0)).toEqual({
      departures: schedule.outDepartures,
      matched: true,
    });
    expect(terminalDepartures(row, "Disp Bucium", 1)).toEqual({
      departures: schedule.inDepartures,
      matched: true,
    });
  });
});

describe("nextPass", () => {
  test("adds the travel time and skips passes already gone", () => {
    expect(nextPass(schedule.inDepartures, 10, 7 * 60 + 15)).toBe(8 * 60 + 10);
  });

  test("orders after-midnight runs last", () => {
    expect(nextPass(schedule.inDepartures, 0, 23 * 60 + 55)).toBe(24 * 60 + 20);
    expect(nextPass(schedule.inDepartures, 0, 25 * 60)).toBeUndefined();
  });
});

async function seedLine25(t: ReturnType<typeof convexTest>) {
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
      tripHeadsign: "Str. Unirii",
      directionId: 0,
      shapeId: "25_0",
    });
    // 0.03° of latitude ≈ 3.3 km ≈ 11 min at 18 km/h
    for (const [stopId, stopName, stopLat] of [
      [1, "Disp. Bucium", 46.74],
      [2, "Middle", 46.755],
      [3, "Target", 46.77],
      [4, "Str. Unirii", 46.78],
    ] as const) {
      await ctx.db.insert("stops", {
        stopId,
        stopName,
        stopLat,
        stopLon: 23.6,
      });
      await ctx.db.insert("stopTimes", {
        tripId: "25_0",
        stopId,
        stopSequence: stopId,
      });
    }
    await ctx.db.insert("schedules", schedule);
  });
}

describe("stopTimetable", () => {
  test("times the next pass from the terminal departure plus travel", async () => {
    const t = convexTest(schema, modules);
    await seedLine25(t);

    const now = Date.UTC(2026, 10, 2, 5, 15); // Monday 07:15 in Bucharest
    const passes = await t.query(api.queries.stopTimetable, { stopId: 3, now });
    expect(passes).toEqual([
      expect.objectContaining({
        tripId: "25_0",
        headsign: "Str. Unirii",
        time: "08:11",
        at: Date.UTC(2026, 10, 2, 6, 11),
      }),
    ]);
    // the trip ends at its last stop, so nothing departs from there
    expect(
      await t.query(api.queries.stopTimetable, { stopId: 4, now }),
    ).toEqual([]);
  });
});

describe("stopDayTimetable", () => {
  test("lists every pass of the service day per line and direction", async () => {
    const t = convexTest(schema, modules);
    await seedLine25(t);
    // a variant of the same direction with the same timetable
    await t.run(async (ctx) => {
      await ctx.db.insert("trips", {
        routeId: 25,
        tripId: "25_0b",
        tripHeadsign: "Str. Unirii",
        directionId: 0,
        shapeId: "25_0b",
      });
      for (const stopId of [1, 2, 3, 4]) {
        await ctx.db.insert("stopTimes", {
          tripId: "25_0b",
          stopId,
          stopSequence: stopId,
        });
      }
    });

    const now = Date.UTC(2026, 10, 2, 5, 15); // Monday 07:15 in Bucharest
    const at = (hour: number, minute: number) =>
      Date.UTC(2026, 10, 2, hour - 2, minute);
    expect(
      await t.query(api.queries.stopDayTimetable, { stopId: 3, now }),
    ).toEqual([
      {
        routeShortName: "25",
        routeType: 3,
        directionId: 0,
        headsign: "Str. Unirii",
        exact: false,
        passes: [at(7, 11), at(8, 11), at(24, 1), at(24, 31)],
      },
    ]);
  });
});

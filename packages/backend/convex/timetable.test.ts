/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { describe, expect, test } from "vitest";
import { api, internal } from "./_generated/api";
import type { Id } from "./_generated/dataModel";
import schema from "./schema";
import {
  nextPass,
  orientToDirections,
  sameTerminal,
  serviceClock,
  terminalDepartures,
} from "./timetable";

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

  test("gives each direction of an oriented line its own terminal", () => {
    const oriented = orientToDirections(line20, line20Starts);
    expect(terminalDepartures(oriented, "Biserica Borhanci Est", 0)).toEqual({
      departures: ["05:45", "06:25"],
      matched: true,
    });
    expect(terminalDepartures(oriented, "Posada", 1)).toEqual({
      departures: ["06:05", "06:45"],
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

// line 20 on weekdays since 02.11.2026: CTP lists Opera first, while GTFS
// direction 0 leaves from Biserica Borhanci Est and direction 1 from Posada
const line20 = {
  ...schedule,
  routeShortName: "20",
  inStopName: "Opera",
  outStopName: "Biserica Borhanci Est",
  inDepartures: ["06:05", "06:45"],
  outDepartures: ["05:45", "06:25"],
};
const line20Starts = [
  { directionId: 0, name: "Biserica Borhanci Est" },
  { directionId: 1, name: "Posada" },
];

describe("sameTerminal", () => {
  test("matches Tranzy's and CTP's spellings of one terminal", () => {
    expect(sameTerminal("P-ța Gării Sud", "P-ta Garii")).toBe(true);
    expect(sameTerminal("VIVO", "VIVO! Cluj-Napoca")).toBe(true);
    expect(
      sameTerminal("M-Florești Cetate Plecare", "M-Floresti Cetate Pl."),
    ).toBe(true);
    expect(sameTerminal("Disp. Bucium", "Disp. Clabucet")).toBe(false);
    expect(sameTerminal("Posada", "Opera")).toBe(false);
  });
});

describe("orientToDirections", () => {
  test("swaps the columns when direction 0 leaves from CTP's second terminal", () => {
    expect(orientToDirections(line20, line20Starts)).toMatchObject({
      inStopName: "Biserica Borhanci Est",
      outStopName: "Opera",
      inDepartures: ["05:45", "06:25"],
      outDepartures: ["06:05", "06:45"],
    });
  });

  test("keeps CTP's order when it already follows the directions", () => {
    const starts = [
      { directionId: 0, name: "Disp. Bucium" },
      { directionId: 1, name: "Str. Unirii" },
    ];
    expect(orientToDirections(schedule, starts)).toBe(schedule);
  });

  test("keeps CTP's order on a tie", () => {
    const starts = [
      { directionId: 0, name: "Biserica Borhanci Est" },
      { directionId: 0, name: "Opera" },
    ];
    expect(orientToDirections(line20, starts)).toBe(line20);
  });

  test("keeps CTP's order when no trip starts at a terminal", () => {
    const starts = [{ directionId: 0, name: "Somewhere" }];
    expect(orientToDirections(line20, starts)).toBe(line20);
    expect(orientToDirections(line20, [])).toBe(line20);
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

describe("updateSchedules", () => {
  test("stores each timetable oriented to the line's directions", async () => {
    const t = convexTest(schema, modules);
    await t.run(async (ctx) => {
      await ctx.db.insert("routes", {
        routeId: 7,
        agencyId: 2,
        routeShortName: "20",
        routeLongName: "Col. Borhanci - str. Posada",
        routeType: 3,
      });
      for (const [directionId, stopId, stopName] of [
        [0, 1, "Biserica Borhanci Est"],
        [1, 2, "Posada"],
      ] as const) {
        const tripId = `7_${directionId}`;
        await ctx.db.insert("trips", {
          routeId: 7,
          tripId,
          tripHeadsign: "",
          directionId,
          shapeId: tripId,
        });
        await ctx.db.insert("stops", {
          stopId,
          stopName,
          stopLat: 46.75,
          stopLon: 23.6,
        });
        await ctx.db.insert("stopTimes", { tripId, stopId, stopSequence: 1 });
      }
    });
    await t.mutation(internal.syncHealth.begin, {
      job: "sync-schedules",
      startedAt: 1_000,
    });

    const { syncedAt: _, ...scraped } = line20;
    const sync = () =>
      t.mutation(internal.schedules.updateSchedules, {
        schedules: [scraped],
        kept: [],
        runStartedAt: 1_000,
      });
    expect(await sync()).toMatchObject({ inserted: 1 });
    // the next scrape brings CTP's order again: nothing to write
    expect(await sync()).toMatchObject({ inserted: 0, updated: 0 });

    const [row] = await t.query(api.queries.routeSchedule, {
      routeShortName: "20",
    });
    expect(row).toMatchObject({
      inStopName: "Biserica Borhanci Est",
      inDepartures: ["05:45", "06:25"],
      outStopName: "Opera",
      outDepartures: ["06:05", "06:45"],
    });
  });
});

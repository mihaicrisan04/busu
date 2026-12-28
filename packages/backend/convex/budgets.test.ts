/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { api } from "./_generated/api";
import type { Id, TableNames } from "./_generated/dataModel";
import type { QueryCtx } from "./_generated/server";
import { ALL_HOURS } from "./etaModel";
import type * as queries from "./queries";
import { scheduleKey } from "./schedules";
import schema from "./schema";

// What each public query may read and send, on a network the size of Cluj's.
// Every read costs memory and CPU on the prod box, and the live queries run
// again for every open app on each vehicle sync. When one goes over, look for
// a missing index or an unbounded range first; raise the number only when the
// feature really needs the reads, and say why in the PR.
type Read =
  | keyof typeof queries
  | "routeBundle, encoded shapes"
  | "routeBundle, a station's line";
const BUDGETS: Record<Read, { docs: number; kb: number }> = {
  liveVehicles: { docs: 600, kb: 75 },
  liveFleet: { docs: 600, kb: 25 },
  routes: { docs: 170, kb: 40 },
  allStops: { docs: 920, kb: 170 },
  routeSchedule: { docs: 3, kb: 6 },
  daySchedules: { docs: 105, kb: 155 },
  stopRoutes: { docs: 600, kb: 6 },
  // every stop at once, as Search asks: all of stopTimes, once per static sync
  stopRouteIds: { docs: 4700, kb: 20 },
  stopArrivals: { docs: 3000, kb: 8 },
  busStopEtas: { docs: 980, kb: 2 },
  stopTimetable: { docs: 1950, kb: 5 },
  stopDayTimetable: { docs: 1950, kb: 25 },
  routeBundle: { docs: 1300, kb: 230 },
  "routeBundle, encoded shapes": { docs: 1300, kb: 8 },
  "routeBundle, a station's line": { docs: 1300, kb: 5 },
};

// Prod on 2026-12-22, except shapes: only the lines opened here have points,
// plus enough others that reading the whole table shows.
const ROUTES = 168;
const TRIPS = 320;
const STOPS = 917;
const STOPS_PER_TRIP = 13;
const VEHICLES = 416;
const LIVE_VEHICLES = 315;
const TIMETABLED_LINES = 104;
const POINTS_PER_SHAPE = 600;
const TRIPS_WITH_SHAPES = 16;
const HUB = 1;
const TRIPS_PER_HUB_CALL = 10;

// Monday 2026-11-02 12:00 in Cluj
const NOW = Date.UTC(2026, 10, 2, 10);
const HOUR = 12;

const modules = import.meta.glob("./**/*.ts");
const newTest = () => convexTest(schema, modules);

const range = (length: number) => Array.from({ length }, (_, i) => i);
const routeOf = (trip: number) => (trip % ROUTES) + 1;
const directionOf = (trip: number) => (trip < ROUTES ? 0 : 1);
const stopOf = (trip: number, call: number) =>
  call === 6 && trip % TRIPS_PER_HUB_CALL === 0
    ? HUB
    : ((trip * STOPS_PER_TRIP + call) % (STOPS - 1)) + 2;
const latOf = (call: number) => 46.74 + call * 0.004;

const DEPARTURES = range(140).map((i) => {
  const minutes = 5 * 60 + i * 8;
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${pad(Math.floor(minutes / 60) % 24)}:${pad(minutes % 60)}`;
});

async function seed(t: ReturnType<typeof newTest>) {
  await t.run(async ({ db }) => {
    await db.insert("agencies", {
      agencyId: 2,
      agencyName: "CTP Cluj",
      agencyTimezone: "Europe/Bucharest",
    });
    for (const i of range(ROUTES)) {
      await db.insert("routes", {
        routeId: i + 1,
        agencyId: 2,
        routeShortName: String(i + 1),
        routeLongName: `Terminal ${i + 1} A - Terminal ${i + 1} B`,
        routeType: 3,
        routeColor: "#E4002B",
      });
    }
    for (const i of range(STOPS)) {
      await db.insert("stops", {
        stopId: i + 1,
        stopName: `Strada Observatorului ${i + 1}`,
        stopLat: latOf(i % STOPS_PER_TRIP),
        stopLon: 23.6,
        locationType: 0,
      });
    }
    for (const trip of range(TRIPS)) {
      const tripId = `T${trip}`;
      const shapeId = `S${trip}`;
      const routeId = routeOf(trip);
      await db.insert("trips", {
        routeId,
        tripId,
        tripHeadsign: `Terminal ${routeId} B`,
        directionId: directionOf(trip),
        shapeId,
      });
      for (const call of range(STOPS_PER_TRIP)) {
        await db.insert("stopTimes", {
          tripId,
          stopId: stopOf(trip, call),
          stopSequence: call + 1,
        });
      }
      for (const call of range(STOPS_PER_TRIP - 1)) {
        for (const bucket of [HOUR - 1, HOUR, HOUR + 1, ALL_HOURS]) {
          await db.insert("segmentStats", {
            routeId,
            shapeId,
            fromStopId: stopOf(trip, call),
            toStopId: stopOf(trip, call + 1),
            bucket,
            seconds: 90,
            samples: 50,
            updatedAt: NOW,
          });
        }
      }
    }
    const opened = [0, ROUTES]; // both directions of line 1
    for (const trip of [...opened, ...range(TRIPS_WITH_SHAPES).slice(1)]) {
      for (const i of range(POINTS_PER_SHAPE)) {
        await db.insert("shapes", {
          shapeId: `S${trip}`,
          shapePtLat: 46.74 + i * 0.00008,
          shapePtLon: 23.6,
          shapePtSequence: i + 1,
          shapeDistTraveled: i * 9,
        });
      }
    }
    for (const line of range(TIMETABLED_LINES)) {
      for (const serviceDay of ["lv", "s", "d"]) {
        await db.insert("schedules", {
          routeShortName: String(line + 1),
          serviceDay,
          routeLongName: `Terminal ${line + 1} A - Terminal ${line + 1} B`,
          serviceName: "Luni-Vineri",
          serviceStart: "02.11.2026",
          inStopName: `Terminal ${line + 1} A`,
          outStopName: `Terminal ${line + 1} B`,
          inDepartures: DEPARTURES.slice(0, 70),
          outDepartures: DEPARTURES.slice(70),
          syncedAt: NOW,
        });
      }
    }
    for (const i of range(VEHICLES)) {
      const age = i < LIVE_VEHICLES ? 30_000 : 24 * 3_600_000;
      await db.insert("vehicles", {
        vehicleId: i + 1,
        label: String(i + 1),
        latitude: latOf(2.5),
        longitude: 23.6,
        timestamp: new Date(NOW - age).toISOString(),
        speed: 21,
        routeId: routeOf(i % TRIPS),
        tripId: `T${i % TRIPS}`,
        vehicleType: 3,
      });
      await db.insert("etaProgress", {
        label: String(i + 1),
        tripId: `T${i % TRIPS}`,
        updatedAt: NOW,
      });
    }
  });
}

type Syscalls = {
  syscall: (op: string, args: string) => string;
  asyncSyscall: (op: string, args: string) => Promise<string>;
};

type Source =
  | { type: "FullTableScan"; tableName: string }
  | { type: "IndexRange"; indexName: string };
const tableOf = (source: Source) =>
  source.type === "FullTableScan"
    ? source.tableName
    : source.indexName.split(".")[0];

// Every document in the ranges `read` opens. The backend pays for the whole
// range, also when a filter or `.first()` returns less of it, and convex-test's
// own metrics only count what comes out.
async function documentsInRangesOf(read: () => Promise<unknown>) {
  const real = (globalThis as unknown as { Convex: Syscalls }).Convex;
  const ranges: Source[] = [];
  let gets = 0;
  const watch = (op: string, args: string) => {
    if (op === "1.0/queryStream" || op === "1.0/queryPage")
      ranges.push(JSON.parse(args).query.source);
    if (op === "1.0/get") gets++;
  };
  vi.stubGlobal("Convex", {
    ...real,
    syscall: (op: string, args: string) => {
      watch(op, args);
      return real.syscall(op, args);
    },
    asyncSyscall: (op: string, args: string) => {
      watch(op, args);
      return real.asyncSyscall(op, args);
    },
  });
  const answer = await read();
  vi.unstubAllGlobals();

  let docs = gets;
  for (const source of ranges) {
    const query = { source, operators: [] };
    const stream = real.syscall("1.0/queryStream", JSON.stringify({ query }));
    while (
      !JSON.parse(await real.asyncSyscall("1.0/queryStreamNext", stream)).done
    )
      docs++;
  }
  return { answer, docs, tables: [...new Set(ranges.map(tableOf))] };
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(NOW);
});
afterEach(() => vi.useRealTimers());

test("public queries stay inside their read and size budgets", {
  timeout: 30_000, // stopRouteIds alone opens a range per stop
}, async () => {
  const t = newTest();
  await seed(t);
  const bus = await t.run(
    async ({ db }) => (await db.query("vehicles").first())?._id,
  );

  const calls: Record<Read, (ctx: QueryCtx) => Promise<unknown>> = {
    liveVehicles: (ctx) => ctx.runQuery(api.queries.liveVehicles, {}),
    liveFleet: (ctx) => ctx.runQuery(api.queries.liveFleet, {}),
    routes: (ctx) => ctx.runQuery(api.queries.routes, {}),
    allStops: (ctx) => ctx.runQuery(api.queries.allStops, {}),
    routeSchedule: (ctx) =>
      ctx.runQuery(api.queries.routeSchedule, { routeShortName: "1" }),
    daySchedules: (ctx) =>
      ctx.runQuery(api.queries.daySchedules, { serviceDay: "lv" }),
    stopRoutes: (ctx) =>
      ctx.runQuery(api.queries.stopRoutes, {
        stopIds: range(STOPS_PER_TRIP).map((call) => stopOf(0, call)),
      }),
    stopRouteIds: (ctx) =>
      ctx.runQuery(api.queries.stopRouteIds, {
        stopIds: range(STOPS).map((i) => i + 1),
      }),
    stopArrivals: (ctx) =>
      ctx.runQuery(api.queries.stopArrivals, { stopId: HUB }),
    busStopEtas: (ctx) =>
      ctx.runQuery(api.queries.busStopEtas, {
        vehicleId: bus as Id<"vehicles">,
      }),
    stopTimetable: (ctx) =>
      ctx.runQuery(api.queries.stopTimetable, { stopId: HUB, now: NOW }),
    stopDayTimetable: (ctx) =>
      ctx.runQuery(api.queries.stopDayTimetable, { stopId: HUB, now: NOW }),
    routeBundle: (ctx) => ctx.runQuery(api.queries.routeBundle, { routeId: 1 }),
    "routeBundle, encoded shapes": (ctx) =>
      ctx.runQuery(api.queries.routeBundle, {
        routeId: 1,
        encodedShapes: true,
      }),
    "routeBundle, a station's line": (ctx) =>
      ctx.runQuery(api.queries.routeBundle, {
        routeId: 1,
        encodedShapes: true,
        includeStops: false,
      }),
  };

  const isEmpty = (table: string) =>
    t.run(
      async ({ db }) => (await db.query(table as TableNames).first()) === null,
    );

  const over: string[] = [];
  for (const [name, budget] of Object.entries(BUDGETS)) {
    const { answer, docs, tables } = await t.run((ctx) =>
      documentsInRangesOf(() => calls[name as Read](ctx)),
    );
    const bytes = new TextEncoder().encode(JSON.stringify(answer)).length;
    for (const table of tables) {
      if (await isEmpty(table))
        over.push(`${name} reads ${table}, which seed() leaves empty: fill it`);
    }
    const kb = Math.ceil(bytes / 1024);
    if (docs > budget.docs)
      over.push(`${name} reads ${docs} documents, budget ${budget.docs}`);
    if (kb > budget.kb)
      over.push(`${name} sends ${kb} KB, budget ${budget.kb}`);
  }
  expect(over).toEqual([]);
});

// What a phone downloads to bring its saved timetables up to date. One scrape
// before Christmas 2026 changed 23 of the network's.
const REFRESH_KB = { nothingChanged: 1, someChanged: 35, noCopy: 460 };

test("a timetable refresh sends only what changed", async () => {
  const t = newTest();
  await seed(t);
  const kb = async (have: { syncedAt: number; keys: string[] }[]) => {
    const answer = await t.action(api.actions.getChangedSchedules, { have });
    return Math.ceil(
      new TextEncoder().encode(JSON.stringify(answer)).length / 1024,
    );
  };
  const rows = await t.run(({ db }) => db.query("schedules").collect());
  const have = [{ syncedAt: NOW, keys: rows.map(scheduleKey) }];
  const sizes = {
    noCopy: await kb([]),
    nothingChanged: await kb(have),
    someChanged: 0,
  };
  await t.run(async ({ db }) => {
    for (const row of rows.slice(0, 23))
      await db.patch(row._id, { syncedAt: NOW + 1 });
  });
  sizes.someChanged = await kb(have);
  for (const [name, budget] of Object.entries(REFRESH_KB))
    expect(sizes[name as keyof typeof sizes], name).toBeLessThanOrEqual(budget);
});

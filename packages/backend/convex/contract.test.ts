/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { internal } from "./_generated/api";
import schema from "./schema";
import {
  int,
  intOrNull,
  mapFeed,
  num,
  oneOf,
  str,
  strOrNull,
  TranzyContractError,
} from "./tranzy/lib";

const modules = import.meta.glob("./**/*.ts");
const newTest = () => convexTest(schema, modules);
type TestConvex = ReturnType<typeof newTest>;

describe("field readers", () => {
  test.each([
    [2, 2],
    ["2", 2],
    ["-7", -7],
    [2 ** 31 - 1, 2 ** 31 - 1],
  ])("int(%j) is %j", (value, expected) => {
    expect(int(value, "f")).toBe(expected);
  });

  test.each([
    2.5,
    "2.5",
    "",
    " 2",
    "0x10",
    2 ** 31,
    Number.NaN,
    null,
    undefined,
    true,
  ])("int(%j) throws", (value) => {
    expect(() => int(value, "f")).toThrow("is not an Int32");
  });

  test("num takes finite numbers and decimal strings", () => {
    expect(num("46.77", "f")).toBe(46.77);
    expect(num(23.6, "f")).toBe(23.6);
    expect(() => num(Number.POSITIVE_INFINITY, "f")).toThrow();
    expect(() => num("1e3", "f")).toThrow();
  });

  test("str turns numbers into text and rejects the rest", () => {
    expect(str(123, "f")).toBe("123");
    expect(str("M43", "f")).toBe("M43");
    expect(() => str(null, "f")).toThrow("is not text");
    expect(() => str({}, "f")).toThrow("is not text");
  });

  test("missing and null both become null", () => {
    expect(intOrNull(undefined, "f")).toBeNull();
    expect(intOrNull(null, "f")).toBeNull();
    expect(strOrNull(undefined, "f")).toBeNull();
    expect(intOrNull("4", "f")).toBe(4);
  });

  test("oneOf range-checks enums", () => {
    expect(oneOf("1", "f", [0, 1])).toBe(1);
    expect(() => oneOf(2, "f", [0, 1])).toThrow("is out of range: 2");
  });
});

describe("mapFeed", () => {
  const map = (feed: unknown) =>
    mapFeed(
      "routes",
      feed,
      (r) => ({ route_id: int(r.route_id, "route_id") }),
      (r) => r.route_id,
    );

  test("keeps only declared keys", () => {
    expect(map([{ route_id: "1", agency_fare_url: "x" }])).toEqual([
      { route_id: 1 },
    ]);
  });

  test("names the endpoint, field and row of a bad value", () => {
    const error = (() => {
      try {
        map([{ route_id: 1 }, { route_id: 1.5 }]);
      } catch (e) {
        return e;
      }
    })();
    expect(error).toBeInstanceOf(TranzyContractError);
    expect(error).toMatchObject({ endpoint: "routes", field: "route_id" });
    expect((error as Error).message).toBe(
      "Tranzy routes: route_id is not an Int32: 1.5 (row 1)",
    );
  });

  test("rejects repeated business keys and non-array responses", () => {
    expect(() => map([{ route_id: 1 }, { route_id: "1" }])).toThrow(
      "Tranzy routes: key repeats 1",
    );
    expect(() => map({ error: "nope" })).toThrow("response is not an array");
  });
});

const route = (id: number | string, agencyId: number | string = 2) => ({
  route_id: id,
  agency_id: agencyId,
  route_short_name: String(id),
  route_long_name: "",
  route_color: "#000000",
  route_type: 3,
  route_desc: "",
});

const stopTime = (tripId: string, seq: number) => ({
  trip_id: tripId,
  stop_id: seq,
  stop_sequence: seq,
  arrival_time: "08:00:00",
  departure_time: "08:00:00",
});

let feeds: Record<string, unknown> = {};

let clock = Date.UTC(2026, 9, 26, 12);

beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.stubEnv("TRANZY_API_BASE_URL", "https://tranzy.test");
  vi.stubEnv("TRANZY_API_KEY", "test-key");
  vi.stubEnv("TRANZY_AGENCY_ID", "2");
  vi.stubGlobal(
    "fetch",
    async (url: string) =>
      new Response(JSON.stringify(feeds[url.split("/").pop() ?? ""])),
  );
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

// one hourly run, an hour after the previous one
const syncRoutes = (t: TestConvex, routes: unknown[]) => {
  feeds = { routes };
  clock += 3_600_000;
  vi.setSystemTime(clock);
  return t.action(internal.tranzy.routes.fetchRoutes, {});
};

const routeIds = (t: TestConvex) =>
  t.run(async (ctx) =>
    (await ctx.db.query("routes").collect()).map((r) => r.routeId).sort(),
  );

describe("sync with the contract", () => {
  test("agency_id as a numeric string is stored as a number", async () => {
    const t = newTest();
    expect(await syncRoutes(t, [route(1, "2")])).toEqual({
      outcome: "accepted",
      count: 1,
    });
    expect(
      await t.run(
        async (ctx) => (await ctx.db.query("routes").first())?.agencyId,
      ),
    ).toBe(2);
  });

  test("a contract violation fails the run and writes nothing", async () => {
    const t = newTest();
    await syncRoutes(t, [route(1)]);
    await expect(
      syncRoutes(t, [route(1), { ...route(2), route_type: 99 }]),
    ).rejects.toThrow("Tranzy routes: route_type is out of range: 99 (row 1)");
    expect(await routeIds(t)).toEqual([1]);
  });
});

describe("table snapshot safety", () => {
  const ten = Array.from({ length: 10 }, (_, i) => route(i + 1));

  test("a small delete applies at once", async () => {
    const t = newTest();
    await syncRoutes(t, ten);
    expect(await syncRoutes(t, ten.slice(0, 8))).toMatchObject({
      outcome: "accepted",
    });
    expect(await routeIds(t)).toHaveLength(8);
  });

  test("a large delete is held whole until the identical change repeats", async () => {
    const t = newTest();
    await syncRoutes(t, ten);
    const shrunk = [...ten.slice(0, 5), route(99)];

    expect(await syncRoutes(t, shrunk)).toEqual({
      outcome: "degraded",
      reason: "would delete 5 of 10 rows; held until the next run confirms",
    });
    // nothing applied, not even the new route
    expect(await routeIds(t)).toHaveLength(10);

    expect(await syncRoutes(t, shrunk)).toMatchObject({
      outcome: "accepted",
    });
    expect(await routeIds(t)).toEqual([1, 2, 3, 4, 5, 99]);
    const health = await t.run((ctx) =>
      ctx.db
        .query("syncHealth")
        .withIndex("by_job", (q) => q.eq("job", "sync-routes"))
        .unique(),
    );
    expect(health?.pendingDestructive).toBeUndefined();
  });

  test("a different large delete replaces the pending one", async () => {
    const t = newTest();
    await syncRoutes(t, ten);
    await syncRoutes(t, ten.slice(0, 5));
    expect(await syncRoutes(t, ten.slice(0, 4))).toMatchObject({
      outcome: "degraded",
    });
    expect(await routeIds(t)).toHaveLength(10);
    expect(await syncRoutes(t, ten.slice(0, 4))).toMatchObject({
      outcome: "accepted",
    });
    expect(await routeIds(t)).toHaveLength(4);
  });

  test("an empty or failed run in between restarts the pending change", async () => {
    const t = newTest();
    await syncRoutes(t, ten);
    await syncRoutes(t, ten.slice(0, 5));
    await syncRoutes(t, []);
    expect(await syncRoutes(t, ten.slice(0, 5))).toMatchObject({
      outcome: "degraded",
    });
    await expect(
      syncRoutes(t, [{ ...route(1), route_type: 99 }]),
    ).rejects.toThrow();
    expect(await syncRoutes(t, ten.slice(0, 5))).toMatchObject({
      outcome: "degraded",
    });
    expect(await routeIds(t)).toHaveLength(10);
    expect(await syncRoutes(t, ten.slice(0, 5))).toMatchObject({
      outcome: "accepted",
    });
    expect(await routeIds(t)).toHaveLength(5);
  });

  test("a run that died after starting restarts the pending change", async () => {
    const t = newTest();
    await syncRoutes(t, ten);
    await syncRoutes(t, ten.slice(0, 5));
    clock += 3_600_000;
    await t.mutation(internal.syncHealth.begin, {
      job: "sync-routes",
      startedAt: clock,
    });
    expect(await syncRoutes(t, ten.slice(0, 5))).toMatchObject({
      outcome: "degraded",
    });
    expect(await routeIds(t)).toHaveLength(10);
  });

  test("a write from a replaced run is rejected", async () => {
    const t = newTest();
    for (const startedAt of [1_000, 2_000]) {
      await t.mutation(internal.syncHealth.begin, {
        job: "sync-routes",
        startedAt,
      });
    }
    await expect(
      t.mutation(internal.routes.updateRoutes, {
        routes: [
          {
            route_id: 1,
            agency_id: 2,
            route_short_name: "1",
            route_long_name: "",
            route_color: "#000000",
            route_type: 3,
            route_desc: "",
          },
        ],
        runStartedAt: 1_000,
      }),
    ).rejects.toThrow("superseded");
  });

  test("a normal run in between resets the pending change", async () => {
    const t = newTest();
    await syncRoutes(t, ten);
    await syncRoutes(t, ten.slice(0, 5));
    await syncRoutes(t, ten);
    expect(await syncRoutes(t, ten.slice(0, 5))).toMatchObject({
      outcome: "degraded",
    });
  });

  test("stopTimes are never partially applied", async () => {
    const t = newTest();
    const all = [1, 2, 3, 4, 5].flatMap((seq) => [
      stopTime("a", seq),
      stopTime("b", seq),
    ]);
    feeds = { stop_times: all };
    clock += 3_600_000;
    vi.setSystemTime(clock);
    await t.action(internal.tranzy.stopTimes.fetchStopTimes, {});

    // trip b loses its stops while trip a gets new times
    feeds = {
      stop_times: [1, 2, 3, 4, 5].map((seq) => ({
        ...stopTime("a", seq),
        arrival_time: "09:00:00",
      })),
    };
    clock += 3_600_000;
    vi.setSystemTime(clock);
    expect(
      await t.action(internal.tranzy.stopTimes.fetchStopTimes, {}),
    ).toMatchObject({ outcome: "degraded" });
    const rows = await t.run((ctx) => ctx.db.query("stopTimes").collect());
    expect(rows).toHaveLength(10);
    expect(rows.every((r) => r.arrivalTime === "08:00:00")).toBe(true);
  });
});

/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { api, internal } from "./_generated/api";
import schema from "./schema";

const modules = import.meta.glob("./**/*.ts");

const newTest = () => convexTest(schema, modules);
let t: ReturnType<typeof newTest>;

let calls = 0;
let tranzy: () => Response | Promise<Response>;

const oneBus = (label = "100") =>
  new Response(
    JSON.stringify([
      {
        id: 1,
        label,
        latitude: 46.77,
        longitude: 23.6,
        timestamp: new Date().toISOString(),
        speed: 0,
        route_id: 1,
        trip_id: "1_0",
        vehicle_type: 3,
        bike_accessible: null,
        wheelchair_accessible: null,
      },
    ]),
  );

beforeEach(() => {
  vi.useFakeTimers();
  vi.stubEnv("TRANZY_API_BASE_URL", "https://tranzy.test");
  vi.stubEnv("TRANZY_API_KEY", "test-key");
  vi.stubEnv("TRANZY_AGENCY_ID", "2");
  vi.spyOn(console, "log").mockImplementation(() => {});
  calls = 0;
  tranzy = () => oneBus();
  vi.stubGlobal("fetch", async () => {
    calls++;
    return tranzy();
  });
  t = newTest();
});
afterEach(async () => {
  // a fetch still running would land in the next test
  await t.finishInProgressScheduledFunctions();
  vi.useRealTimers();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

test("an assistant hears that live data is on its way until the vehicles sync lands", async () => {
  expect(await t.mutation(internal.activity.wakeForAssistant, {})).toBe(true);
  vi.advanceTimersByTime(10_000);
  expect(await t.mutation(internal.activity.wakeForAssistant, {})).toBe(true);
});

test("a busy assistant patches the activity row at most once a minute", async () => {
  const wake = () => t.mutation(internal.activity.wakeForAssistant, {});
  const lastSeen = async () =>
    (await t.run((ctx) => ctx.db.query("clientActivity").first()))?.lastSeenAt;
  await wake();
  const first = await lastSeen();
  vi.advanceTimersByTime(30_000);
  await wake();
  expect(await lastSeen()).toBe(first);
  vi.advanceTimersByTime(31_000);
  await wake();
  expect(await lastSeen()).toBeGreaterThan(first as number);
});

test("heartbeats within a minute skip the write, and an active client never reads as idle", async () => {
  const lastSeen = async () =>
    (await t.run((ctx) => ctx.db.query("clientActivity").first()))?.lastSeenAt;
  const active = () => t.query(internal.activity.isClientActive, {});
  await t.mutation(api.activity.heartbeat, {});
  const first = await lastSeen();
  for (let i = 0; i < 10; i++) {
    vi.advanceTimersByTime(59_000);
    await t.mutation(api.activity.heartbeat, {});
    expect(await active()).toBe(true);
  }
  expect(await lastSeen()).toBeGreaterThan(first as number);
  expect(Date.now() - ((await lastSeen()) as number)).toBeLessThan(60_000);
  vi.advanceTimersByTime(5 * 60_000);
  expect(await active()).toBe(false);
});

describe("waking the vehicles sync", () => {
  // Wednesday 2026-11-04 02:00 in Cluj: no deployment collects at night
  const NIGHT = Date.UTC(2026, 10, 4, 0);
  const NOON = Date.UTC(2026, 10, 4, 10);

  beforeEach(() => {
    vi.setSystemTime(NIGHT);
  });

  const heartbeat = () => t.mutation(api.activity.heartbeat, {});
  const cronTick = () =>
    t.action(internal.tranzy.vehicles.fetchVehicles, { scheduled: true });
  // lets what a heartbeat scheduled for now run to its end
  const settle = async () => {
    vi.advanceTimersByTime(0);
    await t.finishInProgressScheduledFunctions();
  };
  const withRoute = () =>
    t.run((ctx) =>
      ctx.db.insert("routes", {
        routeId: 1,
        agencyId: 2,
        routeShortName: "25N",
        routeLongName: "",
        routeType: 3,
      }),
    );
  const busesOnMap = async () =>
    (await t.query(api.queries.liveVehicles, {})).map((bus) => bus.label);

  test("the first phone after a quiet stretch sees buses before the next cron tick", async () => {
    await withRoute();
    await heartbeat();
    await settle();
    expect(await busesOnMap()).toEqual(["100"]);

    vi.setSystemTime(NIGHT + 30 * 60_000);
    expect(await busesOnMap()).toEqual([]);
    await heartbeat();
    await settle();
    expect(await busesOnMap()).toEqual(["100"]);
    expect(calls).toBe(2);
  });

  test("a widget and an assistant wake it too, and still hear it was idle", async () => {
    await withRoute();
    expect(await t.mutation(api.activity.wake, {})).toEqual({ wasIdle: true });
    await settle();
    expect(await busesOnMap()).toEqual(["100"]);

    vi.advanceTimersByTime(30 * 60_000);
    expect(await t.mutation(internal.activity.wakeForAssistant, {})).toBe(true);
    await settle();
    expect(await busesOnMap()).toEqual(["100"]);
  });

  test("many phones at once cost one request", async () => {
    await withRoute();
    await Promise.all(Array.from({ length: 50 }, heartbeat));
    // counted here too: runs started in the same millisecond replace each other
    // before they reach Tranzy
    const scheduled = await t.run((ctx) =>
      ctx.db.system.query("_scheduled_functions").collect(),
    );
    expect(scheduled).toHaveLength(1);
    await settle();
    expect(calls).toBe(1);
  });

  test("nothing extra while the sync runs without clients", async () => {
    vi.stubEnv("ETA_COLLECT_ALWAYS", "1");
    vi.setSystemTime(NOON);
    await withRoute();
    await cronTick();
    vi.advanceTimersByTime(15_000);
    await heartbeat();
    await settle();
    expect(calls).toBe(1);
  });

  test("a cron tick during the wake's fetch takes over", async () => {
    await withRoute();
    let answer: (feed: Response) => void = () => {};
    tranzy = () =>
      new Promise((resolve) => {
        answer = resolve;
      });
    await heartbeat();
    vi.advanceTimersByTime(0);
    await vi.waitFor(() => expect(calls).toBe(1));

    vi.advanceTimersByTime(1_000);
    tranzy = () => oneBus();
    expect(await cronTick()).toMatchObject({ outcome: "accepted" });
    vi.spyOn(console, "warn").mockImplementation(() => {});
    answer(oneBus("from the replaced run"));
    await t.finishInProgressScheduledFunctions();
    expect(await busesOnMap()).toEqual(["100"]);
    expect(calls).toBe(2);
  });

  test("a failed fetch leaves the next cron tick to bring the buses", async () => {
    await withRoute();
    vi.spyOn(console, "error").mockImplementation(() => {});
    tranzy = () => new Response("", { status: 400 });
    await heartbeat();
    await settle();
    expect(await busesOnMap()).toEqual([]);

    vi.advanceTimersByTime(20_000);
    tranzy = () => oneBus();
    await cronTick();
    expect(await busesOnMap()).toEqual(["100"]);
  });

  test("calling it over and over costs no more than one active phone", async () => {
    const requestsInAnHour = async (everySeconds: number) => {
      vi.setSystemTime(NIGHT);
      calls = 0;
      t = newTest();
      for (let s = 0; s < 3600; s += 5) {
        if (s % everySeconds === 0) await heartbeat();
        await settle();
        // the cron, out of step with the calls
        if (s % 20 === 10) await cronTick();
        vi.advanceTimersByTime(5_000);
      }
      return calls;
    };
    // the wake's fetch and 180 cron ticks
    const active = await requestsInAnHour(60);
    expect(active).toBe(181);
    for (const everySeconds of [5, 300, 330, 360, 365, 600]) {
      expect(await requestsInAnHour(everySeconds)).toBeLessThanOrEqual(active);
    }
  }, 30_000);
});

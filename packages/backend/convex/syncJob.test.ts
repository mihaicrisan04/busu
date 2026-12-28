/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { api, internal } from "./_generated/api";
import schema from "./schema";

const modules = import.meta.glob("./**/*.ts");
const newTest = () => convexTest(schema, modules);
type TestConvex = ReturnType<typeof newTest>;

type Sent = { payload: Record<string, unknown> };

// Routes every outbound request: Sentry envelopes are captured, everything
// else (Tranzy, ctpcj.ro) goes to `upstream`.
function stubFetch(upstream: (url: string) => Response | Promise<Response>) {
  const sent: Sent[] = [];
  const upstreamCalls: string[] = [];
  vi.stubGlobal("fetch", async (input: string | URL, init?: RequestInit) => {
    const url = String(input);
    if (url.startsWith("https://sentry.test/")) {
      const [, , payload] = String(init?.body)
        .split("\n")
        .map((line) => JSON.parse(line));
      sent.push({ payload });
      return new Response("{}");
    }
    upstreamCalls.push(url);
    return upstream(url);
  });
  return {
    upstreamCalls,
    events: () => sent,
  };
}

const json = (body: unknown) => new Response(JSON.stringify(body));

const route = {
  route_id: 1,
  agency_id: 2,
  route_short_name: "M43",
  route_long_name: "Cart. Grigorescu - Cart. Zorilor",
  route_color: "#000000",
  route_type: 3,
  route_desc: "",
};

const csv = [
  "route_long_name,Line",
  "service_name,Luni-Vineri",
  "service_start,01.09.2026",
  "in_stop_name,A",
  "out_stop_name,B",
  "05:30,06:00",
].join("\n");

const health = (t: TestConvex, job: string) =>
  t.run((ctx) =>
    ctx.db
      .query("syncHealth")
      .withIndex("by_job", (q) => q.eq("job", job))
      .unique(),
  );

// a client seen just now, without the vehicles fetch a waking heartbeat starts
const clientSeen = (t: TestConvex) =>
  t.run(async (ctx) => {
    const lastSeenAt = Date.now();
    const row = await ctx.db.query("clientActivity").first();
    if (row) await ctx.db.patch(row._id, { lastSeenAt });
    else {
      await ctx.db.insert("clientActivity", {
        lastSeenAt,
        activatedAt: lastSeenAt,
      });
    }
  });

// the in-memory event throttle is per job + reason; give every test its own hour
let hour = 0;
beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(Date.UTC(2026, 9, 26, 12) + hour++ * 3_600_000);
  vi.stubEnv("TRANZY_API_BASE_URL", "https://tranzy.test");
  vi.stubEnv("TRANZY_API_KEY", "test-key");
  vi.stubEnv("TRANZY_AGENCY_ID", "2");
  vi.stubEnv("SENTRY_DSN", "https://public@sentry.test/1");
  vi.stubEnv("SENTRY_ENVIRONMENT", "test");
});
afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe("syncJob", () => {
  test("a scheduled accepted run records health", async () => {
    const t = newTest();
    const sentry = stubFetch(() => json([route]));

    const result = await t.action(internal.tranzy.routes.fetchRoutes, {
      scheduled: true,
    });

    expect(result).toEqual({ outcome: "accepted", count: 1 });
    expect(sentry.events()).toEqual([]);
    expect(await health(t, "sync-routes")).toMatchObject({
      lastOutcome: "accepted",
      lastAcceptedAt: Date.now(),
      consecutiveFailures: 0,
    });
  });

  test("an empty feed is degraded and leaves the data alone", async () => {
    const t = newTest();
    let feed: unknown[] = [route];
    const sentry = stubFetch(() => json(feed));
    await t.action(internal.tranzy.routes.fetchRoutes, { scheduled: true });

    feed = [];
    vi.setSystemTime(Date.now() + 3_600_000);
    expect(
      await t.action(internal.tranzy.routes.fetchRoutes, { scheduled: true }),
    ).toEqual({ outcome: "degraded", reason: "empty feed" });

    expect(sentry.events().map((e) => e.payload)).toMatchObject([
      {
        level: "warning",
        tags: { job: "sync-routes", problem: "degraded", notify: "false" },
      },
    ]);
    expect(await health(t, "sync-routes")).toMatchObject({
      lastOutcome: "degraded",
      consecutiveFailures: 1,
    });
    expect(await t.run((ctx) => ctx.db.query("routes").collect())).toHaveLength(
      1,
    );
  });

  test("a failure is persisted, reported and rethrown", async () => {
    const t = newTest();
    const sentry = stubFetch(
      () => new Response("nope", { status: 401, statusText: "Unauthorized" }),
    );

    await expect(
      t.action(internal.tranzy.routes.fetchRoutes, { scheduled: true }),
    ).rejects.toThrow("401");

    expect(await health(t, "sync-routes")).toMatchObject({
      lastOutcome: "failed",
      consecutiveFailures: 1,
      failureSince: Date.now(),
    });
    expect(sentry.events().map((e) => e.payload.tags)).toEqual([
      { job: "sync-routes", problem: "config", notify: "false" },
    ]);
  });

  test("nothing is sent while SENTRY_ENVIRONMENT is unset", async () => {
    vi.stubEnv("SENTRY_ENVIRONMENT", undefined);
    const t = newTest();
    const sentry = stubFetch(() => json([]));
    await t.action(internal.tranzy.routes.fetchRoutes, { scheduled: true });
    expect(sentry.events()).toEqual([]);
    expect(await health(t, "sync-routes")).toMatchObject({
      lastOutcome: "degraded",
    });
  });

  test("a hanging Sentry gives up after its deadline", async () => {
    const t = newTest();
    vi.stubGlobal("fetch", (input: string | URL, init?: RequestInit) =>
      String(input).startsWith("https://sentry.test/")
        ? new Promise((_, reject) =>
            init?.signal?.addEventListener("abort", () =>
              reject(init.signal?.reason),
            ),
          )
        : Promise.resolve(json([])),
    );
    const started = performance.now();
    expect(
      await t.action(internal.tranzy.routes.fetchRoutes, { scheduled: true }),
    ).toMatchObject({ outcome: "degraded" });
    // the event gives up after 3s
    expect(performance.now() - started).toBeLessThan(4_000);
    expect(await health(t, "sync-routes")).toMatchObject({
      lastOutcome: "degraded",
    });
  }, 10_000);
});

describe("run ordering", () => {
  test("a run a newer one replaced mid-way ends idle and writes nothing", async () => {
    const t = newTest();
    const sentry = stubFetch(async () => {
      await t.mutation(internal.syncHealth.begin, {
        job: "sync-routes",
        startedAt: Date.now() + 1_000,
      });
      return json([route]);
    });
    expect(
      await t.action(internal.tranzy.routes.fetchRoutes, { scheduled: true }),
    ).toEqual({ outcome: "idle", reason: "superseded" });
    expect(await t.run((ctx) => ctx.db.query("routes").collect())).toEqual([]);
    expect(sentry.events()).toEqual([]);
  });
});

describe("realtime incidents", () => {
  const vehicle = {
    id: 1,
    label: "100",
    latitude: 46.77,
    longitude: 23.6,
    timestamp: new Date().toISOString(),
    speed: 0,
    route_id: 1,
    trip_id: "1_0",
    vehicle_type: 3,
    bike_accessible: null,
    wheelchair_accessible: null,
  };
  const notifying = (sentry: ReturnType<typeof stubFetch>) =>
    sentry
      .events()
      .filter(
        (e) => (e.payload.tags as Record<string, string>).notify !== "false",
      )
      .map((e) => e.payload);

  const withRoute = async (t: TestConvex) =>
    t.run((ctx) =>
      ctx.db.insert("routes", {
        routeId: 1,
        agencyId: 2,
        routeShortName: "M43",
        routeLongName: "",
        routeType: 3,
      }),
    );

  // one scheduled vehicles tick at `at`, with a client active
  async function tick(t: TestConvex, at: number) {
    vi.setSystemTime(at);
    await clientSeen(t);
    try {
      return await t.action(internal.tranzy.vehicles.fetchVehicles, {
        scheduled: true,
      });
    } catch {
      return null;
    }
  }

  test("upstream failures notify once the streak passes 3 runs and 60s", async () => {
    const t = newTest();
    const sentry = stubFetch(() => new Response("", { status: 400 }));
    const start = Date.now();

    for (const s of [0, 20, 40]) await tick(t, start + s * 1000);
    expect(notifying(sentry)).toEqual([]);

    await tick(t, start + 60_000);
    expect(notifying(sentry)).toMatchObject([
      { level: "warning", fingerprint: ["sync-upstream", "sync-vehicles"] },
    ]);

    // the next failures stay diagnostic until 6h have passed
    await tick(t, start + 80_000);
    await tick(t, start + 3 * 3_600_000);
    expect(notifying(sentry)).toHaveLength(1);
    await tick(t, start + 7 * 3_600_000);
    expect(notifying(sentry)).toHaveLength(2);
  });

  test("a contract error notifies at once and recovery notifies once", async () => {
    const t = newTest();
    await withRoute(t);
    let feed: unknown = [{ ...vehicle, id: "x" }];
    const sentry = stubFetch(() => json(feed));
    const start = Date.now();

    await tick(t, start);
    expect(notifying(sentry)).toMatchObject([
      { level: "error", fingerprint: ["sync-contract", "vehicles", "id"] },
    ]);

    feed = [{ ...vehicle, timestamp: new Date(start + 20_000).toISOString() }];
    await tick(t, start + 20_000);
    await tick(t, start + 40_000);
    expect(notifying(sentry)).toMatchObject([
      { level: "error" },
      {
        level: "info",
        message: { formatted: "sync-vehicles recovered" },
        fingerprint: ["sync-contract", "vehicles", "id"],
      },
    ]);
    expect(await health(t, "sync-vehicles")).toMatchObject({
      incidentOpen: false,
      lastOutcome: "accepted",
    });
  });

  test("a failure whose details keep changing stays one incident", async () => {
    const t = newTest();
    let feed: unknown = [];
    const sentry = stubFetch(() => json(feed));
    const start = Date.now();
    for (let i = 0; i < 6; i++) {
      feed = [i % 2 ? { ...vehicle, route_id: "x" } : { ...vehicle, id: "x" }];
      await tick(t, start + i * 20_000);
    }
    expect(notifying(sentry)).toMatchObject([
      { fingerprint: ["sync-contract", "vehicles", "id"] },
    ]);
    expect(sentry.events().length).toBeGreaterThan(1);
  });

  test("a static job never opens an incident: the static-health heartbeat owns the alert", async () => {
    const t = newTest();
    const sentry = stubFetch(() => json([{ ...route, route_type: 99 }]));
    await expect(
      t.action(internal.tranzy.routes.fetchRoutes, { scheduled: true }),
    ).rejects.toThrow("route_type");
    expect(notifying(sentry)).toEqual([]);
    expect(sentry.events().map((e) => e.payload)).toMatchObject([
      { fingerprint: ["sync-contract", "routes", "route_type"] },
    ]);
  });

  test("vehicles that wouldn't reach the map are degraded", async () => {
    const t = newTest();
    await withRoute(t);
    const noon = Date.UTC(2026, 9, 27, 10);
    const fresh = new Date(noon).toISOString();
    const stale = new Date(noon - 3_600_000).toISOString();
    let feed: unknown = [{ ...vehicle, timestamp: fresh, route_id: null }];
    stubFetch(() => json(feed));
    expect(await tick(t, noon)).toEqual({
      outcome: "degraded",
      reason: "no vehicle on the map",
    });
    feed = [{ ...vehicle, timestamp: stale }];
    expect(await tick(t, noon + 20_000)).toMatchObject({
      outcome: "degraded",
    });
    feed = [{ ...vehicle, timestamp: fresh, label: null }];
    expect(await tick(t, noon + 25_000)).toMatchObject({
      outcome: "degraded",
    });
    feed = [{ ...vehicle, timestamp: fresh, route_id: 999 }];
    expect(await tick(t, noon + 30_000)).toMatchObject({
      outcome: "degraded",
    });
    feed = [{ ...vehicle, timestamp: fresh }];
    expect(await tick(t, noon + 40_000)).toMatchObject({
      outcome: "accepted",
    });
  });

  test("a vehicles write from a replaced run is dropped", async () => {
    const t = newTest();
    await withRoute(t);
    for (const startedAt of [1_000, 2_000]) {
      await t.mutation(internal.syncHealth.begin, {
        job: "sync-vehicles",
        startedAt,
      });
    }
    await expect(
      t.mutation(internal.vehicles.updateVehicles, {
        vehicles: [vehicle],
        runStartedAt: 1_000,
      }),
    ).rejects.toThrow("superseded");
    expect(await t.run((ctx) => ctx.db.query("vehicles").collect())).toEqual(
      [],
    );
  });

  test("a repeated label counts once, as the row that's kept", async () => {
    const t = newTest();
    await withRoute(t);
    const now = new Date().toISOString();
    expect(
      await t.mutation(internal.vehicles.updateVehicles, {
        vehicles: [
          { ...vehicle, timestamp: now },
          { ...vehicle, timestamp: now, route_id: 999 },
        ],
        runStartedAt: Date.now(),
      }),
    ).toMatchObject({ inserted: 1, onMap: 0 });
  });
});

describe("realtime-health", () => {
  const check = (t: TestConvex) =>
    t.action(internal.realtimeHealth.check, { scheduled: true });

  test("pings the heartbeat while healthy and stops when a job is stale", async () => {
    vi.stubEnv("HEARTBEAT_URL", "https://heartbeat.test/ping");
    const t = newTest();
    const sentry = stubFetch(() => json([]));
    const start = Date.now();
    await check(t);
    expect(sentry.upstreamCalls).toEqual(["https://heartbeat.test/ping"]);

    await clientSeen(t);
    vi.setSystemTime(start + 4 * 60_000);
    await clientSeen(t);
    expect(await check(t)).toEqual(["sync-vehicles"]);
    expect(sentry.upstreamCalls).toHaveLength(1);
  });

  test("is stale when clients are active but a job stopped producing", async () => {
    const t = newTest();
    stubFetch(() => json([]));
    const start = Date.now();
    await clientSeen(t);
    await t.mutation(internal.syncHealth.record, {
      job: "sync-vehicles",
      startedAt: start,
      outcome: "accepted",
    });
    await t.mutation(internal.syncHealth.record, {
      job: "sync-trips",
      startedAt: start,
      outcome: "accepted",
    });

    vi.setSystemTime(start + 2 * 60_000);
    expect(await check(t)).toEqual([]);

    vi.setSystemTime(start + 4 * 60_000);
    await clientSeen(t);
    expect(await check(t)).toEqual(["sync-vehicles"]);
  });

  test("counts from when clients came back, not from the last idle run", async () => {
    const t = newTest();
    stubFetch(() => json([]));
    await t.mutation(internal.syncHealth.record, {
      job: "sync-vehicles",
      startedAt: Date.now() - 3_600_000,
      outcome: "accepted",
    });
    await clientSeen(t);
    expect(await check(t)).toEqual([]);
  });

  test("stays quiet while the job's own incident is failing", async () => {
    const t = newTest();
    stubFetch(() => json([]));
    const start = Date.now();
    await clientSeen(t);
    await t.mutation(internal.syncHealth.record, {
      job: "sync-trips",
      startedAt: start,
      outcome: "accepted",
    });
    for (const minutes of [5, 10]) {
      await t.mutation(internal.syncHealth.record, {
        job: "sync-vehicles",
        startedAt: start + minutes * 60_000,
        outcome: "failed",
        problem: {
          kind: "config",
          fingerprint: ["sync-config", "sync-vehicles"],
        },
      });
    }
    // a client stays active throughout
    let minute = 0;
    const at = async (target: number) => {
      for (; minute <= target; minute += 2) {
        vi.setSystemTime(start + minute * 60_000);
        await clientSeen(t);
      }
    };
    await at(12);
    expect(await check(t)).toEqual([]);

    // its producer stopped: an old incident no longer keeps the check green
    await at(25);
    expect(await check(t)).toEqual(["sync-vehicles", "sync-trips"]);

    // nor do runs that start and die before recording an outcome
    for (const job of ["sync-vehicles", "sync-trips"] as const) {
      await t.mutation(internal.syncHealth.begin, {
        job,
        startedAt: Date.now(),
      });
    }
    expect(await check(t)).toEqual(["sync-vehicles", "sync-trips"]);
  });

  describe("on a deployment that collects always", () => {
    // Wednesday 2026-11-04 12:00 in Cluj
    const noon = Date.UTC(2026, 10, 4, 10);
    const accepted = (t: TestConvex, startedAt: number) =>
      Promise.all(
        (["sync-vehicles", "sync-trips"] as const).map((job) =>
          t.mutation(internal.syncHealth.record, {
            job,
            startedAt,
            outcome: "accepted",
          }),
        ),
      );

    beforeEach(() => {
      vi.stubEnv("ETA_COLLECT_ALWAYS", "1");
      vi.setSystemTime(noon);
      vi.spyOn(console, "warn").mockImplementation(() => {});
    });

    test("expects the jobs through service hours with no client", async () => {
      const t = newTest();
      stubFetch(() => json([]));
      await accepted(t, noon - 3_600_000);
      expect(await check(t)).toEqual(["sync-vehicles", "sync-trips"]);
      await accepted(t, noon);
      expect(await check(t)).toEqual([]);
    });

    test("lets them idle at night and once the budget stops them", async () => {
      const t = newTest();
      stubFetch(() => json([]));
      await accepted(t, noon - 3_600_000);
      await t.run((ctx) =>
        ctx.db.insert("tranzyUsage", {
          serviceDate: "2026-11-04",
          requests: 4000,
          throttle: "off",
        }),
      );
      expect(await check(t)).toEqual([]);
      vi.setSystemTime(Date.UTC(2026, 10, 5, 0)); // 02:00 in Cluj
      expect(await check(t)).toEqual([]);
    });

    test("counts from the start of service hours", async () => {
      const t = newTest();
      stubFetch(() => json([]));
      vi.setSystemTime(Date.UTC(2026, 10, 4, 2, 32)); // 04:32 in Cluj
      expect(await check(t)).toEqual([]);
      vi.setSystemTime(Date.UTC(2026, 10, 4, 2, 34));
      expect(await check(t)).toEqual(["sync-vehicles"]);
    });
  });
});

describe("static-health", () => {
  const url = "https://heartbeat.test/static";
  const hourly = [
    "sync-routes",
    "sync-stops",
    "sync-stop-times",
    "sync-schedules",
  ] as const;
  const daily = ["sync-shapes", "sync-agencies"] as const;
  const check = (t: TestConvex, scheduled = true) =>
    t.action(internal.staticHealth.check, { scheduled });
  const record = (
    t: TestConvex,
    jobs: readonly ((typeof hourly)[number] | (typeof daily)[number])[],
    outcome: "accepted" | "degraded" | "failed" = "accepted",
  ) =>
    Promise.all(
      jobs.map((job) =>
        t.mutation(internal.syncHealth.record, {
          job,
          startedAt: Date.now(),
          outcome,
        }),
      ),
    );
  const pass = (minutes: number) =>
    vi.setSystemTime(Date.now() + minutes * 60_000);

  beforeEach(() => {
    vi.stubEnv("SYNC_HEARTBEAT_URL", url);
    vi.spyOn(console, "warn").mockImplementation(() => {});
  });

  test("pings while every job has a recent accepted run", async () => {
    const t = newTest();
    const { upstreamCalls } = stubFetch(() => json([]));
    await record(t, [...hourly, ...daily]);
    expect(await check(t)).toEqual([]);
    expect(upstreamCalls).toEqual([url]);
  });

  test.each(["degraded", "failed"] as const)(
    "one %s timetable run still pings, a second in a row stops it",
    async (outcome) => {
      const t = newTest();
      const { upstreamCalls } = stubFetch(() => json([]));
      const others = hourly.filter((job) => job !== "sync-schedules");
      await record(t, [...hourly, ...daily]);

      pass(60);
      await record(t, others);
      await record(t, ["sync-schedules"], outcome);
      pass(59);
      expect(await check(t)).toEqual([]);
      expect(upstreamCalls).toHaveLength(1);

      pass(1);
      await record(t, others);
      await record(t, ["sync-schedules"], outcome);
      pass(31);
      expect(await check(t)).toEqual(["sync-schedules"]);
      expect(upstreamCalls).toHaveLength(1);

      await record(t, ["sync-schedules"]);
      expect(await check(t)).toEqual([]);
      expect(upstreamCalls).toHaveLength(2);
    },
  );

  test("a daily job that stops running goes stale after a missed day", async () => {
    const t = newTest();
    stubFetch(() => json([]));
    await record(t, daily);
    pass(24 * 60);
    await record(t, ["sync-shapes"], "degraded");
    // shapes confirms a held change about an hour later
    pass(65);
    await record(t, hourly);
    expect(await check(t)).toEqual([]);
    pass(56);
    expect(await check(t)).toEqual([...daily]);
  });

  test("a job that never succeeded is stale", async () => {
    const t = newTest();
    const { upstreamCalls } = stubFetch(() => json([]));
    await record(t, hourly);
    expect(await check(t)).toEqual([...daily]);
    expect(upstreamCalls).toEqual([]);
  });

  test("a manual check never pings, nor does one with no heartbeat set", async () => {
    const t = newTest();
    const { upstreamCalls } = stubFetch(() => json([]));
    await record(t, [...hourly, ...daily]);
    await check(t, false);
    vi.stubEnv("SYNC_HEARTBEAT_URL", undefined);
    await check(t);
    expect(upstreamCalls).toEqual([]);
  });
});

describe("realtime gate", () => {
  test("a scheduled run with no active client is idle and calls nothing", async () => {
    const t = newTest();
    const sentry = stubFetch(() => json([]));
    expect(
      await t.action(internal.tranzy.trips.fetchTrips, { scheduled: true }),
    ).toEqual({ outcome: "idle" });
    expect(sentry.upstreamCalls).toEqual([]);
    expect(await health(t, "sync-trips")).toBeNull();
  });

  test("a manual run fetches even with no active client", async () => {
    const t = newTest();
    const sentry = stubFetch(() => json([]));
    await t.action(internal.tranzy.trips.fetchTrips, {});
    expect(sentry.upstreamCalls).toEqual(["https://tranzy.test/trips"]);
  });

  test("an active client lets the scheduled run through", async () => {
    const t = newTest();
    stubFetch(() => json([]));
    await clientSeen(t);
    expect(
      await t.action(internal.tranzy.trips.fetchTrips, { scheduled: true }),
    ).toEqual({ outcome: "degraded", reason: "empty feed" });
  });

  describe("on a deployment that collects always", () => {
    // Wednesday 2026-11-04 12:00 in Cluj
    const noon = Date.UTC(2026, 10, 4, 10);
    const usage = (t: TestConvex, requests: number) =>
      t.run((ctx) =>
        ctx.db.insert("tranzyUsage", { serviceDate: "2026-11-04", requests }),
      );
    const fetchVehicles = (t: TestConvex) =>
      t.action(internal.tranzy.vehicles.fetchVehicles, { scheduled: true });

    beforeEach(() => {
      vi.stubEnv("ETA_COLLECT_ALWAYS", "1");
      vi.setSystemTime(noon);
    });

    test("runs with no client and counts the request", async () => {
      const t = newTest();
      const sentry = stubFetch(() => json([]));
      await fetchVehicles(t);
      expect(sentry.upstreamCalls).toEqual(["https://tranzy.test/vehicles"]);
      expect(await t.query(internal.tranzy.usage.today, {})).toMatchObject({
        requests: 1,
      });
    });

    test("stops past the budget, but a client still syncs", async () => {
      const t = newTest();
      vi.spyOn(console, "warn").mockImplementation(() => {});
      const sentry = stubFetch(() => json([]));
      await usage(t, 4000);
      expect(await fetchVehicles(t)).toEqual({ outcome: "idle" });
      expect(sentry.upstreamCalls).toEqual([]);

      await clientSeen(t);
      await fetchVehicles(t);
      expect(sentry.upstreamCalls).toEqual(["https://tranzy.test/vehicles"]);
    });

    test("sleeps outside service hours", async () => {
      const t = newTest();
      const sentry = stubFetch(() => json([]));
      vi.setSystemTime(Date.UTC(2026, 10, 4, 0)); // 02:00 in Cluj
      expect(await fetchVehicles(t)).toEqual({ outcome: "idle" });
      expect(sentry.upstreamCalls).toEqual([]);
    });
  });
});

describe("syncHealth.record", () => {
  test("ignores a run that finishes after a newer one started", async () => {
    const t = newTest();
    const record = (startedAt: number, outcome: "accepted" | "failed") =>
      t.mutation(internal.syncHealth.record, {
        job: "sync-stops",
        startedAt,
        outcome,
      });
    await record(2_000, "failed");
    await record(1_000, "accepted");
    expect(await health(t, "sync-stops")).toMatchObject({
      lastAttemptStartedAt: 2_000,
      lastOutcome: "failed",
      consecutiveFailures: 1,
      failureSince: 2_000,
    });

    await record(3_000, "failed");
    await record(4_000, "accepted");
    const row = await health(t, "sync-stops");
    expect(row).toMatchObject({
      lastAcceptedAt: 4_000,
      consecutiveFailures: 0,
    });
    expect(row?.failureSince).toBeUndefined();
  });
});

describe("heartbeat", () => {
  // holds back the vehicles fetch it schedules
  beforeEach(() => {
    vi.useFakeTimers({ now: Date.now() });
  });

  test("activatedAt moves only when a heartbeat ends an idle stretch", async () => {
    const t = newTest();
    const activity = () =>
      t.run((ctx) => ctx.db.query("clientActivity").first());
    const start = Date.now();

    await t.mutation(api.activity.heartbeat, {});
    vi.setSystemTime(start + 60_000);
    await t.mutation(api.activity.heartbeat, {});
    expect(await activity()).toMatchObject({
      lastSeenAt: start + 60_000,
      activatedAt: start,
    });

    vi.setSystemTime(start + 10 * 60_000);
    await t.mutation(api.activity.heartbeat, {});
    expect(await activity()).toMatchObject({
      activatedAt: start + 10 * 60_000,
    });
  });

  test("a singleton from before activatedAt bootstraps from lastSeenAt", async () => {
    const t = newTest();
    const lastSeenAt = Date.now() - 60_000;
    await t.run((ctx) => ctx.db.insert("clientActivity", { lastSeenAt }));
    await t.mutation(api.activity.heartbeat, {});
    expect(
      await t.run((ctx) => ctx.db.query("clientActivity").first()),
    ).toMatchObject({ activatedAt: lastSeenAt });
  });
});

describe("fetchSchedules", () => {
  const seed = async (t: TestConvex, stored: string[]) =>
    t.run(async (ctx) => {
      await ctx.db.insert("routes", {
        routeId: 1,
        agencyId: 2,
        routeShortName: "M43",
        routeLongName: "",
        routeType: 3,
      });
      for (const serviceDay of stored) {
        await ctx.db.insert("schedules", {
          routeShortName: "M43",
          serviceDay,
          routeLongName: "",
          serviceName: "",
          serviceStart: "",
          inStopName: "",
          outStopName: "",
          inDepartures: [],
          outDepartures: [],
          syncedAt: 0,
        });
      }
    });
  const noTimes = csv.split("\n").slice(0, 5).join("\n");
  const notRunning = `${noTimes}\nNu circula,Nu circula`;
  const ctp =
    (byDay: Record<string, number | "notRunning" | "noTimes">) =>
    (url: string): Response => {
      const day = url.match(/orar_M43_(\w+)\.csv$/)?.[1] ?? "";
      const status = byDay[day] ?? 404;
      if (status === "notRunning") return new Response(notRunning);
      if (status === "noTimes") return new Response(noTimes);
      return new Response(status === 200 ? csv : "", { status });
    };

  const stored = (t: TestConvex) =>
    t.run(async (ctx) =>
      (await ctx.db.query("schedules").collect()).map((s) => s.serviceDay),
    );

  test("weekday-only line with weekday baseline is accepted", async () => {
    const t = newTest();
    await seed(t, ["lv"]);
    stubFetch(ctp({ lv: 200 }));
    expect(
      await t.action(internal.ctp.schedules.fetchSchedules, {}),
    ).toMatchObject({ outcome: "accepted", count: 1 });
  });

  test("an unchanged timetable keeps its syncedAt", async () => {
    const t = newTest();
    await seed(t, []);
    stubFetch(ctp({ lv: 200 }));
    await t.action(internal.ctp.schedules.fetchSchedules, {});
    const syncedAt = () =>
      t.run(
        async (ctx) => (await ctx.db.query("schedules").unique())?.syncedAt,
      );
    const first = await syncedAt();
    vi.setSystemTime(Date.now() + 3_600_000);
    await t.action(internal.ctp.schedules.fetchSchedules, {});
    expect(await syncedAt()).toBe(first);
  });

  test("a timetable CTP drops is deleted once the next run confirms", async () => {
    const t = newTest();
    await seed(t, ["lv", "s"]);
    stubFetch(ctp({ lv: 200, s: 404 }));
    expect(
      await t.action(internal.ctp.schedules.fetchSchedules, {}),
    ).toMatchObject({ outcome: "degraded" });
    expect(await stored(t)).toEqual(["lv", "s"]);

    vi.setSystemTime(Date.now() + 3_600_000);
    expect(
      await t.action(internal.ctp.schedules.fetchSchedules, {}),
    ).toMatchObject({ outcome: "accepted", count: 1 });
    expect(await stored(t)).toEqual(["lv"]);
  });

  test("a day CTP marks as not running is deleted like a missing file", async () => {
    const t = newTest();
    await seed(t, ["lv", "s"]);
    stubFetch(ctp({ lv: 200, s: "notRunning" }));
    await t.action(internal.ctp.schedules.fetchSchedules, {});
    vi.setSystemTime(Date.now() + 3_600_000);
    expect(
      await t.action(internal.ctp.schedules.fetchSchedules, {}),
    ).toMatchObject({ outcome: "accepted", count: 1 });
    expect(await stored(t)).toEqual(["lv"]);
  });

  test("a stored timetable that fails stays served and degrades the run", async () => {
    const t = newTest();
    await seed(t, ["lv", "s"]);
    stubFetch(ctp({ lv: 200, s: 503 }));
    expect(
      await t.action(internal.ctp.schedules.fetchSchedules, {}),
    ).toMatchObject({
      outcome: "degraded",
      reason: "1 timetables failed: M43:s (HTTP 503)",
    });
    expect(await stored(t)).toEqual(["lv", "s"]);
  });

  // 35 lost its weekday timetable over Christmas 2026, until CTP's next file
  test.each([404, "noTimes"] as const)(
    "a weekday timetable that vanishes (%s) while the weekend stays is kept",
    async (lv) => {
      const t = newTest();
      await seed(t, ["lv", "s", "d"]);
      stubFetch(ctp({ lv, s: 200, d: 200 }));
      for (let run = 0; run < 2; run++) {
        expect(
          await t.action(internal.ctp.schedules.fetchSchedules, {}),
        ).toMatchObject({
          outcome: "degraded",
          reason: "1 timetables failed: M43:lv (weekday timetable vanished)",
        });
        expect(await stored(t)).toEqual(["lv", "s", "d"]);
        vi.setSystemTime(Date.now() + 3_600_000);
      }
    },
  );

  // several lines, so one deletion isn't held for a second run
  test("a vanished weekday is kept when the weekend fetch fails too", async () => {
    const t = newTest();
    await seed(t, ["lv", "s"]);
    const others = ["1", "2", "3", "4", "5", "6"];
    await t.run(async (ctx) => {
      const route = await ctx.db.query("routes").first();
      const schedule = await ctx.db.query("schedules").first();
      if (!route || !schedule) throw new Error("not seeded");
      const { _id: _r, _creationTime: _rc, ...routeFields } = route;
      const { _id: _s, _creationTime: _sc, ...scheduleFields } = schedule;
      for (const [i, routeShortName] of others.entries()) {
        await ctx.db.insert("routes", {
          ...routeFields,
          routeId: i + 2,
          routeShortName,
        });
        await ctx.db.insert("schedules", { ...scheduleFields, routeShortName });
      }
    });
    const m43 = ctp({ lv: 404, s: 503 });
    stubFetch((url) => {
      if (url.includes("orar_M43_")) return m43(url);
      return url.endsWith("_lv.csv")
        ? new Response(csv)
        : new Response("", { status: 404 });
    });
    expect(
      await t.action(internal.ctp.schedules.fetchSchedules, {}),
    ).toMatchObject({ outcome: "degraded", count: others.length });
    expect(await stored(t)).toEqual(["lv", "s", ...others.map(() => "lv")]);
  });

  test("a weekday CTP marks as not running is deleted", async () => {
    const t = newTest();
    await seed(t, ["lv", "s", "d"]);
    stubFetch(ctp({ lv: "notRunning", s: 200, d: 200 }));
    await t.action(internal.ctp.schedules.fetchSchedules, {});
    vi.setSystemTime(Date.now() + 3_600_000);
    expect(
      await t.action(internal.ctp.schedules.fetchSchedules, {}),
    ).toMatchObject({ outcome: "accepted", count: 2 });
    expect(await stored(t)).toEqual(["s", "d"]);
  });

  test("a weekend-only line without a weekday file is accepted", async () => {
    const t = newTest();
    await seed(t, ["s", "d"]);
    stubFetch(ctp({ lv: 404, s: 200, d: 200 }));
    expect(
      await t.action(internal.ctp.schedules.fetchSchedules, {}),
    ).toMatchObject({ outcome: "accepted", count: 2 });
  });

  test("no timetables at all is degraded", async () => {
    const t = newTest();
    await seed(t, []);
    stubFetch(ctp({}));
    expect(await t.action(internal.ctp.schedules.fetchSchedules, {})).toEqual({
      outcome: "degraded",
      reason: "no timetables",
    });
  });
});

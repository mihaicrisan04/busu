/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { api, internal } from "./_generated/api";
import schema from "./schema";

const modules = import.meta.glob("./**/*.ts");
const newTest = () => convexTest(schema, modules);
type TestConvex = ReturnType<typeof newTest>;

type Sent = { type: string; payload: Record<string, unknown> };

// Routes every outbound request: Sentry envelopes are captured, everything
// else (Tranzy, ctpcj.ro) goes to `upstream`.
function stubFetch(upstream: (url: string) => Response | Promise<Response>) {
  const sent: Sent[] = [];
  const upstreamCalls: string[] = [];
  vi.stubGlobal("fetch", async (input: string | URL, init?: RequestInit) => {
    const url = String(input);
    if (url.startsWith("https://sentry.test/")) {
      const [, header, payload] = String(init?.body)
        .split("\n")
        .map((line) => JSON.parse(line));
      sent.push({ type: header.type, payload });
      return new Response("{}");
    }
    upstreamCalls.push(url);
    return upstream(url);
  });
  return {
    upstreamCalls,
    checkIns: () => sent.filter((s) => s.type === "check_in"),
    events: () => sent.filter((s) => s.type === "event"),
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
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe("syncJob", () => {
  test("a scheduled accepted run records health and checks in ok", async () => {
    const t = newTest();
    const sentry = stubFetch(() => json([route]));

    const result = await t.action(internal.tranzy.routes.fetchRoutes, {
      scheduled: true,
    });

    expect(result).toEqual({ outcome: "accepted", count: 1 });
    expect(sentry.checkIns().map((c) => c.payload)).toMatchObject([
      { monitor_slug: "sync-routes", status: "ok", environment: "test" },
    ]);
    expect(sentry.events()).toEqual([]);
    expect(await health(t, "sync-routes")).toMatchObject({
      lastOutcome: "accepted",
      lastAcceptedAt: Date.now(),
      consecutiveFailures: 0,
    });
  });

  test("a manual run never checks in", async () => {
    const t = newTest();
    const sentry = stubFetch(() => json([route]));
    await t.action(internal.tranzy.routes.fetchRoutes, {});
    expect(sentry.checkIns()).toEqual([]);
  });

  test("an empty feed is degraded and leaves the data alone", async () => {
    const t = newTest();
    let feed: unknown[] = [route];
    const sentry = stubFetch(() => json(feed));
    await t.action(internal.tranzy.routes.fetchRoutes, { scheduled: true });

    feed = [];
    expect(
      await t.action(internal.tranzy.routes.fetchRoutes, { scheduled: true }),
    ).toEqual({ outcome: "degraded", reason: "empty feed" });

    expect(sentry.checkIns().map((c) => c.payload.status)).toEqual([
      "ok",
      "error",
    ]);
    expect(sentry.events().map((e) => e.payload)).toMatchObject([
      { level: "warning", tags: { job: "sync-routes", notify: "false" } },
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
    expect(sentry.checkIns().map((c) => c.payload.status)).toEqual(["error"]);
    expect(sentry.events().map((e) => e.payload.tags)).toEqual([
      { job: "sync-routes", notify: "false" },
    ]);
  });

  test("nothing is sent while SENTRY_ENVIRONMENT is unset", async () => {
    vi.stubEnv("SENTRY_ENVIRONMENT", undefined);
    const t = newTest();
    const sentry = stubFetch(() => json([]));
    await t.action(internal.tranzy.routes.fetchRoutes, { scheduled: true });
    expect([...sentry.checkIns(), ...sentry.events()]).toEqual([]);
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
        : Promise.resolve(json([route])),
    );
    const started = performance.now();
    expect(
      await t.action(internal.tranzy.routes.fetchRoutes, { scheduled: true }),
    ).toMatchObject({ outcome: "accepted" });
    expect(performance.now() - started).toBeLessThan(4_500);
    expect(await health(t, "sync-routes")).toMatchObject({
      lastOutcome: "accepted",
    });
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
    await t.mutation(api.activity.heartbeat, {});
    expect(
      await t.action(internal.tranzy.trips.fetchTrips, { scheduled: true }),
    ).toEqual({ outcome: "degraded", reason: "empty feed" });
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
  const ctp =
    (byDay: Record<string, number>) =>
    (url: string): Response => {
      const day = url.match(/orar_M43_(\w+)\.csv$/)?.[1] ?? "";
      const status = byDay[day] ?? 404;
      return new Response(status === 200 ? csv : "", { status });
    };

  test("weekday-only line with weekday baseline is accepted", async () => {
    const t = newTest();
    await seed(t, ["lv"]);
    stubFetch(ctp({ lv: 200 }));
    expect(
      await t.action(internal.ctp.schedules.fetchSchedules, {}),
    ).toMatchObject({ outcome: "accepted", count: 1 });
  });

  test("a stored timetable that now 404s is degraded but still upserts the rest", async () => {
    const t = newTest();
    await seed(t, ["lv", "s"]);
    stubFetch(ctp({ lv: 200, s: 404 }));
    expect(
      await t.action(internal.ctp.schedules.fetchSchedules, {}),
    ).toMatchObject({
      outcome: "degraded",
      reason: "1 stored timetables missing: M43:s",
    });
    const lv = await t.run((ctx) =>
      ctx.db
        .query("schedules")
        .withIndex("by_short_name_service", (q) =>
          q.eq("routeShortName", "M43").eq("serviceDay", "lv"),
        )
        .unique(),
    );
    expect(lv?.inDepartures).toEqual(["05:30"]);
  });

  test("a stored timetable that fails is degraded", async () => {
    const t = newTest();
    await seed(t, ["lv", "s"]);
    stubFetch(ctp({ lv: 200, s: 503 }));
    expect(
      await t.action(internal.ctp.schedules.fetchSchedules, {}),
    ).toMatchObject({ outcome: "degraded" });
  });

  test("the first scrape needs every fetch to succeed", async () => {
    const t = newTest();
    await seed(t, []);
    stubFetch(ctp({ lv: 200, s: 503 }));
    expect(
      await t.action(internal.ctp.schedules.fetchSchedules, {}),
    ).toMatchObject({
      outcome: "degraded",
      reason: "1 timetables failed on the first scrape",
    });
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

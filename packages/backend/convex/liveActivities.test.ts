/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { api, internal } from "./_generated/api";
import type { Id } from "./_generated/dataModel";
import { pemToDer } from "./apns";
import {
  type BusView,
  decide,
  type StationRow,
  stationRows,
} from "./liveActivities";
import { PLUS } from "./plus/config";
import schema from "./schema";

const modules = import.meta.glob("./**/*.ts");
const newTest = () => convexTest(schema, modules);
type TestConvex = ReturnType<typeof newTest>;

const NOW = Date.UTC(2026, 10, 2, 10);
const S = (ms: number) => Math.round(ms / 1000);

beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(NOW);
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
});

const token = (n: number) => n.toString(16).padStart(2, "0").repeat(32);

const station = {
  platform: "ios" as const,
  pushToken: token(1),
  kind: "station" as const,
  stopId: 103,
  stationName: "Piața Unirii",
  expiresAt: NOW + 30 * 60_000,
};

const activities = (t: TestConvex) =>
  t.run((ctx) => ctx.db.query("liveActivities").collect());

const seedStop = (t: TestConvex, stopId = 103) =>
  t.run((ctx) =>
    ctx.db.insert("stops", {
      stopId,
      stopName: `Stop ${stopId}`,
      stopLat: 46.77,
      stopLon: 23.59,
    }),
  );

const seedVehicle = (t: TestConvex) =>
  t.run((ctx) =>
    ctx.db.insert("vehicles", {
      label: "851",
      latitude: 46.76,
      longitude: 23.59,
      timestamp: new Date(NOW).toISOString(),
    }),
  );

// the stored row: what start keeps of a registration
const stored = (args: typeof station) => ({
  platform: args.platform,
  pushToken: args.pushToken,
  kind: args.kind,
  stopId: args.stopId,
  expiresAt: args.expiresAt,
});

describe("registration", () => {
  test("start, rotate the token, end", async () => {
    const t = newTest();
    await seedStop(t);
    const id = await t.mutation(api.liveActivities.start, station);
    const [row] = await activities(t);
    expect(row).toMatchObject(stored(station));
    // the names are for the app: nothing reads them here
    expect(row).not.toHaveProperty("stationName");

    await t.mutation(api.liveActivities.updateToken, {
      id,
      pushToken: token(2),
    });
    expect((await activities(t))[0].pushToken).toBe(token(2));

    await t.mutation(api.liveActivities.end, { id });
    expect(await activities(t)).toEqual([]);
    // ending twice, or an id from elsewhere, is a no-op
    await t.mutation(api.liveActivities.end, { id });
    await t.mutation(api.liveActivities.end, { id: "not-an-id" });
  });

  test("caps the duration at 8 hours and replaces a re-registered token", async () => {
    const t = newTest();
    await seedStop(t);
    const vehicleId = await seedVehicle(t);
    await t.mutation(api.liveActivities.start, station);
    const later = NOW + 60_000;
    vi.setSystemTime(later);
    await t.mutation(api.liveActivities.start, {
      ...station,
      kind: "bus",
      vehicleId,
      routeShortName: "25",
      expiresAt: later + 8 * 3600_000 + 60_000,
    });
    expect(await activities(t)).toEqual([
      expect.objectContaining({
        kind: "bus",
        vehicleId,
        expiresAt: later + 8 * 3600_000,
      }),
    ]);
  });

  test("rejects what it can't push to", async () => {
    const t = newTest();
    await seedStop(t);
    const vehicleId = await seedVehicle(t);
    const start = (args: Record<string, unknown>) =>
      t.mutation(api.liveActivities.start, { ...station, ...args } as never);

    await expect(start({ pushToken: "aa11" })).rejects.toThrow("push token");
    await expect(start({ pushToken: `${token(1)}zz` })).rejects.toThrow(
      "push token",
    );
    await expect(start({ pushToken: "ab".repeat(300) })).rejects.toThrow(
      "push token",
    );
    await expect(start({ expiresAt: NOW - 1 })).rejects.toThrow("in the past");
    await expect(start({ expiresAt: Number.NaN })).rejects.toThrow(
      "in the past",
    );
    await expect(start({ expiresAt: NOW + 24 * 3600_000 })).rejects.toThrow(
      "8 hours",
    );
    await expect(start({ stopId: 999 })).rejects.toThrow("unknown stop");
    // a bus needs a vehicle, and one that exists
    await expect(start({ kind: "bus" })).rejects.toThrow();
    await expect(start({ kind: "bus", vehicleId: "nope" })).rejects.toThrow(
      "unknown vehicle",
    );
    await t.run((ctx) => ctx.db.delete(vehicleId));
    await expect(start({ kind: "bus", vehicleId })).rejects.toThrow(
      "unknown vehicle",
    );
    await expect(
      t.mutation(api.liveActivities.updateToken, {
        id: "whatever",
        pushToken: "../evil",
      }),
    ).rejects.toThrow("push token");
    expect(await activities(t)).toEqual([]);
  });

  test("keeps the RevenueCat app user id, and refuses a malformed one", async () => {
    const t = newTest();
    await seedStop(t);
    await t.mutation(api.liveActivities.start, {
      ...station,
      appUserId: "$RCAnonymousID:4f1c",
    });
    expect(await activities(t)).toMatchObject([
      { appUserId: "$RCAnonymousID:4f1c" },
    ]);
    await expect(
      t.mutation(api.liveActivities.start, {
        ...station,
        appUserId: "has spaces/and slashes",
      }),
    ).rejects.toThrow("bad app user id");
  });

  test("caps the activities per stop", async () => {
    const t = newTest();
    await seedStop(t);
    for (let i = 0; i < 50; i++) {
      await t.mutation(api.liveActivities.start, {
        ...station,
        pushToken: token(i),
      });
    }
    await expect(
      t.mutation(api.liveActivities.start, {
        ...station,
        pushToken: token(50),
      }),
    ).rejects.toThrow("too many");
    // a re-registration replaces its own row, so it still fits
    await t.mutation(api.liveActivities.start, station);
    expect(await activities(t)).toHaveLength(50);
  });
});

describe("stationRows", () => {
  const bus = (line: string, inMin: number, seenAgoS = 10) => ({
    routeShortName: line,
    routeType: 3,
    arrivesAt: NOW + inMin * 60_000,
    positionAt: NOW - seenAgoS * 1000,
  });
  const scheduled = (line: string, inMin: number, exact = false) => ({
    routeShortName: line,
    routeType: 0,
    at: NOW + inMin * 60_000,
    exact,
  });

  test("one row per line, live first, three soonest, until 30 s past", () => {
    expect(
      stationRows(
        [bus("25", 6), bus("25", 2), bus("35", -1), bus("M43", 9)],
        [scheduled("25", 1), scheduled("35", 4), scheduled("101", 20)],
        NOW,
      ),
    ).toEqual([
      {
        line: "25",
        routeType: 3,
        arrivesAt: S(NOW + 120_000),
        source: "live",
        exact: false,
      },
      {
        line: "35",
        routeType: 0,
        arrivesAt: S(NOW + 240_000),
        source: "scheduled",
        exact: false,
      },
      {
        line: "M43",
        routeType: 3,
        arrivesAt: S(NOW + 540_000),
        source: "live",
        exact: false,
      },
    ]);
    // a bus at its time reads "now" until half a minute past it
    expect(stationRows([bus("35", -0.4)], [], NOW)).toHaveLength(1);
    expect(stationRows([bus("35", -0.5)], [scheduled("35", 4)], NOW)).toEqual([
      {
        line: "35",
        routeType: 0,
        arrivesAt: S(NOW + 240_000),
        source: "scheduled",
        exact: false,
      },
    ]);
  });

  test("live under two minutes old, an estimate up to ten, then the timetable", () => {
    const rows = stationRows(
      [bus("25", 5, 119), bus("35", 5, 121), bus("M43", 5, 601)],
      [scheduled("25", 3), scheduled("35", 3), scheduled("M43", 7)],
      NOW,
    );
    expect(rows.map((r) => [r.line, r.source, r.arrivesAt])).toEqual([
      ["25", "live", S(NOW + 300_000)],
      ["35", "estimated", S(NOW + 300_000)],
      ["M43", "scheduled", S(NOW + 420_000)],
    ]);
    // only a timetable row at the line's first stop is exact
    expect(
      stationRows([], [scheduled("25", 3, true), scheduled("35", 4)], NOW),
    ).toMatchObject([
      { line: "25", exact: true },
      { line: "35", exact: false },
    ]);
    // a live bus beats an estimated one, wherever they are
    expect(
      stationRows([bus("25", 9, 30), bus("25", 2, 300)], [], NOW),
    ).toMatchObject([{ source: "live", arrivesAt: S(NOW + 540_000) }]);
  });
});

describe("decide", () => {
  const row = { expiresAt: NOW + 60 * 60_000 };
  const rows = [
    {
      line: "25",
      routeType: 3,
      arrivesAt: S(NOW) + 300,
      source: "live",
      exact: false,
    },
  ] satisfies StationRow[];
  const stationView = { kind: "station" as const, rows };
  const bus = (view: BusView) => ({ kind: "bus" as const, bus: view });
  const approaching = (inMs: number, fresh = true) =>
    bus({ status: "approaching", arrivesAt: NOW + inMs, atStop: false, fresh });

  test("sends a station update when what it shows changes, at most every 30 s", () => {
    const first = decide(row, stationView, NOW);
    expect(first).toMatchObject({ event: "update", priority: 5 });
    expect(first?.payload).toEqual({
      aps: {
        timestamp: S(NOW),
        event: "update",
        "content-state": { rows, updatedAt: S(NOW) },
        "stale-date": S(NOW) + 180,
      },
    });

    const sent = { ...row, lastSentHash: first?.hash, lastSentAt: NOW };
    expect(decide(sent, stationView, NOW + 60_000)).toBeNull();
    // under a minute of drift is the same whole minute
    const drift = [{ ...rows[0], arrivesAt: rows[0].arrivesAt + 20 }];
    expect(
      decide(sent, { kind: "station", rows: drift }, NOW + 60_000),
    ).toBeNull();

    const later = [{ ...rows[0], arrivesAt: rows[0].arrivesAt + 120 }];
    expect(
      decide(sent, { kind: "station", rows: later }, NOW + 10_000),
    ).toBeNull();
    expect(
      decide(sent, { kind: "station", rows: later }, NOW + 30_000),
    ).toMatchObject({ event: "update" });
    // the first row passing changes the set
    expect(
      decide(sent, { kind: "station", rows: [] }, NOW + 30_000),
    ).toMatchObject({ event: "update" });
    // a bus going from live to estimated changes what the row says
    const estimated = [{ ...rows[0], source: "estimated" as const }];
    expect(
      decide(sent, { kind: "station", rows: estimated }, NOW + 30_000),
    ).toMatchObject({ event: "update" });
  });

  test("refreshes an unchanged station before it goes stale", () => {
    const sent = {
      ...row,
      lastSentHash: decide(row, stationView, NOW)?.hash,
      lastSentAt: NOW,
    };
    expect(decide(sent, stationView, NOW + 119_000)).toBeNull();
    const refresh = decide(sent, stationView, NOW + 120_000);
    expect(refresh).toMatchObject({ event: "update" });
    expect(refresh?.payload.aps["stale-date"]).toBe(S(NOW + 120_000) + 180);
  });

  test("pushes when a row becomes due, so the phone reads it as now", () => {
    // last refreshed at 3:55, 5 min out at NOW: due from 4:30 on
    const sent = {
      ...row,
      lastSentHash: decide(row, stationView, NOW)?.hash,
      lastSentAt: NOW + 235_000,
    };
    expect(decide(sent, stationView, NOW + 269_000)).toBeNull();
    const due = decide(sent, stationView, NOW + 271_000);
    expect(due).toMatchObject({ event: "update" });

    const bus5 = approaching(300_000);
    const busSent = {
      ...row,
      lastSentHash: decide(row, bus5, NOW)?.hash,
      lastSentAt: NOW + 235_000,
    };
    expect(decide(busSent, bus5, NOW + 269_000)).toBeNull();
    expect(decide(busSent, bus5, NOW + 271_000)).toMatchObject({
      event: "update",
      priority: 10,
    });
  });

  test("ends at expiry with a dismissal date, throttle or not", () => {
    const sent = { expiresAt: NOW, lastSentAt: NOW - 1000 };
    const end = decide(sent, stationView, NOW);
    expect(end?.event).toBe("end");
    expect(end?.payload.aps["dismissal-date"]).toBe(S(NOW) + 60);
  });

  test("keeps sending an end that didn't get through", () => {
    const ending = { ...row, endingSince: NOW - 20_000, lastSentAt: NOW };
    expect(decide(ending, stationView, NOW)).toMatchObject({ event: "end" });
    expect(decide(ending, bus({ status: "lost" }), NOW)).toMatchObject({
      event: "end",
      hash: "lost",
    });
  });

  test("follows a bus: urgent when close, stale before it's due", () => {
    const far = decide(row, approaching(600_000), NOW);
    expect(far).toMatchObject({ event: "update", priority: 5 });
    expect(far?.payload.aps["content-state"]).toEqual({
      arrivesAt: S(NOW) + 600,
      atStation: false,
      updatedAt: S(NOW),
    });
    expect(far?.payload.aps["stale-date"]).toBe(S(NOW) + 180);

    const close = decide(row, approaching(90_000), NOW);
    expect(close).toMatchObject({ priority: 10 });
    expect(close?.payload.aps["stale-date"]).toBe(S(NOW) + 60);

    // fresh: refreshed before it goes stale
    const sent = { ...row, lastSentHash: far?.hash, lastSentAt: NOW };
    expect(decide(sent, approaching(600_000), NOW + 60_000)).toBeNull();
    expect(decide(sent, approaching(600_000), NOW + 120_000)).toMatchObject({
      event: "update",
    });
  });

  test("a bus not seen for two minutes goes out stale and isn't refreshed", () => {
    const fresh = decide(row, approaching(600_000), NOW);
    const sent = { ...row, lastSentHash: fresh?.hash, lastSentAt: NOW };
    const old = decide(sent, approaching(600_000, false), NOW + 30_000);
    expect(old).toMatchObject({ event: "update" });
    expect(old?.payload.aps["stale-date"]).toBe(S(NOW + 30_000));

    const oldSent = { ...row, lastSentHash: old?.hash, lastSentAt: NOW };
    expect(
      decide(oldSent, approaching(600_000, false), NOW + 300_000),
    ).toBeNull();
  });

  test("ends when the bus reaches or passes the stop, waits when it's lost", () => {
    const at = decide(
      row,
      bus({ status: "approaching", arrivesAt: NOW, atStop: true, fresh: true }),
      NOW,
    );
    expect(at).toMatchObject({ event: "end", priority: 10 });
    expect(at?.payload.aps["content-state"]).toMatchObject({ atStation: true });

    expect(decide(row, bus({ status: "passed" }), NOW)).toMatchObject({
      event: "end",
    });
    expect(decide(row, bus({ status: "lost" }), NOW)).toBeNull();
    expect(
      decide({ expiresAt: NOW }, bus({ status: "lost" }), NOW),
    ).toMatchObject({ event: "end", priority: 5 });
  });
});

describe("push", () => {
  async function apnsEnv() {
    const keys = await crypto.subtle.generateKey(
      { name: "ECDSA", namedCurve: "P-256" },
      true,
      ["sign", "verify"],
    );
    const der = new Uint8Array(
      await crypto.subtle.exportKey("pkcs8", keys.privateKey),
    );
    const body = btoa(String.fromCharCode(...der));
    const pem = `-----BEGIN PRIVATE KEY-----\n${body.match(/.{1,64}/g)?.join("\n")}\n-----END PRIVATE KEY-----`;
    vi.stubEnv("APNS_KEY_ID", `KEY${Math.random()}`);
    vi.stubEnv("APNS_TEAM_ID", "QJLTVSB2G4");
    vi.stubEnv("APNS_PRIVATE_KEY", pem);
    vi.stubEnv("APNS_TOPIC", "com.mihaicrisan.busucluj.dev");
    vi.stubEnv("APNS_HOST", "api.sandbox.push.apple.com");
    return keys.publicKey;
  }

  function stubApns(status = 200, reason?: string) {
    const calls: {
      url: string;
      headers: Record<string, string>;
      body: { aps: Record<string, unknown> };
    }[] = [];
    vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
      calls.push({
        url,
        headers: init.headers as Record<string, string>,
        body: JSON.parse(String(init.body)),
      });
      return new Response(reason ? JSON.stringify({ reason }) : null, {
        status,
      });
    });
    return calls;
  }

  test("an inert sender sends nothing and still clears expired activities", async () => {
    const t = newTest();
    const calls = stubApns();
    await seedStop(t);
    await t.mutation(api.liveActivities.start, station);
    await t.mutation(api.liveActivities.start, {
      ...station,
      pushToken: token(9),
      expiresAt: NOW + 1000,
    });
    vi.setSystemTime(NOW + 2000);
    await t.action(internal.liveActivities.push, {});
    expect(calls).toEqual([]);
    expect((await activities(t)).map((a) => a.pushToken)).toEqual([token(1)]);
  });

  test("signs, addresses and records a push, then holds the same content back", async () => {
    const t = newTest();
    const publicKey = await apnsEnv();
    const calls = stubApns();
    await seedStop(t);
    await t.mutation(api.liveActivities.start, station);

    await t.action(internal.liveActivities.push, {});
    expect(calls).toHaveLength(1);
    const [call] = calls;
    expect(call.url).toBe(
      `https://api.sandbox.push.apple.com/3/device/${token(1)}`,
    );
    expect(call.headers).toMatchObject({
      "apns-push-type": "liveactivity",
      "apns-topic": "com.mihaicrisan.busucluj.dev.push-type.liveactivity",
      "apns-priority": "5",
    });
    expect(call.body.aps).toMatchObject({
      event: "update",
      "content-state": { rows: [], updatedAt: S(NOW) },
    });

    const jwt = call.headers.authorization.replace("bearer ", "");
    const [header, claims, signature] = jwt.split(".");
    const decode = (part: string) =>
      Uint8Array.from(atob(part.replace(/-/g, "+").replace(/_/g, "/")), (c) =>
        c.charCodeAt(0),
      );
    expect(JSON.parse(new TextDecoder().decode(decode(claims)))).toEqual({
      iss: "QJLTVSB2G4",
      iat: S(NOW),
    });
    expect(
      await crypto.subtle.verify(
        { name: "ECDSA", hash: "SHA-256" },
        publicKey,
        decode(signature),
        new TextEncoder().encode(`${header}.${claims}`),
      ),
    ).toBe(true);
    const [row] = await activities(t);
    expect(row).toMatchObject({ lastSentAt: NOW });
    expect(row).not.toHaveProperty("leaseId");

    vi.setSystemTime(NOW + 60_000);
    await t.action(internal.liveActivities.push, {});
    expect(calls).toHaveLength(1);
    // before it goes stale, the same content is sent again
    vi.setSystemTime(NOW + 120_000);
    await t.action(internal.liveActivities.push, {});
    expect(calls).toHaveLength(2);
  });

  test("after the Busu+ gift only entitled activities get updates", async () => {
    const after = PLUS.giftEndsAt + 60_000;
    vi.setSystemTime(after);
    const t = newTest();
    await apnsEnv();
    const calls = stubApns();
    await seedStop(t);
    await t.run((ctx) =>
      ctx.db.insert("plusCustomers", {
        appUserId: "$RCAnonymousID:paid",
        kind: "lifetime",
        willRenew: false,
        billingIssue: false,
        source: "webhook",
        updatedAt: after,
      }),
    );
    const at = { ...station, expiresAt: after + 30 * 60_000 };
    await t.mutation(api.liveActivities.start, {
      ...at,
      appUserId: "$RCAnonymousID:paid",
    });
    // a build from before Busu+, and a phone that never bought it
    await t.mutation(api.liveActivities.start, { ...at, pushToken: token(2) });
    await t.mutation(api.liveActivities.start, {
      ...at,
      pushToken: token(3),
      appUserId: "$RCAnonymousID:free",
    });

    await t.action(internal.liveActivities.push, {});
    expect(calls.map((c) => c.url.split("/").pop())).toEqual([token(1)]);
    expect(await activities(t)).toHaveLength(3);

    // ends aren't Busu+: an expired activity still gets one
    vi.setSystemTime(after + 31 * 60_000);
    await t.action(internal.liveActivities.push, {});
    expect(
      calls.slice(1).map((c) => [c.url.split("/").pop(), c.body.aps.event]),
    ).toEqual(
      expect.arrayContaining([
        [token(1), "end"],
        [token(2), "end"],
        [token(3), "end"],
      ]),
    );
  });

  test("during the gift every activity gets updates, app user id or not", async () => {
    const t = newTest();
    await apnsEnv();
    const calls = stubApns();
    await seedStop(t);
    await t.mutation(api.liveActivities.start, station);
    await t.mutation(api.liveActivities.start, {
      ...station,
      pushToken: token(2),
      appUserId: "$RCAnonymousID:free",
    });
    await t.action(internal.liveActivities.push, {});
    expect(calls).toHaveLength(2);
  });

  test("every run presents the same provider token until it ages out", async () => {
    const t = newTest();
    await apnsEnv();
    const calls = stubApns(400, "BadDeviceToken");
    await t.action(internal.apns.check, {});
    vi.setSystemTime(NOW + 49 * 60_000);
    await t.action(internal.apns.check, {});
    vi.setSystemTime(NOW + 51 * 60_000);
    await t.action(internal.apns.check, {});
    const [first, second, third] = calls.map((c) => c.headers.authorization);
    expect(second).toBe(first);
    expect(third).not.toBe(first);
  });

  test("a refused provider token is signed again on the next run", async () => {
    const t = newTest();
    await apnsEnv();
    const calls = stubApns(403, "InvalidProviderToken");
    await t.action(internal.apns.check, {});
    vi.setSystemTime(NOW + 1000);
    await t.action(internal.apns.check, {});
    expect(calls[1].headers.authorization).not.toBe(
      calls[0].headers.authorization,
    );
  });

  test("forgets an activity whose token APNs no longer knows", async () => {
    const t = newTest();
    await apnsEnv();
    stubApns(410, "Unregistered");
    await seedStop(t);
    await t.mutation(api.liveActivities.start, station);
    await t.action(internal.liveActivities.push, {});
    expect(await activities(t)).toEqual([]);
  });

  test("retries an end that didn't get through, and gives up at the deadline", async () => {
    const t = newTest();
    await apnsEnv();
    await seedStop(t);
    await t.mutation(api.liveActivities.start, {
      ...station,
      expiresAt: NOW + 1000,
    });
    vi.setSystemTime(NOW + 2000);

    const busy = stubApns(429, "TooManyRequests");
    await t.action(internal.liveActivities.push, {});
    expect(busy.map((c) => c.body.aps.event)).toEqual(["end"]);
    expect(await activities(t)).toEqual([
      expect.objectContaining({ endingSince: NOW + 2000 }),
    ]);

    vi.setSystemTime(NOW + 22_000);
    const down = stubApns(503);
    await t.action(internal.liveActivities.push, {});
    expect(down.map((c) => c.body.aps.event)).toEqual(["end"]);
    expect(await activities(t)).toHaveLength(1);

    vi.setSystemTime(NOW + 42_000);
    const ok = stubApns();
    await t.action(internal.liveActivities.push, {});
    expect(ok.map((c) => c.body.aps.event)).toEqual(["end"]);
    expect(await activities(t)).toEqual([]);

    // never delivered: the token goes at the deadline anyway
    await t.mutation(api.liveActivities.start, {
      ...station,
      expiresAt: NOW + 60_000,
    });
    vi.setSystemTime(NOW + 61_000);
    stubApns(500);
    await t.action(internal.liveActivities.push, {});
    expect(await activities(t)).toHaveLength(1);
    vi.setSystemTime(NOW + 61_000 + 5 * 60_000);
    const late = stubApns(500);
    await t.action(internal.liveActivities.push, {});
    expect(late).toEqual([]);
    expect(await activities(t)).toEqual([]);
  });

  test("an end that failed is retried once, and a re-registered token outlives the old deadline", async () => {
    const t = newTest();
    await seedStop(t);
    const args = { ...station, expiresAt: NOW + 60 * 60_000 };
    const id = await t.mutation(api.liveActivities.start, args);
    const plan = {
      id: id as Id<"liveActivities">,
      pushToken: args.pushToken,
      event: "end" as const,
    };
    await t.mutation(internal.liveActivities.claim, {
      lease: "first",
      plans: [plan],
    });
    await t.mutation(internal.liveActivities.settle, {
      lease: "first",
      sentAt: NOW,
      outcomes: [{ ...plan, hash: "end", outcome: "failed" }],
    });
    vi.setSystemTime(NOW + 40_000);
    await t.mutation(internal.liveActivities.claim, {
      lease: "second",
      plans: [plan],
    });
    expect(
      await t.run((ctx) =>
        ctx.db.system.query("_scheduled_functions").collect(),
      ),
    ).toHaveLength(1);

    const replacement = await t.mutation(api.liveActivities.start, args);
    expect(replacement).not.toBe(id);
    vi.setSystemTime(NOW + 5 * 60_000);
    await t.mutation(internal.liveActivities.endOverdue, { id: plan.id });
    expect(
      await t.run((ctx) => ctx.db.get(replacement as Id<"liveActivities">)),
    ).not.toBeNull();
  });

  test("two runs at once send each push once", async () => {
    const t = newTest();
    await apnsEnv();
    await seedStop(t);
    await t.mutation(api.liveActivities.start, station);
    let release = () => {};
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });
    const calls: string[] = [];
    vi.stubGlobal("fetch", async (url: string) => {
      calls.push(url);
      await gate;
      return new Response(null, { status: 200 });
    });
    const first = t.action(internal.liveActivities.push, {});
    // the second run plans while the first one's send is in flight
    while (calls.length === 0) await new Promise((r) => setTimeout(r, 1));
    await t.action(internal.liveActivities.push, {});
    release();
    await first;
    expect(calls).toHaveLength(1);
    expect(await activities(t)).toEqual([
      expect.objectContaining({ lastSentAt: NOW }),
    ]);
  });

  test("a late answer for a replaced token leaves the new token alone", async () => {
    const t = newTest();
    await apnsEnv();
    await seedStop(t);
    const id = await t.mutation(api.liveActivities.start, station);
    let release = () => {};
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });
    const calls: string[] = [];
    vi.stubGlobal("fetch", async (url: string) => {
      calls.push(url);
      await gate;
      return new Response(JSON.stringify({ reason: "Unregistered" }), {
        status: 410,
      });
    });
    const first = t.action(internal.liveActivities.push, {});
    // the app rotates the token while the push to the old one is in flight
    while (calls.length === 0) await new Promise((r) => setTimeout(r, 1));
    await t.mutation(api.liveActivities.updateToken, {
      id,
      pushToken: token(2),
    });
    release();
    await first;
    const [row] = await activities(t);
    expect(row).toMatchObject({ pushToken: token(2) });
    expect(row).not.toHaveProperty("leaseId");
    expect(row).not.toHaveProperty("lastSentAt");

    const next = stubApns();
    await t.action(internal.liveActivities.push, {});
    expect(next.map((c) => c.url)).toEqual([
      `https://api.sandbox.push.apple.com/3/device/${token(2)}`,
    ]);
  });

  test("a lease nobody settled runs out", async () => {
    const t = newTest();
    await apnsEnv();
    const calls = stubApns();
    await seedStop(t);
    const id = await t.mutation(api.liveActivities.start, station);
    await t.run((ctx) =>
      ctx.db.patch(id as Id<"liveActivities">, {
        leaseId: "crashed",
        leaseUntil: NOW + 30_000,
      }),
    );
    await t.action(internal.liveActivities.push, {});
    expect(calls).toEqual([]);
    vi.setSystemTime(NOW + 30_000);
    await t.action(internal.liveActivities.push, {});
    expect(calls).toHaveLength(1);
  });

  test("plans many stops in batches, each activity once", async () => {
    const t = newTest();
    await apnsEnv();
    const calls = stubApns();
    for (let stop = 0; stop < 20; stop++) {
      await seedStop(t, 200 + stop);
      for (let k = 0; k < 2; k++) {
        await t.mutation(api.liveActivities.start, {
          ...station,
          stopId: 200 + stop,
          pushToken: token(stop * 2 + k),
        });
      }
    }
    await t.action(internal.liveActivities.push, {});
    expect(new Set(calls.map((c) => c.url)).size).toBe(40);
    expect(calls).toHaveLength(40);
  });
});

test("reads a .p8 key from env with escaped newlines", () => {
  expect(
    pemToDer(
      "-----BEGIN PRIVATE KEY-----\\nAAEC\\nAw==\\n-----END PRIVATE KEY-----",
    ),
  ).toEqual(new Uint8Array([0, 1, 2, 3]));
});

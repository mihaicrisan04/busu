/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { api, internal } from "./_generated/api";
import { pemToDer } from "./apns";
import { type BusView, decide, stationRows } from "./liveActivities";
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

const station = {
  platform: "ios" as const,
  pushToken: "aa11",
  kind: "station" as const,
  stopId: 103,
  stationName: "Piața Unirii",
  expiresAt: NOW + 30 * 60_000,
};

const activities = (t: TestConvex) =>
  t.run((ctx) => ctx.db.query("liveActivities").collect());

describe("registration", () => {
  test("start, rotate the token, end", async () => {
    const t = newTest();
    const id = await t.mutation(api.liveActivities.start, station);
    expect(await activities(t)).toEqual([expect.objectContaining(station)]);

    await t.mutation(api.liveActivities.updateToken, { id, pushToken: "bb22" });
    expect((await activities(t))[0].pushToken).toBe("bb22");

    await t.mutation(api.liveActivities.end, { id });
    expect(await activities(t)).toEqual([]);
    // ending twice, or an id from elsewhere, is a no-op
    await t.mutation(api.liveActivities.end, { id });
    await t.mutation(api.liveActivities.end, { id: "not-an-id" });
  });

  test("caps the duration at 8 hours and replaces a re-registered token", async () => {
    const t = newTest();
    await t.mutation(api.liveActivities.start, station);
    await t.mutation(api.liveActivities.start, {
      ...station,
      kind: "bus",
      vehicleId: "k123",
      routeShortName: "25",
      expiresAt: NOW + 24 * 60 * 60_000,
    });
    expect(await activities(t)).toEqual([
      expect.objectContaining({ kind: "bus", expiresAt: NOW + 8 * 3600_000 }),
    ]);
    await expect(
      t.mutation(api.liveActivities.start, { ...station, expiresAt: NOW - 1 }),
    ).rejects.toThrow("in the past");
  });
});

describe("stationRows", () => {
  test("one row per line, live first, only times still ahead, three soonest", () => {
    const live = (line: string, inMin: number) => ({
      routeShortName: line,
      routeType: 3,
      arrivesAt: NOW + inMin * 60_000,
    });
    const scheduled = (line: string, inMin: number) => ({
      routeShortName: line,
      routeType: 0,
      at: NOW + inMin * 60_000,
    });
    expect(
      stationRows(
        [live("25", 6), live("25", 2), live("35", -1), live("M43", 9)],
        [scheduled("25", 1), scheduled("35", 4), scheduled("101", 20)],
        NOW,
      ),
    ).toEqual([
      { line: "25", routeType: 3, arrivesAt: S(NOW + 120_000), live: true },
      { line: "35", routeType: 0, arrivesAt: S(NOW + 240_000), live: false },
      { line: "M43", routeType: 3, arrivesAt: S(NOW + 540_000), live: true },
    ]);
  });
});

describe("decide", () => {
  const row = { expiresAt: NOW + 30 * 60_000 };
  const rows = [
    { line: "25", routeType: 3, arrivesAt: S(NOW) + 300, live: true },
  ];
  const stationView = { kind: "station" as const, rows };
  const bus = (view: BusView) => ({ kind: "bus" as const, bus: view });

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
  });

  test("a station goes stale before its first live bus is due", () => {
    const soon = [
      { line: "35", routeType: 3, arrivesAt: S(NOW) + 50, live: false },
      { line: "25", routeType: 3, arrivesAt: S(NOW) + 90, live: true },
      { line: "M43", routeType: 3, arrivesAt: S(NOW) + 120, live: true },
    ];
    const push = decide(row, { kind: "station", rows: soon }, NOW);
    expect(push?.payload.aps["stale-date"]).toBe(S(NOW) + 60);
    // scheduled rows alone keep the usual three minutes
    const scheduledOnly = decide(
      row,
      { kind: "station", rows: [soon[0]] },
      NOW,
    );
    expect(scheduledOnly?.payload.aps["stale-date"]).toBe(S(NOW) + 180);
  });

  test("ends at expiry with a dismissal date, throttle or not", () => {
    const sent = { expiresAt: NOW, lastSentAt: NOW - 1000 };
    const end = decide(sent, stationView, NOW);
    expect(end?.event).toBe("end");
    expect(end?.payload.aps["dismissal-date"]).toBe(S(NOW) + 60);
  });

  test("follows a bus: urgent when close, stale before it's due", () => {
    const far = decide(
      row,
      bus({ status: "approaching", arrivesAt: NOW + 600_000, atStop: false }),
      NOW,
    );
    expect(far).toMatchObject({ event: "update", priority: 5 });
    expect(far?.payload.aps["content-state"]).toEqual({
      arrivesAt: S(NOW) + 600,
      atStation: false,
      updatedAt: S(NOW),
    });
    expect(far?.payload.aps["stale-date"]).toBe(S(NOW) + 180);

    const close = decide(
      row,
      bus({ status: "approaching", arrivesAt: NOW + 90_000, atStop: false }),
      NOW,
    );
    expect(close).toMatchObject({ priority: 10 });
    expect(close?.payload.aps["stale-date"]).toBe(S(NOW) + 60);
  });

  test("ends when the bus reaches or passes the stop, waits when it's lost", () => {
    const at = decide(
      row,
      bus({ status: "approaching", arrivesAt: NOW, atStop: true }),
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
    await t.mutation(api.liveActivities.start, station);
    await t.mutation(api.liveActivities.start, {
      ...station,
      pushToken: "old",
      expiresAt: NOW + 1000,
    });
    vi.setSystemTime(NOW + 2000);
    await t.action(internal.liveActivities.push, {});
    expect(calls).toEqual([]);
    expect((await activities(t)).map((a) => a.pushToken)).toEqual(["aa11"]);
  });

  test("signs, addresses and records a push, then holds the same content back", async () => {
    const t = newTest();
    const publicKey = await apnsEnv();
    const calls = stubApns();
    await t.mutation(api.liveActivities.start, station);

    await t.action(internal.liveActivities.push, {});
    expect(calls).toHaveLength(1);
    const [call] = calls;
    expect(call.url).toBe("https://api.sandbox.push.apple.com/3/device/aa11");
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
    expect((await activities(t))[0]).toMatchObject({ lastSentAt: NOW });

    vi.setSystemTime(NOW + 60_000);
    await t.action(internal.liveActivities.push, {});
    expect(calls).toHaveLength(1);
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
    await t.mutation(api.liveActivities.start, station);
    await t.action(internal.liveActivities.push, {});
    expect(await activities(t)).toEqual([]);
  });
});

test("reads a .p8 key from env with escaped newlines", () => {
  expect(
    pemToDer(
      "-----BEGIN PRIVATE KEY-----\\nAAEC\\nAw==\\n-----END PRIVATE KEY-----",
    ),
  ).toEqual(new Uint8Array([0, 1, 2, 3]));
});

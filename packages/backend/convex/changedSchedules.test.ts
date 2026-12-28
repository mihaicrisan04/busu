/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { api, internal } from "./_generated/api";
import type { Doc } from "./_generated/dataModel";
import { scheduleKey } from "./schedules";
import schema from "./schema";

// A phone that only ever applies `getChangedSchedules` must hold what the
// backend serves after every refresh, whatever the sync did in between.

const modules = import.meta.glob("./**/*.ts");
const newTest = () => convexTest(schema, modules);
type TestConvex = ReturnType<typeof newTest>;

const NOW = Date.UTC(2026, 11, 1, 5);
const LINES = ["1", "2", "3", "4", "5", "6", "M26"];
const DAYS = ["lv", "s", "d"];

beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(NOW);
});
afterEach(() => vi.useRealTimers());

const timetable = (routeShortName: string, serviceDay: string, at: string) => ({
  routeShortName,
  serviceDay,
  routeLongName: "A - B",
  serviceName: serviceDay,
  serviceStart: "01.12.2026",
  inStopName: "A",
  outStopName: "B",
  inDepartures: [at],
  outDepartures: ["06:00"],
});
type Timetable = ReturnType<typeof timetable>;
const everyLine = () =>
  LINES.flatMap((line) => DAYS.map((day) => timetable(line, day, "05:00")));

let run = 0;
async function sync(
  t: TestConvex,
  schedules: Timetable[],
  kept: string[] = [],
) {
  const runStartedAt = ++run;
  await t.mutation(internal.syncHealth.begin, {
    job: "sync-schedules",
    startedAt: runStartedAt,
  });
  return await t.mutation(internal.schedules.updateSchedules, {
    schedules,
    kept,
    runStartedAt,
  });
}

type Phone = Map<string, Doc<"schedules">>;

async function refresh(t: TestConvex, phone: Phone) {
  const have = [...phone].map(([key, { syncedAt }]) => ({
    syncedAt,
    keys: [key],
  }));
  const answer = await t.action(api.actions.getChangedSchedules, { have });
  for (const key of answer.removed) phone.delete(key);
  for (const row of answer.changed) phone.set(scheduleKey(row), row);
  return {
    changed: answer.changed.map(scheduleKey),
    removed: answer.removed,
  };
}

async function expectCurrent(t: TestConvex, phone: Phone) {
  const stored = await t.run(({ db }) => db.query("schedules").collect());
  expect([...phone.values()].sort(byId)).toEqual(stored.sort(byId));
}
const byId = (a: Doc<"schedules">, b: Doc<"schedules">) =>
  a._id.localeCompare(b._id);

test("a phone with no copy gets every timetable, then nothing", async () => {
  const t = newTest();
  await sync(t, everyLine());
  const phone: Phone = new Map();
  expect((await refresh(t, phone)).changed).toHaveLength(21);
  await expectCurrent(t, phone);
  // a scrape that finds the same timetables changes nothing
  vi.setSystemTime(NOW + 3_600_000);
  await sync(t, everyLine());
  expect(await refresh(t, phone)).toEqual({ changed: [], removed: [] });
});

test("changed, removed and re-published timetables all arrive", async () => {
  const t = newTest();
  const phone: Phone = new Map();
  await sync(t, everyLine());
  await refresh(t, phone);

  vi.setSystemTime(NOW + 1000);
  const without = everyLine().filter((s) => scheduleKey(s) !== "M26:d");
  without[0] = timetable("1", "lv", "05:10");
  await sync(t, without);
  const missed: Phone = new Map(phone);
  expect(await refresh(t, phone)).toEqual({
    changed: ["1:lv"],
    removed: ["M26:d"],
  });
  await expectCurrent(t, phone);

  // back with other times: also for a phone that never saw it go
  vi.setSystemTime(NOW + 2000);
  await sync(t, [...without, timetable("M26", "d", "09:00")]);
  expect((await refresh(t, phone)).changed).toEqual(["M26:d"]);
  await expectCurrent(t, phone);
  expect((await refresh(t, missed)).changed).toEqual(["1:lv", "M26:d"]);
  await expectCurrent(t, missed);
});

test("a change arrives with the clock stopped or set back", async () => {
  const t = newTest();
  const phone: Phone = new Map();
  await sync(t, everyLine());
  await refresh(t, phone);
  for (const [at, departure] of [
    [NOW, "05:10"],
    [NOW - 3_600_000, "05:20"],
  ] as const) {
    vi.setSystemTime(at);
    const rows = everyLine();
    rows[0] = timetable("1", "lv", departure);
    await sync(t, rows);
    expect((await refresh(t, phone)).changed).toEqual(["1:lv"]);
    await expectCurrent(t, phone);
  }
});

test("one line fetched newer than the rest hides no other change", async () => {
  const t = newTest();
  const phone: Phone = new Map();
  await sync(t, everyLine());
  await refresh(t, phone);
  vi.setSystemTime(NOW + 1000);
  const rows = everyLine();
  rows[0] = timetable("1", "lv", "05:10");
  rows[3] = timetable("2", "lv", "05:10");
  await sync(t, rows);
  // opening line 1's page saves its rows alone, as Android does
  for (const row of await t.action(api.actions.getRouteSchedule, {
    routeShortName: "1",
  }))
    phone.set(scheduleKey(row), row);
  expect((await refresh(t, phone)).changed).toEqual(["2:lv"]);
  await expectCurrent(t, phone);
});

test("a sync landing mid-refresh is picked up by the next one", async () => {
  const t = newTest();
  const phone: Phone = new Map();
  await sync(t, everyLine());
  await refresh(t, phone);
  // answered before the sync, applied after it
  const answer = await t.action(api.actions.getChangedSchedules, { have: [] });
  vi.setSystemTime(NOW + 1000);
  const rows = everyLine();
  rows[0] = timetable("1", "lv", "05:10");
  await sync(t, rows);
  for (const row of answer.changed) phone.set(scheduleKey(row), row);
  expect((await refresh(t, phone)).changed).toEqual(["1:lv"]);
  await expectCurrent(t, phone);
});

test("a timetable whose scrape failed or was held stays on the phone", async () => {
  const t = newTest();
  const phone: Phone = new Map();
  await sync(t, everyLine());
  await refresh(t, phone);
  vi.setSystemTime(NOW + 1000);
  await sync(
    t,
    everyLine().filter((s) => s.routeShortName !== "1"),
    DAYS.map((day) => `1:${day}`),
  );
  expect(await sync(t, everyLine().slice(0, 9))).toMatchObject({
    held: expect.any(String),
  });
  expect(await refresh(t, phone)).toEqual({ changed: [], removed: [] });
  await expectCurrent(t, phone);
});

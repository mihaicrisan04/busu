import { afterEach, describe, expect, test, vi } from "vitest";
import { collectsAlways } from "./activity";
import {
  addDays,
  cityTime,
  dayKind,
  inBusyHours,
  inServiceHours,
  orthodoxEaster,
  slotOf,
} from "./calendar";
import { matchDeparture } from "./tripRuns";

// a Cluj wall-clock time in November (UTC+2)
const cluj = (day: number, hour: number, minute = 0) =>
  Date.UTC(2026, 10, day, hour - 2, minute);

afterEach(() => vi.unstubAllEnvs());

describe("dayKind", () => {
  test("Mon–Thu are weekdays, Friday and the weekend stand apart", () => {
    expect(
      [
        "2026-11-02",
        "2026-11-05",
        "2026-11-06",
        "2026-11-07",
        "2026-11-08",
      ].map(dayKind),
    ).toEqual(["weekday", "weekday", "friday", "saturday", "sunday"]);
  });

  test("Orthodox Easter", () => {
    expect([2026, 2027, 2028].map(orthodoxEaster)).toEqual([
      "2026-04-12",
      "2027-05-02",
      "2028-04-16",
    ]);
  });

  test("Romanian public holidays, the Easter ones in any year", () => {
    const holidays = [
      ["2026-01-01", "2026-01-24", "2026-04-10", "2026-04-12", "2026-04-13"],
      ["2026-05-31", "2026-06-01", "2026-08-15", "2026-12-01", "2026-12-26"],
      ["2027-04-30", "2027-05-02", "2027-05-03", "2027-06-20", "2027-06-21"],
      ["2028-04-14", "2028-04-16", "2028-04-17", "2028-06-04", "2028-06-05"],
    ].flat();
    for (const date of holidays) expect(dayKind(date)).toBe("holiday");
    for (const date of ["2026-04-11", "2027-04-09", "2028-04-21"]) {
      expect(dayKind(date)).not.toBe("holiday");
    }
  });
});

describe("cityTime", () => {
  test("a time past midnight belongs to the service day before", () => {
    expect(cityTime(cluj(3, 0, 30))).toEqual({
      date: "2026-11-02",
      weekday: 1,
      seconds: 24.5 * 3600,
    });
    expect(cityTime(cluj(3, 3, 0))).toMatchObject({
      date: "2026-11-03",
      seconds: 3 * 3600,
    });
  });

  test("follows summer time", () => {
    // Saturday 2026-07-04 08:15 in Cluj is 05:15 UTC
    expect(cityTime(Date.UTC(2026, 6, 4, 5, 15))).toMatchObject({
      date: "2026-07-04",
      weekday: 6,
      seconds: 8.25 * 3600,
    });
  });

  test("half-hour slots of the service day", () => {
    expect(slotOf(cityTime(cluj(2, 8, 10)).seconds)).toBe(16);
    expect(slotOf(cityTime(cluj(3, 0, 10)).seconds)).toBe(48);
  });

  test("adds days across months", () => {
    expect(addDays("2026-11-01", -1)).toBe("2026-10-31");
  });
});

describe("service hours", () => {
  test("04:30 to 00:30 the night after", () => {
    expect(inServiceHours(cluj(2, 4, 29))).toBe(false);
    expect(inServiceHours(cluj(2, 4, 30))).toBe(true);
    expect(inServiceHours(cluj(3, 0, 29))).toBe(true);
    expect(inServiceHours(cluj(3, 0, 30))).toBe(false);
  });

  test("busy from 06:00 to 22:00", () => {
    expect(inBusyHours(cluj(2, 5, 59))).toBe(false);
    expect(inBusyHours(cluj(2, 6))).toBe(true);
    expect(inBusyHours(cluj(2, 22))).toBe(false);
  });

  test("only a deployment that collects always ignores clients", () => {
    expect(collectsAlways(cluj(2, 12))).toBe(false);
    vi.stubEnv("ETA_COLLECT_ALWAYS", "1");
    expect(collectsAlways(cluj(2, 12))).toBe(true);
    expect(collectsAlways(cluj(3, 2))).toBe(false);
  });
});

describe("matchDeparture", () => {
  const departures = ["07:00", "07:10", "07:30", "23:50", "00:20"];
  const at = (h: number, m: number) => h * 60 + m;

  test("the nearest departure within half the headway", () => {
    expect(matchDeparture(departures, at(7, 4))).toBe(at(7, 0));
    expect(matchDeparture(departures, at(7, 18))).toBe(at(7, 10));
    expect(matchDeparture(departures, at(7, 22))).toBe(at(7, 30));
    expect(matchDeparture(departures, at(24, 25))).toBe(at(24, 20));
  });

  test("nothing far off the timetable or without a headway", () => {
    expect(matchDeparture(departures, at(6, 56))).toBe(at(7, 0));
    expect(matchDeparture(departures, at(6, 50))).toBeUndefined();
    expect(matchDeparture(departures, at(12, 0))).toBeUndefined();
    expect(matchDeparture(departures, at(24, 40))).toBeUndefined();
    expect(matchDeparture(["07:00"], at(7, 0))).toBeUndefined();
  });
});

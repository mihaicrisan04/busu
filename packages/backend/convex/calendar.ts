import { type Infer, v } from "convex/values";
import { CITY } from "./city";
import type { ServiceDay } from "./ctp/lib";
import { serviceMinutes, serviceTime } from "./timetable";

// Mon–Thu share a kind; Friday traffic and public holidays differ enough to
// stand apart
export const dayKindValidator = v.union(
  v.literal("weekday"),
  v.literal("friday"),
  v.literal("saturday"),
  v.literal("sunday"),
  v.literal("holiday"),
);
export type DayKind = Infer<typeof dayKindValidator>;

// Orthodox Easter Sunday of `year` (Gregorian, 1900–2099): Meeus's Julian
// algorithm, then the 13 days the Julian calendar runs behind
export function orthodoxEaster(year: number) {
  const d = (19 * (year % 19) + 15) % 30;
  const e = (2 * (year % 4) + 4 * (year % 7) - d + 34) % 7;
  const month = Math.floor((d + e + 114) / 31);
  const day = ((d + e + 114) % 31) + 1;
  return addDays(
    `${year}-${String(month).padStart(2, "0")}-${String(day).padStart(2, "0")}`,
    13,
  );
}

const holidaysByYear = new Map<number, Set<string>>();

function holidays(year: number) {
  let dates = holidaysByYear.get(year);
  if (!dates) {
    const easter = orthodoxEaster(year);
    dates = new Set([
      ...CITY.holidays.fixed.map((date) => `${year}-${date}`),
      ...CITY.holidays.fromOrthodoxEaster.map((days) => addDays(easter, days)),
    ]);
    holidaysByYear.set(year, dates);
  }
  return dates;
}

export function dayKind(serviceDate: string): DayKind {
  if (holidays(Number(serviceDate.slice(0, 4))).has(serviceDate)) {
    return "holiday";
  }
  const weekday = new Date(`${serviceDate}T00:00:00Z`).getUTCDay();
  if (weekday === 0) return "sunday";
  if (weekday === 6) return "saturday";
  return weekday === 5 ? "friday" : "weekday";
}

// CTP runs the Sunday timetable on public holidays
export const TIMETABLE_DAY: Record<DayKind, ServiceDay> = {
  weekday: "lv",
  friday: "lv",
  saturday: "s",
  sunday: "d",
  holiday: "d",
};

export const cityTime = (at: number) => serviceTime(at, CITY.timeZone);

function within(at: number, { from, to }: { from: string; to: string }) {
  const minutes = cityTime(at).seconds / 60;
  return minutes >= serviceMinutes(from) && minutes < serviceMinutes(to);
}

export const inServiceHours = (at: number) => within(at, CITY.serviceHours);
// when the service hours `at` falls in began (DST shifts aside)
export const serviceHoursStart = (at: number) =>
  at -
  (cityTime(at).seconds - serviceMinutes(CITY.serviceHours.from) * 60) * 1000;
export const inBusyHours = (at: number) => within(at, CITY.busyHours);

// half-hours of the service day: 03:00 is slot 6, the night's 00:30 slot 49
export const slotOf = (seconds: number) => Math.floor(seconds / 1800);

export function addDays(date: string, days: number) {
  const day = new Date(`${date}T00:00:00Z`);
  day.setUTCDate(day.getUTCDate() + days);
  return day.toISOString().slice(0, 10);
}

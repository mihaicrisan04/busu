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

const HOLIDAYS = new Set(CITY.holidays);

export function dayKind(serviceDate: string): DayKind {
  if (HOLIDAYS.has(serviceDate)) return "holiday";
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

export function inServiceHours(at: number) {
  const minutes = cityTime(at).seconds / 60;
  const { from, to } = CITY.serviceHours;
  return minutes >= serviceMinutes(from) && minutes < serviceMinutes(to);
}

// half-hours of the service day: 03:00 is slot 6, the night's 00:30 slot 49
export const slotOf = (seconds: number) => Math.floor(seconds / 1800);

export function addDays(date: string, days: number) {
  const day = new Date(`${date}T00:00:00Z`);
  day.setUTCDate(day.getUTCDate() + days);
  return day.toISOString().slice(0, 10);
}

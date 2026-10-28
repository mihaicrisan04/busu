// Browser-side helpers for the /orar pages: the city's clock (a rider abroad
// or with a wrong phone timezone still sees Cluj's next departure) and the
// "recently viewed" lines kept in localStorage.

import { SERVICE_DAY_START_MINUTES, type ServiceDay } from "./service-day";

export type { ServiceDay };

const WEEKDAYS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];

// Service day + minutes into it, in the city's timezone. Before 03:00 we're
// still on the previous day's service (night runs), at 24:00+ minutes.
export function cityClock(timeZone: string): {
  day: ServiceDay;
  minutes: number;
} {
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone,
    weekday: "short",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  }).formatToParts(new Date());
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? "";
  let weekday = WEEKDAYS.indexOf(get("weekday"));
  let minutes = Number(get("hour")) * 60 + Number(get("minute"));
  if (minutes < SERVICE_DAY_START_MINUTES) {
    minutes += 24 * 60;
    weekday = (weekday + 6) % 7;
  }
  return { day: weekday === 0 ? "d" : weekday === 6 ? "s" : "lv", minutes };
}

export interface RecentLine {
  slug: string;
  shortName: string;
  mode: string;
}

const RECENT_KEY = "busu-orar-recent";
const RECENT_MAX = 6;

export function readRecent(): RecentLine[] {
  try {
    const value = JSON.parse(localStorage.getItem(RECENT_KEY) ?? "[]");
    return Array.isArray(value) ? value : [];
  } catch {
    return [];
  }
}

export function pushRecent(line: RecentLine) {
  if (!line.slug) return;
  const next = [
    line,
    ...readRecent().filter((l) => l.slug !== line.slug),
  ].slice(0, RECENT_MAX);
  try {
    localStorage.setItem(RECENT_KEY, JSON.stringify(next));
  } catch {}
}

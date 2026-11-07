import type { Doc } from "./_generated/dataModel";
import type { ServiceDay } from "./ctp/lib";

const DAY_MINUTES = 24 * 60;

// a service day runs past midnight: night runs at 00:05 belong after 23:30
const SERVICE_DAY_START_MINUTES = 3 * 60;
export const SERVICE_DAY_START_SECONDS = SERVICE_DAY_START_MINUTES * 60;
export const SERVICE_DAY_END_SECONDS =
  (SERVICE_DAY_START_MINUTES + DAY_MINUTES) * 60;

// "HH:MM" → minutes into the service day (after-midnight runs past 24:00)
export function serviceMinutes(time: string): number {
  const [h, m] = time.split(":").map(Number);
  const minutes = h * 60 + m;
  return minutes < SERVICE_DAY_START_MINUTES ? minutes + DAY_MINUTES : minutes;
}

const TIME_RE = /^([01]\d|2[0-3]):[0-5]\d$/;

// CTP's CSVs carry the odd repeat or out-of-order time; riders want them in service order
export const inServiceOrder = (times: string[]) =>
  [...new Set(times.filter((t) => TIME_RE.test(t)))].sort(
    (a, b) => serviceMinutes(a) - serviceMinutes(b),
  );

export function clockTime(serviceMinutes: number): string {
  const minutes = serviceMinutes % DAY_MINUTES;
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${pad(Math.floor(minutes / 60))}:${pad(minutes % 60)}`;
}

// The city's service day and the minutes into it at `now`. CTP runs the
// Sunday timetable on public holidays, but the CSVs don't encode them.
export type ServiceClock = { serviceDay: ServiceDay; minutes: number };

export function serviceClock(now: number, timeZone: string): ServiceClock {
  const { weekday, seconds } = serviceTime(now, timeZone);
  const serviceDay = weekday === 0 ? "d" : weekday === 6 ? "s" : "lv";
  return { serviceDay, minutes: Math.floor(seconds / 60) };
}

// The service day `at` falls in on a city's clock: its date ("YYYY-MM-DD"),
// weekday (0 is Sunday) and the seconds into it, past 24:00 the night after.
export type ServiceTime = { date: string; weekday: number; seconds: number };

const formats = new Map<string, Intl.DateTimeFormat>();

export function serviceTime(at: number, timeZone: string): ServiceTime {
  let format = formats.get(timeZone);
  if (!format) {
    format = new Intl.DateTimeFormat("en-US", {
      timeZone,
      year: "numeric",
      month: "numeric",
      day: "numeric",
      hour: "numeric",
      minute: "numeric",
      second: "numeric",
      hourCycle: "h23",
    });
    formats.set(timeZone, format);
  }
  const part = Object.fromEntries(
    format.formatToParts(at).map((p) => [p.type, Number(p.value)]),
  );
  let seconds = part.hour * 3600 + part.minute * 60 + part.second;
  const nightAfter = seconds < SERVICE_DAY_START_MINUTES * 60;
  if (nightAfter) seconds += DAY_MINUTES * 60;
  const day = new Date(
    Date.UTC(part.year, part.month - 1, part.day - (nightAfter ? 1 : 0)),
  );
  return {
    date: day.toISOString().slice(0, 10),
    weekday: day.getUTCDay(),
    seconds,
  };
}

const normalized = (name: string) =>
  name
    .normalize("NFD")
    .replace(/[̀-ͯ]/g, "")
    .replace(/[^a-z0-9]/gi, "")
    .toLowerCase();

// Departures from the terminal a trip starts at. CTP's in/out columns usually
// map to GTFS direction 0/1, but not on every line, so the trip's first stop
// decides when its name matches a terminal. `matched` says it did: only then
// are the departures known to be this stop's.
export function terminalDepartures(
  schedule: Doc<"schedules">,
  firstStopName: string,
  directionId: number,
): { departures: string[]; matched: boolean } {
  const first = normalized(firstStopName);
  const atIn = first === normalized(schedule.inStopName);
  const atOut = first === normalized(schedule.outStopName);
  const fromIn = atIn || (!atOut && directionId === 0);
  return {
    departures: fromIn ? schedule.inDepartures : schedule.outDepartures,
    matched: atIn || atOut,
  };
}

// Service minutes of the next pass at or after `nowMinutes`, given the travel
// time from the terminal.
export function nextPass(
  departures: string[],
  offsetMinutes: number,
  nowMinutes: number,
): number | undefined {
  return departures
    .map((time) => serviceMinutes(time) + offsetMinutes)
    .sort((a, b) => a - b)
    .find((pass) => pass >= nowMinutes);
}

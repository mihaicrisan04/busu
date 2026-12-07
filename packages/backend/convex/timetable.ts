import type { Doc } from "./_generated/dataModel";
import { CITY } from "./city";
import type { ServiceDay } from "./ctp/lib";

const DAY_MINUTES = 24 * 60;

function clockMinutes(time: string) {
  const [h, m] = time.split(":").map(Number);
  return h * 60 + m;
}

const SERVICE_DAY_START_MINUTES = clockMinutes(CITY.serviceDayStart);
export const SERVICE_DAY_START_SECONDS = SERVICE_DAY_START_MINUTES * 60;
export const SERVICE_DAY_END_SECONDS =
  (SERVICE_DAY_START_MINUTES + DAY_MINUTES) * 60;

// "HH:MM" → minutes into the service day (after-midnight runs past 24:00)
export function serviceMinutes(time: string): number {
  const minutes = clockMinutes(time);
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

const terminalKey = (name: string) =>
  name
    .normalize("NFD")
    .replace(/[̀-ͯ]/g, "")
    .replace(/^M(\s*-\s*|\s+)/i, "")
    .replace(/[^a-z0-9]/gi, "")
    .toLowerCase();

// Tranzy and CTP spell a terminal differently ("P-ța Gării Sud" and
// "P-ta Garii", "VIVO" and "VIVO! Cluj-Napoca"), so names match on their
// first letters.
export function sameTerminal(stopName: string, terminalName: string) {
  const [a, b] = [terminalKey(stopName), terminalKey(terminalName)];
  const n = Math.min(a.length, b.length, 8);
  return n > 0 && a.slice(0, n) === b.slice(0, n);
}

type Terminals = Pick<
  Doc<"schedules">,
  "inStopName" | "outStopName" | "inDepartures" | "outDepartures"
>;

export type TripStart = { directionId: number; name: string };

// which terminal a stop is, when it is plainly one of the two
function terminalSide(stopName: string, schedule: Terminals) {
  const atIn = sameTerminal(stopName, schedule.inStopName);
  const atOut = sameTerminal(stopName, schedule.outStopName);
  if (atIn === atOut) return undefined;
  return atIn ? "in" : "out";
}

// CTP lists a line's terminals in its own order, which can be the reverse of
// GTFS's directions. Swaps the columns when the line's trips start at the
// terminals the other way round, so `in` is always direction 0's terminal:
// the apps and every other reader rely on that.
export function orientToDirections<T extends Terminals>(
  schedule: T,
  tripStarts: TripStart[],
): T {
  let asListed = 0;
  let reversed = 0;
  for (const { directionId, name } of tripStarts) {
    const side = terminalSide(name, schedule);
    if (side === undefined) continue;
    if ((side === "in") === (directionId === 0)) asListed++;
    else reversed++;
  }
  if (reversed <= asListed) return schedule;
  return {
    ...schedule,
    inStopName: schedule.outStopName,
    outStopName: schedule.inStopName,
    inDepartures: schedule.outDepartures,
    outDepartures: schedule.inDepartures,
  };
}

// Departures from the terminal a trip starts at: its direction's column, or
// the other one when its first stop is plainly the other terminal. `matched`
// says the first stop is a terminal: only then are the departures known to be
// this stop's.
export function terminalDepartures(
  schedule: Terminals,
  firstStopName: string,
  directionId: number,
): { departures: string[]; matched: boolean } {
  const side = terminalSide(firstStopName, schedule);
  const fromIn = (side ?? (directionId === 0 ? "in" : "out")) === "in";
  return {
    departures: fromIn ? schedule.inDepartures : schedule.outDepartures,
    matched: side !== undefined,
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

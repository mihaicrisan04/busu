// CTP Cluj publishes per-line timetables as static CSVs at
//   https://ctpcj.ro/orare/csv/orar_{CODE}_{lv|s|d}.csv
// {CODE} is the line's short name (e.g. "31", "M21", "5N", "A1") and is
// case-sensitive; {lv|s|d} is the service day. Tranzy has no schedule data,
// so this is the only source for day-split departure timetables. Pure parsing
// helpers shared by the ingestion action and the standalone fetch script.

export const SERVICE_DAYS = ["lv", "s", "d"] as const;
export type ServiceDay = (typeof SERVICE_DAYS)[number];

const CSV_BASE = "https://ctpcj.ro/orare/csv";

export function scheduleCsvUrl(code: string, day: ServiceDay): string {
  return `${CSV_BASE}/orar_${code}_${day}.csv`;
}

export type ParsedSchedule = {
  routeLongName: string;
  serviceName: string; // "Luni-Vineri" | "Sambata" | "Duminica"
  serviceStart: string; // valid-from, "DD.MM.YYYY"
  inStopName: string; // terminal A
  outStopName: string; // terminal B
  inDepartures: string[]; // "HH:MM", departures from terminal A
  outDepartures: string[]; // "HH:MM", departures from terminal B
};

const HEADER_KEYS = new Set([
  "route_long_name",
  "service_name",
  "service_start",
  "in_stop_name",
  "out_stop_name",
]);

// the first H:MM in a cell; CTP marks runs with notes as "*07:20" or "07:20*"
const TIME_RE = /\d{1,2}:\d{2}/;

function departureTime(cell: string | undefined): string | null {
  const match = cell?.match(TIME_RE);
  return match ? match[0].padStart(5, "0") : null;
}

// some files CSV-quote header values ("Disp. Clabucet"), others don't
function unquote(value: string): string {
  return /^".*"$/.test(value)
    ? value.slice(1, -1).replaceAll('""', '"')
    : value;
}

// The CSV is `key,value` header lines (some files skip one) then one
// `timeA,timeB` row per departure. Columns are two INDEPENDENT per-terminal
// departure lists (paired by row only incidentally), so we collect each column
// separately. Headers split on the first comma (long names may contain
// commas). A file whose rows hold no times ("Nu circula") parses with empty
// departures; null means it isn't a timetable file at all.
export function parseScheduleCsv(csv: string): ParsedSchedule | null {
  const header: Record<string, string> = {};
  const inDepartures: string[] = [];
  const outDepartures: string[] = [];

  for (const line of csv.split(/\r?\n/).map((l) => l.trim())) {
    const comma = line.indexOf(",");
    const key = line.slice(0, comma).trim();
    if (comma !== -1 && HEADER_KEYS.has(key)) {
      header[key] = unquote(line.slice(comma + 1).trim());
      continue;
    }
    const [a, b] = line.split(",");
    const inTime = departureTime(a);
    const outTime = departureTime(b);
    if (inTime) inDepartures.push(inTime);
    if (outTime) outDepartures.push(outTime);
  }
  if (!("route_long_name" in header && "service_name" in header)) return null;

  // a missing terminal falls back to its half of "Terminal A - Terminal B"
  const [longIn = "", longOut = ""] = header.route_long_name.split(" - ");
  return {
    routeLongName: header.route_long_name,
    serviceName: header.service_name,
    serviceStart: header.service_start ?? "",
    inStopName: header.in_stop_name ?? longIn.trim(),
    outStopName: header.out_stop_name ?? longOut.trim(),
    inDepartures,
    outDepartures,
  };
}

export type ScheduleFetch =
  | { kind: "ok"; schedule: ParsedSchedule }
  | { kind: "noTimetable" }
  | { kind: "failed"; reason: string };

// covers headers and body: the signal also aborts res.text()
const FETCH_TIMEOUT_MS = 15_000;

// Fetch + parse one (line, day) CSV. A 404 or a file without times is CTP
// saying the line doesn't run that day (common for weekend files); anything
// else that isn't a parsable timetable is a failure the caller has to weigh.
export async function fetchSchedule(
  code: string,
  day: ServiceDay,
): Promise<ScheduleFetch> {
  try {
    const res = await fetch(scheduleCsvUrl(code, day), {
      signal: AbortSignal.timeout(FETCH_TIMEOUT_MS),
    });
    if (res.status === 404) return { kind: "noTimetable" };
    if (!res.ok) return { kind: "failed", reason: `HTTP ${res.status}` };
    const schedule = parseScheduleCsv(await res.text());
    if (!schedule) return { kind: "failed", reason: "unparsable CSV" };
    return schedule.inDepartures.length + schedule.outDepartures.length > 0
      ? { kind: "ok", schedule }
      : { kind: "noTimetable" };
  } catch (error) {
    return { kind: "failed", reason: String(error) };
  }
}

// Bounded-concurrency map — keeps the ~300 CSV fetches from hammering ctpcj.ro
// all at once. Preserves input order in the result.
export async function mapLimit<T, R>(
  items: T[],
  limit: number,
  fn: (item: T) => Promise<R>,
): Promise<R[]> {
  const out: R[] = new Array(items.length);
  let cursor = 0;
  async function worker() {
    while (cursor < items.length) {
      const i = cursor++;
      out[i] = await fn(items[i]);
    }
  }
  await Promise.all(
    Array.from({ length: Math.min(limit, items.length) }, worker),
  );
  return out;
}

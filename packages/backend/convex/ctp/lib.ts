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

const HEADER_KEYS = [
  "route_long_name",
  "service_name",
  "service_start",
  "in_stop_name",
  "out_stop_name",
] as const;

const TIME_RE = /^\d{1,2}:\d{2}/;

// some files CSV-quote header values ("Disp. Clabucet"), others don't
function unquote(value: string): string {
  return /^".*"$/.test(value)
    ? value.slice(1, -1).replaceAll('""', '"')
    : value;
}

// The CSV is 5 `key,value` header lines then one `timeA,timeB` row per
// departure. Columns are two INDEPENDENT per-terminal departure lists (paired
// by row only incidentally), so we collect each column separately. Splits on
// the first comma for headers (long names may contain commas) and ignores rows
// without a valid HH:MM time.
export function parseScheduleCsv(csv: string): ParsedSchedule | null {
  const lines = csv
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter((l) => l.length > 0);
  if (lines.length < HEADER_KEYS.length + 1) return null;

  const header: Record<string, string> = {};
  for (let i = 0; i < HEADER_KEYS.length; i++) {
    const comma = lines[i].indexOf(",");
    if (comma === -1) return null;
    header[lines[i].slice(0, comma).trim()] = unquote(
      lines[i].slice(comma + 1).trim(),
    );
  }
  if (!HEADER_KEYS.every((k) => k in header)) return null;

  const inDepartures: string[] = [];
  const outDepartures: string[] = [];
  for (let i = HEADER_KEYS.length; i < lines.length; i++) {
    const [a, b] = lines[i].split(",").map((c) => c.trim());
    if (a && TIME_RE.test(a)) inDepartures.push(a.slice(0, 5));
    if (b && TIME_RE.test(b)) outDepartures.push(b.slice(0, 5));
  }
  if (inDepartures.length === 0 && outDepartures.length === 0) return null;

  return {
    routeLongName: header.route_long_name,
    serviceName: header.service_name,
    serviceStart: header.service_start,
    inStopName: header.in_stop_name,
    outStopName: header.out_stop_name,
    inDepartures,
    outDepartures,
  };
}

export type ScheduleFetch =
  | { kind: "ok"; schedule: ParsedSchedule }
  | { kind: "notFound" }
  | { kind: "failed"; reason: string };

// covers headers and body: the signal also aborts res.text()
const FETCH_TIMEOUT_MS = 15_000;

// Fetch + parse one (line, day) CSV. A 404 means the line has no file for that
// service day (common for weekend files); anything else that isn't a parsable
// timetable is a failure the caller has to weigh.
export async function fetchSchedule(
  code: string,
  day: ServiceDay,
): Promise<ScheduleFetch> {
  try {
    const res = await fetch(scheduleCsvUrl(code, day), {
      signal: AbortSignal.timeout(FETCH_TIMEOUT_MS),
    });
    if (res.status === 404) return { kind: "notFound" };
    if (!res.ok) return { kind: "failed", reason: `HTTP ${res.status}` };
    const schedule = parseScheduleCsv(await res.text());
    return schedule
      ? { kind: "ok", schedule }
      : { kind: "failed", reason: "unparsable CSV" };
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

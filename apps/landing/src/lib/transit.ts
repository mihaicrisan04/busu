// Build-time data for the /orar pages: the same public Convex queries the apps
// read (routes, day timetables scraped from ctpcj.ro, stops per direction),
// shaped into one record per line. Only lines with a published timetable get a
// page. Pure helpers are exported for tests; `loadLines` is the only I/O.

import { SERVICE_DAYS, type ServiceDay, serviceMinutes } from "./service-day";

export {
  CITY_TIME_ZONE,
  SERVICE_DAYS,
  type ServiceDay,
  serviceMinutes,
} from "./service-day";

export type Mode = "tram" | "trolleybus" | "bus";
export type Shade = "deep" | "mid" | "soft";
export type LineGroup = Mode | "metropolitan" | "night";
export const LINE_GROUPS: LineGroup[] = [
  "tram",
  "trolleybus",
  "bus",
  "metropolitan",
  "night",
];

export interface Stop {
  id: number;
  name: string;
  lat: number;
  lon: number;
}

export type LatLon = [number, number];

// what one direction's GTFS trip contributes: its stops and drawn route, and
// the id live vehicles on it report
export interface Trip {
  tripId?: string;
  stops: Stop[];
  shape: LatLon[];
}

export interface Direction extends Trip {
  id: 0 | 1;
  from: string;
  to: string;
  departures: Partial<Record<ServiceDay, string[]>>;
}

export interface Line {
  routeId: number;
  slug: string;
  shortName: string;
  longName: string;
  mode: Mode;
  shade: Shade;
  group: LineGroup;
  validFrom: string; // "DD.MM.YYYY", newest across the line's day files
  officialUrl: string;
  directions: Direction[];
}

const TIME_RE = /^([01]\d|2[0-3]):[0-5]\d$/;

// CTP's CSVs carry the odd typo (line 25 lists 18:58 between 19:50 and 20:06);
// sort into service-day order and report each inversion instead of guessing.
export function normalizeDepartures(raw: string[]): {
  departures: string[];
  inversions: string[];
} {
  const times = raw.filter((t) => TIME_RE.test(t));
  const inversions: string[] = [];
  for (let i = 1; i < times.length; i++) {
    if (serviceMinutes(times[i]) < serviceMinutes(times[i - 1])) {
      inversions.push(`${times[i - 1]} → ${times[i]}`);
    }
  }
  const departures = [...new Set(times)].sort(
    (a, b) => serviceMinutes(a) - serviceMinutes(b),
  );
  return { departures, inversions };
}

export function lineSlug(shortName: string): string {
  return shortName.trim().toLowerCase();
}

export function foldText(text: string): string {
  return text
    .normalize("NFD")
    .replace(/\p{Diacritic}/gu, "")
    .toLowerCase();
}

// Tranzy and CTP mark metropolitan stops "M-Floresti Cetate Pl."; the prefix
// means nothing to riders
export const cleanStopName = (name: string) =>
  name.replace(/^M-/, "").replaceAll("_", " ").trim();

// The line's two ends as riders see them on CTP's page: where each column of
// departures leaves from. A trip's last stop can stop short of the other
// terminal, so the second end comes from the return direction when there is one.
export function lineTerminals(
  line: Pick<Line, "directions">,
): [string, string] {
  const [first, second] = line.directions;
  return [first.from, second?.from ?? first.to];
}

// CSV terminals are ASCII and abbreviated ("P-ta 1 Mai" vs "P-ța 1 Mai"), so
// compare folded alphanumerics by prefix
export function sameTerminal(a: string, b: string): boolean {
  const key = (s: string) =>
    foldText(cleanStopName(s)).replace(/[^a-z0-9]/g, "");
  const [x, y] = [key(a), key(b)];
  const n = Math.min(x.length, y.length, 8);
  return n > 0 && x.slice(0, n) === y.slice(0, n);
}

// GTFS route_type: 0 tram, 11 trolleybus, everything else rides as a bus
export function lineMode(routeType: number): Mode {
  if (routeType === 0) return "tram";
  if (routeType === 11) return "trolleybus";
  return "bus";
}

// CTP's own split: night lines end in N (25N, M26N), metropolitan ones start with M
const isNightLine = (shortName: string) => /\dN$/i.test(shortName);

export function lineGroup(shortName: string, mode: Mode): LineGroup {
  if (isNightLine(shortName)) return "night";
  if (/^M\d/i.test(shortName)) return "metropolitan";
  return mode;
}

// night lines wear the deepest shade whatever they run on, trams a step
// lighter, buses and trolleybuses share the softest (twin of the apps' TransitShade)
export function lineShade(shortName: string, mode: Mode): Shade {
  if (isNightLine(shortName)) return "deep";
  return mode === "tram" ? "mid" : "soft";
}

// days the line runs at all, in tab order
export function lineDays(line: Pick<Line, "directions">): ServiceDay[] {
  return SERVICE_DAYS.filter((day) =>
    line.directions.some((d) => d.departures[day]),
  );
}

const newestDate = (dates: string[]) =>
  dates.reduce((best, d) => {
    const key = (s: string) => s.split(".").reverse().join("");
    return key(d) > key(best) ? d : best;
  });

// --- I/O --------------------------------------------------------------------

const CTP_ORAR = "https://ctpcj.ro/index.php/ro/orare-linii";
const CTP_INDEX_PAGES = [
  "linii-urbane",
  "linii-metropolitane",
  "transport-noapte",
];

interface ConvexRoute {
  routeId: number;
  routeShortName: string;
  routeLongName: string;
  routeType: number;
}

interface ConvexSchedule {
  routeShortName: string;
  serviceDay: ServiceDay;
  routeLongName: string;
  serviceStart: string;
  inStopName: string;
  outStopName: string;
  inDepartures: string[];
  outDepartures: string[];
}

interface ConvexBundle {
  trips: { tripId: string; directionId: number }[];
  shapes: {
    tripId: string;
    points: { shapePtLat: number; shapePtLon: number }[];
  }[];
  stops: {
    stopId: number;
    stopName: string;
    stopLat: number;
    stopLon: number;
  }[];
}

async function query<T>(
  convexUrl: string,
  path: string,
  args: Record<string, unknown> = {},
): Promise<T> {
  const res = await fetch(`${convexUrl}/api/query`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ path, args, format: "json" }),
  });
  const data = await res.json();
  if (data.status !== "success")
    throw new Error(`${path}: ${data.errorMessage ?? res.status}`);
  return data.value as T;
}

async function mapLimit<T, R>(
  items: T[],
  limit: number,
  fn: (item: T) => Promise<R>,
): Promise<R[]> {
  const out: R[] = new Array(items.length);
  let cursor = 0;
  const worker = async () => {
    while (cursor < items.length) {
      const i = cursor++;
      out[i] = await fn(items[i]);
    }
  };
  await Promise.all(
    Array.from({ length: Math.min(limit, items.length) }, worker),
  );
  return out;
}

// ctpcj.ro line URLs are irregular (linia1, linia-25, linia-49-2), so read them
// off its index pages; a line we can't place falls back to its group's index.
async function officialLineUrls(): Promise<Map<string, string>> {
  const urls = new Map<string, string>();
  for (const page of CTP_INDEX_PAGES) {
    try {
      const html = await (await fetch(`${CTP_ORAR}/${page}`)).text();
      for (const [, path, code] of html.matchAll(
        /href="(?:https:\/\/ctpcj\.ro)?(\/index\.php\/ro\/orare-linii\/[a-z-]+\/linia-?([a-z0-9]+))"/gi,
      )) {
        urls.set(code.toLowerCase(), `https://ctpcj.ro${path}`);
      }
    } catch (error) {
      console.warn(`[orar] ctpcj.ro index ${page} unreachable: ${error}`);
    }
  }
  return urls;
}

const groupIndexUrl = (group: LineGroup) =>
  `${CTP_ORAR}/${group === "metropolitan" ? "linii-metropolitane" : group === "night" ? "transport-noapte" : "linii-urbane"}`;

function stopsFor(bundle: ConvexBundle | null): Stop[] {
  return (bundle?.stops ?? []).map((s) => ({
    id: s.stopId,
    name: cleanStopName(s.stopName),
    lat: s.stopLat,
    lon: s.stopLon,
  }));
}

// fewer lines than this means the backend answered but the data is broken;
// failing the build keeps the last good deploy live
const MIN_LINES = 60;

async function fetchLines(convexUrl: string): Promise<Line[]> {
  const [routes, officialUrls, ...days] = await Promise.all([
    query<ConvexRoute[]>(convexUrl, "queries:routes"),
    officialLineUrls(),
    ...SERVICE_DAYS.map((serviceDay) =>
      query<ConvexSchedule[]>(convexUrl, "queries:daySchedules", {
        serviceDay,
      }),
    ),
  ]);

  const schedulesByLine = new Map<string, ConvexSchedule[]>();
  for (const row of days.flat()) {
    const list = schedulesByLine.get(row.routeShortName) ?? [];
    list.push(row);
    schedulesByLine.set(row.routeShortName, list);
  }

  const published = routes.filter((r) => schedulesByLine.has(r.routeShortName));
  const lines = await mapLimit(published, 4, async (route): Promise<Line> => {
    const schedules = schedulesByLine.get(route.routeShortName) ?? [];
    const base = await query<
      (ConvexBundle & { activeTrip: { tripId: string } | null }) | null
    >(convexUrl, "queries:routeBundle", {
      routeId: route.routeId,
      includeShapes: true,
    });
    const otherTrip = base?.trips.find(
      (t) => t.tripId !== base.activeTrip?.tripId,
    );
    const other = otherTrip
      ? await query<ConvexBundle | null>(convexUrl, "queries:routeBundle", {
          routeId: route.routeId,
          tripId: otherTrip.tripId,
          includeShapes: false,
        })
      : null;
    const shapeOf = (tripId: string | undefined): LatLon[] =>
      (base?.shapes.find((sh) => sh.tripId === tripId)?.points ?? []).map(
        (p) => [p.shapePtLat, p.shapePtLon],
      );
    const activeTrip = base?.trips.find(
      (t) => t.tripId === base.activeTrip?.tripId,
    );
    const activeDirection = activeTrip?.directionId ?? 0;
    const trips = new Map<number, Trip>([
      [
        activeDirection,
        {
          tripId: activeTrip?.tripId,
          stops: stopsFor(base),
          shape: shapeOf(activeTrip?.tripId),
        },
      ],
      [
        otherTrip?.directionId ?? 1 - activeDirection,
        {
          tripId: otherTrip?.tripId,
          stops: stopsFor(other),
          shape: shapeOf(otherTrip?.tripId),
        },
      ],
    ]);
    const mode = lineMode(route.routeType);
    const group = lineGroup(route.routeShortName, mode);
    const slug = lineSlug(route.routeShortName);
    return {
      routeId: route.routeId,
      slug,
      shortName: route.routeShortName,
      longName: schedules[0]?.routeLongName || route.routeLongName,
      mode,
      shade: lineShade(route.routeShortName, mode),
      group,
      validFrom: newestDate(schedules.map((s) => s.serviceStart)),
      officialUrl: officialUrls.get(slug) ?? groupIndexUrl(group),
      directions: buildDirections(route.routeShortName, schedules, trips),
    };
  });

  // Tranzy lists a stray second "12": both would claim /orar/12/, keep the real one
  const stopCount = (line: Line) =>
    line.directions.reduce((n, d) => n + d.stops.length, 0);
  const bySlug = new Map<string, Line>();
  for (const line of lines) {
    const kept = bySlug.get(line.slug);
    if (!kept || stopCount(line) > stopCount(kept)) bySlug.set(line.slug, line);
  }
  const unique = [...bySlug.values()];

  if (unique.length < MIN_LINES) {
    throw new Error(
      `[orar] only ${unique.length} lines with timetables (expected ${MIN_LINES}+); refusing to build`,
    );
  }
  return unique;
}

// Direction 0 leaves from the CSV's in-terminal (same rule as the iOS
// RouteScheduleSummary); terminal names come from the stops (with diacritics),
// the CSV's ASCII names only when a direction has no stops.
export function buildDirections(
  shortName: string,
  schedules: Pick<
    ConvexSchedule,
    | "serviceDay"
    | "inStopName"
    | "outStopName"
    | "inDepartures"
    | "outDepartures"
  >[],
  trips: Map<number, Trip>,
): Direction[] {
  const csv = schedules[0];
  const firstStop = trips.get(0)?.stops[0]?.name;
  if (
    firstStop &&
    sameTerminal(firstStop, csv.outStopName) &&
    !sameTerminal(firstStop, csv.inStopName)
  ) {
    const [zero, one] = [trips.get(0), trips.get(1)];
    trips = new Map();
    if (one) trips.set(0, one);
    if (zero) trips.set(1, zero);
  }
  const directions: Direction[] = [];
  for (const id of [0, 1] as const) {
    const departures: Direction["departures"] = {};
    for (const row of schedules) {
      const raw = id === 0 ? row.inDepartures : row.outDepartures;
      const { departures: times, inversions } = normalizeDepartures(raw);
      if (inversions.length > 0) {
        console.warn(
          `[orar] ${shortName} ${row.serviceDay} dir ${id}: out-of-order source times ${inversions.join(", ")}`,
        );
      }
      if (times.length > 0) departures[row.serviceDay] = times;
    }
    if (Object.keys(departures).length === 0) continue;
    const { tripId, stops, shape } = trips.get(id) ?? { stops: [], shape: [] };
    directions.push({
      id,
      from:
        stops[0]?.name ??
        cleanStopName(id === 0 ? csv.inStopName : csv.outStopName),
      to:
        stops.at(-1)?.name ??
        cleanStopName(id === 0 ? csv.outStopName : csv.inStopName),
      tripId,
      stops,
      shape,
      departures,
    });
  }
  return directions;
}

let cache: Promise<Line[]> | undefined;

export function loadLines(): Promise<Line[]> {
  const convexUrl = import.meta.env.PUBLIC_CONVEX_URL as string | undefined;
  if (!convexUrl) throw new Error("[orar] PUBLIC_CONVEX_URL is not set");
  cache ??= fetchLines(convexUrl).then((lines) =>
    lines.sort((a, b) =>
      a.shortName.localeCompare(b.shortName, "ro", { numeric: true }),
    ),
  );
  return cache;
}

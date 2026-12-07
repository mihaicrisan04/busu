// The MCP tools: read-only questions about Cluj transit, answered from the
// public queries the apps use. Each tool gets a `Reader` instead of a Convex
// ctx so the answers can be tested against fixture data.

import type { FunctionReturnType } from "convex/server";
import type { api } from "../_generated/api";
import { CITY, timetableUrl } from "../city";
import { SERVICE_DAYS, type ServiceDay } from "../ctp/lib";
import { haversineKm } from "../etaModel";
import {
  clockTime,
  inServiceOrder,
  serviceClock,
  serviceMinutes,
} from "../timetable";
import { cleanStopName, fold, lineKey, matchStops } from "./search";

type Queries = typeof api.queries;
type Route = FunctionReturnType<Queries["routes"]>[number];
type Stop = FunctionReturnType<Queries["allStops"]>[number];

export interface Reader {
  routes(): Promise<Route[]>;
  stops(): Promise<Stop[]>;
  schedules(
    routeShortName: string,
  ): Promise<FunctionReturnType<Queries["routeSchedule"]>>;
  stopRoutes(
    stopIds: number[],
  ): Promise<FunctionReturnType<Queries["stopRoutes"]>>;
  stopArrivals(
    stopId: number,
  ): Promise<FunctionReturnType<Queries["stopArrivals"]>>;
  liveVehicles(): Promise<FunctionReturnType<Queries["liveVehicles"]>>;
  // wakes the realtime sync, which only runs while someone is looking; true
  // while positions are still stale, so an empty answer means "wait"
  wakeRealtime(): Promise<boolean>;
  now(): number;
}

type Args = Record<string, unknown>;
type Result = Record<string, unknown>;

export interface Tool {
  name: string;
  title: string;
  description: string;
  inputSchema: {
    type: "object";
    properties: Record<string, unknown>;
    required?: string[];
    additionalProperties: false;
  };
  run(args: Args, read: Reader): Promise<Result>;
}

export class ToolInputError extends Error {}

const MAX_RESULTS = 10;
// a big square has a stop per side and direction (Mihai Viteazu has six)
const PLATFORMS = 6;
const UPCOMING = 5;
const MODES: Record<number, string> = { 0: "tram", 11: "trolleybus" };
const DAY_NAMES: Record<ServiceDay, string> = {
  lv: "Monday to Friday",
  s: "Saturday",
  d: "Sunday",
};
const DAY_ARGS: Record<string, ServiceDay> = {
  weekday: "lv",
  saturday: "s",
  sunday: "d",
};

const modeOf = (routeType: number) => MODES[routeType] ?? "bus";

// the realtime sync sleeps while nobody looks; the first live call wakes it
function liveSummary(
  count: number,
  waking: boolean,
  none: string,
  some: string,
) {
  if (count > 0) return some;
  return waking
    ? "Live tracking was idle and is starting now; ask again in about 30 seconds."
    : none;
}

function optionalText(args: Args, key: string): string | null {
  const value = args[key];
  return typeof value === "string" && value.trim()
    ? value.trim().slice(0, 100)
    : null;
}

function text(args: Args, key: string): string {
  const value = optionalText(args, key);
  if (value === null) {
    throw new ToolInputError(`"${key}" must be a non-empty string`);
  }
  return value;
}

function lineDto(route: Route) {
  return {
    line: route.routeShortName,
    mode: modeOf(route.routeType),
    name: route.routeLongName,
    timetableUrl: timetableUrl(route.routeShortName),
  };
}

async function findRoute(read: Reader, line: string): Promise<Route> {
  const key = lineKey(line);
  const route = (await read.routes()).find(
    (r) => lineKey(r.routeShortName) === key,
  );
  if (!route) {
    throw new ToolInputError(
      `No line "${line}" in ${CITY.name}. Use find_line to search by number, terminal or stop.`,
    );
  }
  return route;
}

async function stopsWithLines(read: Reader, stops: Stop[]) {
  const served = await read.stopRoutes(stops.map((s) => s.stopId));
  const linesById = new Map(served.map((s) => [s.stopId, s.routes]));
  return stops.map((stop) => ({
    stopId: stop.stopId,
    name: cleanStopName(stop.stopName),
    latitude: stop.stopLat,
    longitude: stop.stopLon,
    lines: (linesById.get(stop.stopId) ?? []).map((r) => r.routeShortName),
  }));
}

const findLine: Tool = {
  name: "find_line",
  title: "Find a line",
  description: `Find public transport lines (bus, tram, trolleybus) in ${CITY.name}, Romania, by line number (e.g. "24", "M26"), terminal or stop name (e.g. "Piața Mihai Viteazu", "Iulius Mall"). Returns each line's mode, name and timetable page.`,
  inputSchema: {
    type: "object",
    properties: {
      query: {
        type: "string",
        description:
          "Line number, terminal or stop name. Diacritics are optional.",
      },
    },
    required: ["query"],
    additionalProperties: false,
  },
  async run(args, read) {
    const query = text(args, "query");
    const q = fold(query);
    const routes = await read.routes();
    const byNumber = routes.filter(
      (r) => lineKey(r.routeShortName) === lineKey(query),
    );
    const byName = routes.filter(
      (r) => !byNumber.includes(r) && fold(r.routeLongName).includes(q),
    );
    const viaStops = matchStops(await read.stops(), query).slice(0, 4);
    const served = new Set(
      (await read.stopRoutes(viaStops.map((s) => s.stopId))).flatMap((s) =>
        s.routes.map((r) => r.routeShortName),
      ),
    );
    const byStop = routes.filter(
      (r) =>
        !byNumber.includes(r) &&
        !byName.includes(r) &&
        served.has(r.routeShortName),
    );
    const lines = [...byNumber, ...byName, ...byStop]
      .slice(0, MAX_RESULTS)
      .map(lineDto);
    return {
      summary:
        lines.length === 0
          ? `No ${CITY.name} line matches "${query}".`
          : `${lines.length} line(s) match "${query}": ${lines.map((l) => l.line).join(", ")}.`,
      lines,
    };
  },
};

const findStop: Tool = {
  name: "find_stop",
  title: "Find a stop",
  description: `Find public transport stops in ${CITY.name} by name. Returns stop ids (needed by stop_arrivals), coordinates and the lines serving each stop. A name often has two stops, one per direction.`,
  inputSchema: {
    type: "object",
    properties: {
      query: {
        type: "string",
        description:
          'Stop name or part of it, e.g. "Mihai Viteazu". Diacritics are optional.',
      },
    },
    required: ["query"],
    additionalProperties: false,
  },
  async run(args, read) {
    const query = text(args, "query");
    const stops = await stopsWithLines(
      read,
      matchStops(await read.stops(), query).slice(0, MAX_RESULTS),
    );
    return {
      summary:
        stops.length === 0
          ? `No stop in ${CITY.name} matches "${query}".`
          : `${stops.length} stop(s) match "${query}".`,
      stops,
    };
  },
};

const stopArrivals: Tool = {
  name: "stop_arrivals",
  title: "Live arrivals at a stop",
  description: `Live arrivals at a ${CITY.name} stop: which buses, trams and trolleybuses are on their way and roughly how many minutes away, estimated from their live GPS positions. Give a stop name, or a stop_id from find_stop to pick one direction.`,
  inputSchema: {
    type: "object",
    properties: {
      stop: {
        type: "string",
        description: 'Stop name, e.g. "Piața Mihai Viteazu".',
      },
      stop_id: {
        type: "integer",
        description: "Exact stop id from find_stop.",
      },
      line: { type: "string", description: 'Only this line, e.g. "24".' },
    },
    additionalProperties: false,
  },
  async run(args, read) {
    const all = await read.stops();
    let stops: Stop[];
    if (typeof args.stop_id === "number") {
      stops = all.filter((s) => s.stopId === args.stop_id);
    } else {
      stops = matchStops(all, text(args, "stop")).slice(0, PLATFORMS);
    }
    if (stops.length === 0) {
      throw new ToolInputError(
        `No such stop in ${CITY.name}. Use find_stop to search.`,
      );
    }
    const line = optionalText(args, "line");
    const waking = await read.wakeRealtime();
    const platforms = await Promise.all(
      (await stopsWithLines(read, stops)).map(async (stop) => ({
        ...stop,
        arrivals: (await read.stopArrivals(stop.stopId))
          .filter((a) => !line || lineKey(a.routeShortName) === lineKey(line))
          .slice(0, MAX_RESULTS)
          .map((a) => ({
            line: a.routeShortName,
            towards: a.headsign,
            minutes: a.etaMinutes,
            stopsAway: a.stopsAway,
            positionSecondsAgo: Math.max(
              0,
              Math.round((read.now() - a.positionAt) / 1000),
            ),
          })),
      })),
    );
    const count = platforms.reduce((n, p) => n + p.arrivals.length, 0);
    const where = [...new Set(platforms.map((p) => p.name))].join(", ");
    return {
      summary: liveSummary(
        count,
        waking,
        `No vehicle${line ? ` on line ${line}` : ""} is approaching ${where} right now. Check the lines' timetables.`,
        `${count} vehicle(s) approaching ${where}.`,
      ),
      note: "Minutes are estimates from each vehicle's live GPS position (positionSecondsAgo says how old it is) and its route, not official predictions.",
      stops: platforms,
    };
  },
};

const lineTimetable: Tool = {
  name: "line_timetable",
  title: "Line timetable",
  description: `Official CTP timetable of a ${CITY.name} line: departure times from each terminal for a service day, plus the next departures if the day is today. Times are terminal departures, not times at intermediate stops.`,
  inputSchema: {
    type: "object",
    properties: {
      line: { type: "string", description: 'Line number, e.g. "24" or "M26".' },
      day: {
        type: "string",
        enum: ["today", "weekday", "saturday", "sunday"],
        description: `Service day. Defaults to today in ${CITY.shortName}.`,
      },
    },
    required: ["line"],
    additionalProperties: false,
  },
  async run(args, read) {
    const route = await findRoute(read, text(args, "line"));
    const clock = serviceClock(read.now(), CITY.timeZone);
    const day = DAY_ARGS[String(args.day)] ?? clock.serviceDay;
    const rows = await read.schedules(route.routeShortName);
    const row = rows.find((r) => r.serviceDay === day);
    const today = day === clock.serviceDay;
    const directions = row
      ? [
          {
            from: row.inStopName,
            to: row.outStopName,
            departures: row.inDepartures,
          },
          {
            from: row.outStopName,
            to: row.inStopName,
            departures: row.outDepartures,
          },
        ]
          .map((d) => ({ ...d, departures: inServiceOrder(d.departures) }))
          .filter((d) => d.departures.length > 0)
          .map((d) => ({
            from: cleanStopName(d.from),
            to: cleanStopName(d.to),
            departures: d.departures,
            ...(today && {
              next: d.departures
                .filter((t) => serviceMinutes(t) >= clock.minutes)
                .slice(0, UPCOMING),
            }),
          }))
      : [];
    const runsOn = SERVICE_DAYS.filter((d) =>
      rows.some((r) => r.serviceDay === d),
    );
    return {
      summary:
        directions.length === 0
          ? `Line ${route.routeShortName} has no timetable for ${DAY_NAMES[day]}${runsOn.length ? `; it runs ${runsOn.map((d) => DAY_NAMES[d]).join(", ")}` : ""}.`
          : `Line ${route.routeShortName}, ${DAY_NAMES[day]}${today ? ` (today, now ${clockTime(clock.minutes)} in ${CITY.shortName})` : ""}.`,
      ...lineDto(route),
      day: DAY_NAMES[day],
      validFrom: row?.serviceStart,
      directions,
    };
  },
};

const lineVehicles: Tool = {
  name: "line_vehicles",
  title: "Where a line's vehicles are",
  description: `Where the vehicles of a ${CITY.name} line are right now, from live GPS: nearest stop, coordinates and how old each position is.`,
  inputSchema: {
    type: "object",
    properties: {
      line: { type: "string", description: 'Line number, e.g. "24".' },
    },
    required: ["line"],
    additionalProperties: false,
  },
  async run(args, read) {
    const route = await findRoute(read, text(args, "line"));
    const waking = await read.wakeRealtime();
    const [vehicles, stops] = await Promise.all([
      read.liveVehicles(),
      read.stops(),
    ]);
    const now = read.now();
    const nearest = (lat: number, lon: number) =>
      cleanStopName(
        stops.reduce(
          (best, s) => {
            const km = haversineKm(lat, lon, s.stopLat, s.stopLon);
            return km < best.km ? { km, name: s.stopName } : best;
          },
          { km: Infinity, name: "" },
        ).name,
      );
    const onLine = vehicles
      .filter((v) => v.routeId === route.routeId)
      .slice(0, 30)
      .map((v) => ({
        vehicle: v.label,
        nearStop: nearest(v.latitude, v.longitude),
        latitude: v.latitude,
        longitude: v.longitude,
        secondsAgo: v.timestamp
          ? Math.max(0, Math.round((now - Date.parse(v.timestamp)) / 1000))
          : null,
      }));
    return {
      summary: liveSummary(
        onLine.length,
        waking,
        `No vehicle on line ${route.routeShortName} is reporting a position right now.`,
        `${onLine.length} vehicle(s) on line ${route.routeShortName} right now.`,
      ),
      ...lineDto(route),
      vehicles: onLine,
    };
  },
};

export const TOOLS: Tool[] = [
  findLine,
  findStop,
  stopArrivals,
  lineTimetable,
  lineVehicles,
];

// every answer carries CTP's required notice and credits Busu
export const attributed = (result: Result): Result => ({
  ...result,
  attribution: CITY.attribution,
  source: `Busu Cluj, ${CITY.siteUrl}`,
});

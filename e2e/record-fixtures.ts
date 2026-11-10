// Records fixtures/backend.json, the canned backend both apps answer from under the
// `e2eFixtures` launch argument: `bun e2e/record-fixtures.ts`, after a backend
// contract change. Shapes come from dev's real responses; what moves with the
// clock (timetables, vehicles) is rewritten so a run reads the same at any hour.

const DEPLOYMENT = "https://api.dev.busu-cluj.app";
const LINES = ["25", "101", "24B"];
const SERVICE_DAYS = ["lv", "s", "d"];
const SHAPE_POINTS = 40;

type Doc = Record<string, unknown>;
type Route = Doc & { routeId: number; routeShortName: string };
type Trip = Doc & { tripId: string };
type Stop = Doc & { stopId: number; stopLat: number; stopLon: number };
type Schedule = Doc & { routeShortName: string };
type Bundle = {
  route: Route;
  trips: Trip[];
  shapes: { points: Doc[] }[];
  stops: Stop[];
};
type StopRoutes = { stopId: number; routes: Route[] };

async function call<T>(path: string, args: Doc = {}): Promise<T> {
  const response = await fetch(`${DEPLOYMENT}/api/action`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ path, args, format: "json" }),
  });
  const body = await response.json();
  if (body.status !== "success")
    throw new Error(`${path}: ${body.errorMessage}`);
  return body.value;
}

/** Every 20 minutes and a last one at 23:59, so a line always has a next departure. */
const allDay = [
  ...Array.from({ length: 72 }, (_, i) => {
    const hour = String(Math.floor(i / 3)).padStart(2, "0");
    return `${hour}:${String((i % 3) * 20).padStart(2, "0")}`;
  }),
  "23:59",
];

const runningAllDay = (rows: Schedule[]) =>
  rows.map((row) => ({ ...row, inDepartures: allDay, outDepartures: allDay }));

function thinned(bundle: Bundle): Bundle {
  const shapes = bundle.shapes.map((shape) => {
    const step = Math.ceil(shape.points.length / SHAPE_POINTS);
    return {
      ...shape,
      points: shape.points.filter(
        (_, i) => i % step === 0 || i === shape.points.length - 1,
      ),
    };
  });
  return { ...bundle, shapes };
}

/** One bus per line, standing at a stop halfway along its first direction. */
function vehicle({ route, trips, stops }: Bundle): Doc {
  const stop = stops[Math.floor(stops.length / 2)];
  return {
    _id: `e2e-vehicle-${route.routeId}`,
    bikeAccessible: "BIKE_INACCESSIBLE",
    label: `${route.routeId}`,
    latitude: stop.stopLat,
    longitude: stop.stopLon,
    routeColor: route.routeColor,
    routeId: route.routeId,
    routeShortName: route.routeShortName,
    routeType: route.routeType,
    speed: 0,
    timestamp: "2026-11-10T10:00:00.000Z",
    tripId: trips[0].tripId,
    wheelchairAccessible: "WHEELCHAIR_ACCESSIBLE",
  };
}

/** Convex numbers are float64 and whole ones arrive as `14.0`. Keep that text: Android's plain Int decoder throws on it. */
function wire(value: unknown): string {
  if (typeof value === "number")
    return Number.isInteger(value) ? `${value}.0` : `${value}`;
  if (Array.isArray(value)) return `[${value.map(wire).join(",")}]`;
  if (value && typeof value === "object")
    return `{${Object.entries(value)
      .filter(([, field]) => field !== undefined)
      .map(([key, field]) => `${JSON.stringify(key)}:${wire(field)}`)
      .join(",")}}`;
  return JSON.stringify(value);
}

const routes = (await call<Route[]>("actions:getAllRoutes")).filter((route) =>
  LINES.includes(route.routeShortName),
);
if (routes.length !== LINES.length)
  throw new Error(`dev is missing one of ${LINES}`);
const routeIds = new Set(routes.map((route) => route.routeId));

const fixtures: Record<string, unknown> = { "actions:getAllRoutes": routes };
const stopIds = new Set<number>();
const vehicles: Doc[] = [];

for (const route of routes) {
  const args = { routeId: route.routeId, includeShapes: true };
  const bundle = await call<Bundle>("actions:getRouteBundle", args);
  fixtures[`actions:getRouteBundle?routeId=${route.routeId}`] = thinned(bundle);
  vehicles.push(vehicle(bundle));
  for (const { tripId } of bundle.trips) {
    const direction = await call<Bundle>("actions:getRouteBundle", {
      ...args,
      tripId,
    });
    fixtures[
      `actions:getRouteBundle?routeId=${route.routeId}&tripId=${tripId}`
    ] = thinned(direction);
    for (const stop of direction.stops) stopIds.add(stop.stopId);
  }
  fixtures[`actions:getRouteSchedule?routeShortName=${route.routeShortName}`] =
    runningAllDay(
      await call<Schedule[]>("actions:getRouteSchedule", {
        routeShortName: route.routeShortName,
      }),
    );
}

for (const serviceDay of SERVICE_DAYS) {
  const rows = await call<Schedule[]>("actions:getDaySchedules", {
    serviceDay,
  });
  fixtures[`actions:getDaySchedules?serviceDay=${serviceDay}`] = runningAllDay(
    rows.filter((row) => LINES.includes(row.routeShortName)),
  );
}

fixtures["actions:getAllStops"] = (
  await call<Stop[]>("actions:getAllStops")
).filter((stop) => stopIds.has(stop.stopId));
fixtures["actions:getStopRoutes"] = (
  await call<StopRoutes[]>("actions:getStopRoutes", { stopIds: [...stopIds] })
).map((row) => ({
  ...row,
  routes: row.routes.filter((route) => routeIds.has(route.routeId)),
}));
fixtures["queries:liveVehicles"] = vehicles;
fixtures["queries:stopArrivals"] = [];

const lines = Object.entries(fixtures).map(
  ([key, value]) => `${JSON.stringify(key)}: ${wire(value)}`,
);
await Bun.write(
  new URL("fixtures/backend.json", import.meta.url),
  `{\n${lines.join(",\n")}\n}\n`,
);
console.log(
  `fixtures/backend.json: ${lines.length} calls, ${stopIds.size} stops`,
);

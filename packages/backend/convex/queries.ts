import { v } from "convex/values";
import { type QueryCtx, query } from "./_generated/server";
import { busStopEtaRows, stopArrivalRows } from "./arrivals";
import { loadNetwork, networkVehicles } from "./network";
import { encodePolyline } from "./polyline";
import { stopTimetablePasses, stopTripPlans } from "./stopTimetable";
import { serviceMinutes } from "./timetable";
import {
  busStopEta,
  liveFleetResult,
  liveVehicle,
  routeBundleResult,
  routeDoc,
  scheduleDoc,
  stopArrival,
  stopDayLine,
  stopDoc,
  stopPass,
  stopRouteIdsRow,
  stopRoutesRow,
} from "./validators/responses";
import { isLive } from "./vehicles";

// Only displayable vehicles (in service, resolvable route, has coordinates,
// recent fix), enriched with route identity so the client never joins.
// Freshness is judged whenever the query re-runs, i.e. on each sync tick that
// changes any vehicle.
async function displayableVehicles(ctx: QueryCtx) {
  const [vehicles, routes] = await Promise.all([
    ctx.db.query("vehicles").collect(),
    ctx.db.query("routes").collect(),
  ]);
  const routesById = new Map(routes.map((r) => [r.routeId, r]));
  const now = Date.now();

  return vehicles.flatMap((vehicle) => {
    if (!isLive(vehicle, now)) return [];
    const route = routesById.get(vehicle.routeId);
    if (!route) return [];

    return [
      {
        _id: vehicle._id,
        label: vehicle.label,
        latitude: vehicle.latitude,
        longitude: vehicle.longitude,
        timestamp: vehicle.timestamp,
        speed: vehicle.speed,
        routeId: vehicle.routeId,
        tripId: vehicle.tripId,
        routeShortName: route.routeShortName,
        routeColor: route.routeColor,
        routeType: route.routeType,
        wheelchairAccessible: vehicle.wheelchairAccessible,
        bikeAccessible: vehicle.bikeAccessible,
      },
    ];
  });
}

// For live.json, MCP, shipped apps, and newer apps until they have seen
// liveFleet answer.
export const liveVehicles = query({
  args: {},
  returns: v.array(liveVehicle),
  handler: displayableVehicles,
});

// The same vehicles in the same order for the apps' map, about a quarter of
// the size: one array per field, and each route's identity once.
export const liveFleet = query({
  args: {},
  returns: liveFleetResult,
  handler: async (ctx) => {
    const vehicles = await displayableVehicles(ctx);
    const routes = [
      ...new Map(vehicles.map((vh) => [vh.routeId, vh])).values(),
    ];
    const routeIndex = new Map(routes.map((r, index) => [r.routeId, index]));
    const fixes = vehicles.map((vh) => Date.parse(vh.timestamp));
    const newestFix = Math.max(0, ...fixes);

    return {
      routes: {
        ids: routes.map((r) => r.routeId),
        shortNames: routes.map((r) => r.routeShortName),
        colors: routes.map((r) => r.routeColor ?? null),
        types: routes.map((r) => r.routeType),
      },
      newestFix,
      vehicles: {
        ids: vehicles.map((vh) => vh._id),
        labels: vehicles.map((vh) => vh.label ?? null),
        latitudes: vehicles.map((vh) => vh.latitude),
        longitudes: vehicles.map((vh) => vh.longitude),
        secondsBeforeNewest: fixes.map((fix) => (newestFix - fix) / 1000),
        routes: vehicles.flatMap((vh) => routeIndex.get(vh.routeId) ?? []),
        tripIds: vehicles.map((vh) => vh.tripId ?? null),
      },
    };
  },
});

export const routes = query({
  args: {},
  returns: v.array(routeDoc),
  handler: async (ctx) => {
    return await ctx.db.query("routes").collect();
  },
});

// Every physical stop (~913 rows). Static reference data, cached on the client
// like routes — used to draw station dots on the map when zoomed in.
export const allStops = query({
  args: {},
  returns: v.array(stopDoc),
  handler: async (ctx) => {
    return await ctx.db.query("stops").collect();
  },
});

// Day-split departure timetables for one line (up to 3 rows: lv/s/d). Keyed by
// routeShortName since the CTP source is line-level, not trip-level. The client
// caches these per line in SwiftData, like shapes.
export const routeSchedule = query({
  args: { routeShortName: v.string() },
  returns: v.array(scheduleDoc),
  handler: async (ctx, { routeShortName }) => {
    return await ctx.db
      .query("schedules")
      .withIndex("by_short_name", (q) => q.eq("routeShortName", routeShortName))
      .collect();
  },
});

// One service day's rows for EVERY line in a single shot — backs the schedules
// tab, replacing ~170 per-line fetches. ~170 rows / ~100 KB; the client computes
// next-departure locally (tz-safe, live countdown recomputes anyway).
export const daySchedules = query({
  args: { serviceDay: v.string() },
  returns: v.array(scheduleDoc),
  handler: async (ctx, { serviceDay }) => {
    return await ctx.db
      .query("schedules")
      .withIndex("by_service_day", (q) => q.eq("serviceDay", serviceDay))
      .collect();
  },
});

// Reverse lookup: for each stop, the lines that serve it (any direction).
// Route-agnostic so the client can cache it per stop and reuse it across every
// line detail (stops are shared between routes). Static reference data — changes
// only on GTFS re-sync, like shapes/schedules; kept out of the hot routeBundle.
export const stopRoutes = query({
  args: { stopIds: v.array(v.number()) },
  returns: v.array(stopRoutesRow),
  handler: async (ctx, { stopIds }) => {
    const [trips, routes] = await Promise.all([
      ctx.db.query("trips").collect(),
      ctx.db.query("routes").collect(),
    ]);
    const routesById = new Map(routes.map((r) => [r.routeId, r]));
    const routeByTrip = new Map(
      trips.flatMap((t) => {
        const route = routesById.get(t.routeId);
        return route ? [[t.tripId, route] as const] : [];
      }),
    );

    return await Promise.all(
      stopIds.map(async (stopId) => {
        const times = await ctx.db
          .query("stopTimes")
          .withIndex("by_stop", (q) => q.eq("stopId", stopId))
          .collect();
        const seen = new Map<
          number,
          { routeId: number; routeShortName: string; routeType: number }
        >();
        for (const st of times) {
          const route = routeByTrip.get(st.tripId);
          if (route && !seen.has(route.routeId)) {
            seen.set(route.routeId, {
              routeId: route.routeId,
              routeShortName: route.routeShortName,
              routeType: route.routeType,
            });
          }
        }
        return { stopId, routes: [...seen.values()] };
      }),
    );
  },
});

// stopRoutes with only the lines' ids, in the same order, for clients that
// already hold the lines: 917 stops take 28 KB on the wire instead of 243.
export const stopRouteIds = query({
  args: { stopIds: v.array(v.number()) },
  returns: v.array(stopRouteIdsRow),
  handler: async (ctx, { stopIds }) => {
    const [trips, routes] = await Promise.all([
      ctx.db.query("trips").collect(),
      ctx.db.query("routes").collect(),
    ]);
    const known = new Set(routes.map((r) => r.routeId));
    const routeByTrip = new Map(trips.map((t) => [t.tripId, t.routeId]));

    return await Promise.all(
      stopIds.map(async (stopId) => {
        const times = await ctx.db
          .query("stopTimes")
          .withIndex("by_stop", (q) => q.eq("stopId", stopId))
          .collect();
        const routeIds = times.flatMap((st) => {
          const routeId = routeByTrip.get(st.tripId);
          return routeId !== undefined && known.has(routeId) ? [routeId] : [];
        });
        return [stopId, ...new Set(routeIds)];
      }),
    );
  },
});

// Live, ETA-ordered list of buses approaching a stop. Reads `vehicles`, so as a
// Convex query it re-runs on every realtime sync → subscribers get live updates.
// Tranzy gives positions, not predictions: see arrivals.ts for the model.
export const stopArrivals = query({
  args: { stopId: v.number() },
  returns: v.array(stopArrival),
  handler: async (ctx, { stopId }) => {
    const network = await loadNetwork(ctx, Date.now());
    const rows = await stopArrivalRows(ctx, network, stopId);
    return rows.map(({ arrivesAt, atStop, ...row }) => row);
  },
});

// The minutes until a live bus reaches each stop still ahead of it, for the
// map's stop labels while its line is open: one subscription instead of one per
// stop, giving the same numbers as stopArrivals. Reads the whole vehicles table
// like stopArrivals, so it re-runs on every sync: a bus whose own row stops
// changing still counts down, and drops out once its fix goes stale.
export const busStopEtas = query({
  args: { vehicleId: v.string() },
  returns: v.array(busStopEta),
  handler: async (ctx, { vehicleId }) => {
    const network = await loadNetwork(ctx, Date.now(), { allStops: false });
    const vehicles = await networkVehicles(ctx, network);
    const vehicle = vehicles.find((vh) => vh._id === vehicleId);
    return vehicle ? busStopEtaRows(ctx, network, vehicle) : [];
  },
});

// The next scheduled pass at a stop for every line+direction serving it, for
// lines without a live bus. The time from the trip's first stop to this one at
// the flat estimated speed, added to the next terminal departure in today's
// ctpcj.ro timetable, on the city's clock. `now` is an argument so a cached
// result never answers for another minute.
export const stopTimetable = query({
  args: { stopId: v.number(), now: v.number() },
  returns: v.array(stopPass),
  handler: async (ctx, { stopId, now }) =>
    stopTimetablePasses(ctx, await loadNetwork(ctx, now), stopId),
});

// Every scheduled pass at a stop during the service day containing `now`, one
// row per line+direction (trip variants merged), for widgets that keep a
// day's timetable offline. Same model as stopTimetable.
export const stopDayTimetable = query({
  args: { stopId: v.number(), now: v.number() },
  returns: v.array(stopDayLine),
  handler: async (ctx, { stopId, now }) => {
    const plans = await stopTripPlans(ctx, await loadNetwork(ctx, now), stopId);
    const lines = new Map<
      string,
      {
        routeShortName: string;
        routeType: number;
        directionId: number;
        headsign: string;
        exact: boolean;
        passes: Set<number>;
      }
    >();
    for (const plan of plans) {
      const key = `${plan.route.routeShortName}:${plan.trip.directionId}`;
      const line = lines.get(key) ?? {
        routeShortName: plan.route.routeShortName,
        routeType: plan.route.routeType,
        directionId: plan.trip.directionId,
        headsign: plan.trip.tripHeadsign,
        exact: plan.exact,
        passes: new Set<number>(),
      };
      line.exact &&= plan.exact;
      for (const time of plan.departures) {
        line.passes.add(plan.at(serviceMinutes(time) + plan.offset));
      }
      lines.set(key, line);
    }
    return [...lines.values()]
      .map(({ passes, ...line }) => ({
        ...line,
        passes: [...passes].sort((a, b) => a - b),
      }))
      .sort(
        (a, b) =>
          a.routeShortName.localeCompare(b.routeShortName) ||
          a.directionId - b.directionId,
      );
  },
});

// Everything the route sheet needs in one read: route + trips + the trip to
// render at full opacity (tapped vehicle's tripId if known, else direction 0) +
// every direction's shape for the map (skippable on client cache hits) + the
// active trip's stops timeline (skippable too, for a caller that only draws the
// line). `encodedShapes` sends each shape as a `polyline` and leaves `points`
// empty; without it the answer is the one older apps decode.
export const routeBundle = query({
  args: {
    routeId: v.number(),
    tripId: v.optional(v.string()),
    includeShapes: v.optional(v.boolean()),
    encodedShapes: v.optional(v.boolean()),
    includeStops: v.optional(v.boolean()),
  },
  returns: routeBundleResult,
  handler: async (
    ctx,
    { routeId, tripId, includeShapes, encodedShapes, includeStops },
  ) => {
    const route = await ctx.db
      .query("routes")
      .withIndex("by_route_id", (q) => q.eq("routeId", routeId))
      .first();
    if (!route) return null;

    const trips = await ctx.db
      .query("trips")
      .withIndex("by_route", (q) => q.eq("routeId", routeId))
      .collect();

    const activeTrip =
      trips.find((t) => t.tripId === tripId) ??
      trips.find((t) => t.directionId === 0) ??
      trips[0] ??
      null;

    if (!activeTrip) {
      return { route, trips, activeTrip: null, shapes: [], stops: [] };
    }

    // Both directions' polylines, ordered by shapePtSequence. Points are skipped
    // when the client already has every direction cached — the per-trip metadata
    // still ships so the client knows which shapeId/direction to render.
    const shapes = await Promise.all(
      trips.map(async ({ tripId, directionId, shapeId }) => {
        const points =
          includeShapes === false
            ? []
            : await ctx.db
                .query("shapes")
                .withIndex("by_shape_sequence", (q) => q.eq("shapeId", shapeId))
                .collect();
        const shape = { tripId, directionId, shapeId };
        if (!encodedShapes) return { ...shape, points };
        const polyline = encodePolyline(
          points.map((p) => [p.shapePtLat, p.shapePtLon]),
        );
        return { ...shape, points: [], polyline };
      }),
    );

    if (includeStops === false) {
      return { route, trips, activeTrip, shapes, stops: [] };
    }

    const stopTimes = await ctx.db
      .query("stopTimes")
      .withIndex("by_trip_sequence", (q) => q.eq("tripId", activeTrip.tripId))
      .collect();

    const stops = (
      await Promise.all(
        stopTimes.map(async (st) => {
          const stop = await ctx.db
            .query("stops")
            .withIndex("by_stop_id", (q) => q.eq("stopId", st.stopId))
            .first();
          return stop
            ? {
                ...stop,
                arrivalTime: st.arrivalTime,
                sequence: st.stopSequence,
              }
            : null;
        }),
      )
    ).filter((s) => s !== null);

    return { route, trips, activeTrip, shapes, stops };
  },
});

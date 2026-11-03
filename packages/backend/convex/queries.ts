import { v } from "convex/values";
import { type QueryCtx, query } from "./_generated/server";
import { orderedStops, stopArrivalRows } from "./arrivals";
import { buildChain, travelMinutes } from "./etaModel";
import {
  clockTime,
  nextPass,
  serviceClock,
  serviceMinutes,
  terminalDepartures,
} from "./timetable";
import { isLive } from "./vehicles";

// Map subscription: only displayable vehicles (in service, resolvable route,
// has coordinates, recent fix), enriched with route identity so the client
// never joins. Freshness is judged whenever the query re-runs, i.e. on each
// sync tick that changes any vehicle.
export const liveVehicles = query({
  args: {},
  handler: async (ctx) => {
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
  },
});

export const routes = query({
  args: {},
  handler: async (ctx) => {
    return await ctx.db.query("routes").collect();
  },
});

// Every physical stop (~913 rows). Static reference data, cached on the client
// like routes — used to draw station dots on the map when zoomed in.
export const allStops = query({
  args: {},
  handler: async (ctx) => {
    return await ctx.db.query("stops").collect();
  },
});

// Day-split departure timetables for one line (up to 3 rows: lv/s/d). Keyed by
// routeShortName since the CTP source is line-level, not trip-level. The client
// caches these per line in SwiftData, like shapes.
export const routeSchedule = query({
  args: { routeShortName: v.string() },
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

// Live, ETA-ordered list of buses approaching a stop. Reads `vehicles`, so as a
// Convex query it re-runs on every realtime sync → subscribers get live updates.
// Tranzy gives positions, not predictions: see arrivals.ts for the model.
export const stopArrivals = query({
  args: { stopId: v.number() },
  handler: async (ctx, { stopId }) => {
    const rows = await stopArrivalRows(ctx, stopId, Date.now());
    return rows.map(({ arrivesAt, atStop, ...row }) => row);
  },
});

// The next scheduled pass at a stop for every line+direction serving it, for
// lines without a live bus. The time from the trip's first stop to this one at
// the flat estimated speed, added to the next terminal departure in today's
// ctpcj.ro timetable, on the city's clock. `now` is an argument so a cached
// result never answers for another minute.
export const stopTimetable = query({
  args: { stopId: v.number(), now: v.number() },
  handler: async (ctx, { stopId, now }) =>
    stopTimetablePasses(ctx, stopId, now),
});

// Every scheduled pass at a stop during the service day containing `now`, one
// row per line+direction (trip variants merged), for widgets that keep a
// day's timetable offline. Same model as stopTimetable.
export const stopDayTimetable = query({
  args: { stopId: v.number(), now: v.number() },
  handler: async (ctx, { stopId, now }) => {
    const plans = await stopTripPlans(ctx, stopId, now);
    const lines = new Map<
      string,
      {
        routeShortName: string;
        routeType: number;
        directionId: number;
        headsign: string;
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
        passes: new Set<number>(),
      };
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

export async function stopTimetablePasses(
  ctx: QueryCtx,
  stopId: number,
  now: number,
) {
  const plans = await stopTripPlans(ctx, stopId, now);
  return plans
    .flatMap(({ route, trip, departures, offset, clock, at }) => {
      const pass = nextPass(departures, offset, clock.minutes);
      if (pass === undefined) return [];
      return [
        {
          routeId: route.routeId,
          routeShortName: route.routeShortName,
          routeType: route.routeType,
          routeColor: route.routeColor,
          tripId: trip.tripId,
          directionId: trip.directionId,
          headsign: trip.tripHeadsign,
          time: clockTime(pass),
          at: at(pass),
        },
      ];
    })
    .sort(
      (a, b) => a.at - b.at || a.routeShortName.localeCompare(b.routeShortName),
    );
}

// For each trip serving the stop: today's departures from its terminal, the
// travel time to the stop, and how to turn service minutes into epoch ms.
async function stopTripPlans(ctx: QueryCtx, stopId: number, now: number) {
  const serving = await ctx.db
    .query("stopTimes")
    .withIndex("by_stop", (q) => q.eq("stopId", stopId))
    .collect();
  const tripIds = [...new Set(serving.map((st) => st.tripId))];

  const plans = await Promise.all(
    tripIds.map(async (tripId) => {
      const trip = await ctx.db
        .query("trips")
        .withIndex("by_trip_id", (q) => q.eq("tripId", tripId))
        .first();
      if (!trip) return null;
      const route = await ctx.db
        .query("routes")
        .withIndex("by_route_id", (q) => q.eq("routeId", trip.routeId))
        .first();
      if (!route) return null;
      const agency = await ctx.db
        .query("agencies")
        .withIndex("by_agency_id", (q) => q.eq("agencyId", route.agencyId))
        .first();
      if (!agency?.agencyTimezone) return null;

      const clock = serviceClock(now, agency.agencyTimezone);
      const schedule = await ctx.db
        .query("schedules")
        .withIndex("by_short_name_service", (q) =>
          q
            .eq("routeShortName", route.routeShortName)
            .eq("serviceDay", clock.serviceDay),
        )
        .first();
      if (!schedule) return null;

      const stops = await orderedStops(ctx, tripId);
      const targetIdx = stops.findIndex((s) => s.stopId === stopId);
      // at its last stop a trip only ends; that's no departure to show
      if (targetIdx === -1 || targetIdx === stops.length - 1) return null;
      const startOfMinute = now - (now % 60_000);
      return {
        route,
        trip,
        clock,
        departures: terminalDepartures(
          schedule,
          stops[0].name,
          trip.directionId,
        ),
        offset: travelMinutes(buildChain(stops).cumKm[targetIdx]),
        at: (pass: number) => startOfMinute + (pass - clock.minutes) * 60_000,
      };
    }),
  );
  return plans.filter((p) => p !== null);
}

// Everything the route sheet needs in one read: route + trips + the trip to
// render at full opacity (tapped vehicle's tripId if known, else direction 0) +
// every direction's shape for the map (skippable on client cache hits) + the
// active trip's stops timeline.
export const routeBundle = query({
  args: {
    routeId: v.number(),
    tripId: v.optional(v.string()),
    includeShapes: v.optional(v.boolean()),
  },
  handler: async (ctx, { routeId, tripId, includeShapes }) => {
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
      trips.map(async (trip) => ({
        tripId: trip.tripId,
        directionId: trip.directionId,
        shapeId: trip.shapeId,
        points:
          includeShapes === false
            ? []
            : await ctx.db
                .query("shapes")
                .withIndex("by_shape_sequence", (q) =>
                  q.eq("shapeId", trip.shapeId),
                )
                .collect(),
      })),
    );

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

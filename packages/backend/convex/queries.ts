import { v } from "convex/values";
import { type QueryCtx, query } from "./_generated/server";
import {
  clockTime,
  nextPass,
  serviceClock,
  terminalDepartures,
} from "./timetable";
import { isFresh, isLive } from "./vehicles";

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
// The Cluj GTFS `stopTimes` carry no scheduled times (arrival/departure are
// empty), so ETA is distance-based: for each live bus on a trip serving the
// stop, find its nearest stop by GPS, sum the along-route distance from there to
// the target, and divide by an assumed average transit speed. Buses past the
// stop are dropped. Tranzy gives positions, not predictions — it's an estimate.
const AVG_SPEED_KMH = 18;

export const stopArrivals = query({
  args: { stopId: v.number() },
  handler: async (ctx, { stopId }) => {
    // 1. Trips serving this stop → the target stop's sequence on each.
    const serving = await ctx.db
      .query("stopTimes")
      .withIndex("by_stop", (q) => q.eq("stopId", stopId))
      .collect();
    const targetSeq = new Map<string, number>();
    for (const st of serving) targetSeq.set(st.tripId, st.stopSequence);
    if (targetSeq.size === 0) return [];

    // 2. Live vehicles on a serving trip, with route + coordinates.
    const now = Date.now();
    const vehicles = (await ctx.db.query("vehicles").collect()).filter(
      (vh) =>
        vh.tripId !== undefined &&
        targetSeq.has(vh.tripId) &&
        vh.routeId !== undefined &&
        vh.latitude !== undefined &&
        vh.longitude !== undefined &&
        isFresh(vh.timestamp, now),
    );
    if (vehicles.length === 0) return [];

    // 3. Ordered stops (with coords) for each trip that has a live vehicle.
    const tripIds = [...new Set(vehicles.map((vh) => vh.tripId as string))];
    const tripStops = new Map(
      await Promise.all(
        tripIds.map(
          async (tripId) => [tripId, await orderedStops(ctx, tripId)] as const,
        ),
      ),
    );

    // 4–6. Per vehicle: nearest stop → along-route ETA; drop those past the stop.
    const [routes, trips] = await Promise.all([
      ctx.db.query("routes").collect(),
      ctx.db.query("trips").collect(),
    ]);
    const routesById = new Map(routes.map((r) => [r.routeId, r]));
    const tripsById = new Map(trips.map((t) => [t.tripId, t]));

    const arrivals = vehicles.flatMap((vh) => {
      const tripId = vh.tripId as string;
      const stops = tripStops.get(tripId);
      const tIdx = targetSeq.get(tripId);
      const route = routesById.get(vh.routeId as number);
      if (!stops || stops.length === 0 || tIdx === undefined || !route)
        return [];
      // by_trip_sequence is ordered, so the array index is the stop sequence.
      const targetIdx = Math.min(tIdx, stops.length - 1);

      const lat = vh.latitude as number;
      const lon = vh.longitude as number;
      let nearestIdx = 0;
      let best = Infinity;
      for (let i = 0; i < stops.length; i++) {
        const d = haversineKm(lat, lon, stops[i].lat, stops[i].lon);
        if (d < best) {
          best = d;
          nearestIdx = i;
        }
      }
      // Already passed the target stop on this run.
      if (nearestIdx > targetIdx) return [];

      // bus → its nearest stop, then along the route
      const distKm = best + alongRouteKm(stops, nearestIdx, targetIdx);
      const etaMinutes = travelMinutes(distKm);

      return [
        {
          vehicleId: vh._id,
          label: vh.label,
          routeId: vh.routeId as number,
          routeShortName: route.routeShortName,
          routeType: route.routeType,
          routeColor: route.routeColor,
          tripId,
          headsign: tripsById.get(tripId)?.tripHeadsign ?? "",
          etaMinutes,
          stopsAway: targetIdx - nearestIdx,
        },
      ];
    });

    arrivals.sort(
      (a, b) => a.etaMinutes - b.etaMinutes || a.stopsAway - b.stopsAway,
    );
    return arrivals;
  },
});

// The next scheduled pass at a stop for every line+direction serving it, for
// lines without a live bus. Same distance model as `stopArrivals`: the time
// from the trip's first stop to this one at AVG_SPEED_KMH, added to the next
// terminal departure in today's ctpcj.ro timetable, on the city's clock.
// `now` is an argument so a cached result never answers for another minute.
export const stopTimetable = query({
  args: { stopId: v.number(), now: v.number() },
  handler: async (ctx, { stopId, now }) => {
    const serving = await ctx.db
      .query("stopTimes")
      .withIndex("by_stop", (q) => q.eq("stopId", stopId))
      .collect();
    const tripIds = [...new Set(serving.map((st) => st.tripId))];

    const passes = await Promise.all(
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
        const departures = terminalDepartures(
          schedule,
          stops[0].name,
          trip.directionId,
        );
        const offset = travelMinutes(alongRouteKm(stops, 0, targetIdx));
        const pass = nextPass(departures, offset, clock.minutes);
        if (pass === undefined) return null;

        const startOfMinute = now - (now % 60_000);
        return {
          routeId: route.routeId,
          routeShortName: route.routeShortName,
          routeType: route.routeType,
          routeColor: route.routeColor,
          tripId,
          directionId: trip.directionId,
          headsign: trip.tripHeadsign,
          time: clockTime(pass),
          at: startOfMinute + (pass - clock.minutes) * 60_000,
        };
      }),
    );

    return passes
      .filter((p) => p !== null)
      .sort(
        (a, b) =>
          a.at - b.at || a.routeShortName.localeCompare(b.routeShortName),
      );
  },
});

// A trip's stops in sequence, with names and coordinates.
async function orderedStops(ctx: QueryCtx, tripId: string) {
  const times = await ctx.db
    .query("stopTimes")
    .withIndex("by_trip_sequence", (q) => q.eq("tripId", tripId))
    .collect();
  const stops = await Promise.all(
    times.map(async (st) => {
      const stop = await ctx.db
        .query("stops")
        .withIndex("by_stop_id", (q) => q.eq("stopId", st.stopId))
        .first();
      return stop
        ? {
            stopId: stop.stopId,
            name: stop.stopName,
            lat: stop.stopLat,
            lon: stop.stopLon,
          }
        : null;
    }),
  );
  return stops.filter((s) => s !== null);
}

function alongRouteKm(
  stops: { lat: number; lon: number }[],
  fromIdx: number,
  toIdx: number,
): number {
  let km = 0;
  for (let i = fromIdx; i < toIdx; i++) {
    km += haversineKm(
      stops[i].lat,
      stops[i].lon,
      stops[i + 1].lat,
      stops[i + 1].lon,
    );
  }
  return km;
}

const travelMinutes = (km: number) => Math.round((km / AVG_SPEED_KMH) * 60);

// Great-circle distance in km between two lat/lon points.
function haversineKm(
  lat1: number,
  lon1: number,
  lat2: number,
  lon2: number,
): number {
  const R = 6371;
  const toRad = (d: number) => (d * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * R * Math.asin(Math.min(1, Math.sqrt(a)));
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

import { v } from "convex/values";
import { query } from "./_generated/server";

// Map subscription: only displayable vehicles (in service, resolvable route,
// has coordinates), enriched with route identity so the client never joins.
export const liveVehicles = query({
  args: {},
  handler: async (ctx) => {
    const [vehicles, routes] = await Promise.all([
      ctx.db.query("vehicles").collect(),
      ctx.db.query("routes").collect(),
    ]);
    const routesById = new Map(routes.map((r) => [r.routeId, r]));

    return vehicles.flatMap((vehicle) => {
      if (
        vehicle.routeId === undefined ||
        vehicle.latitude === undefined ||
        vehicle.longitude === undefined
      ) {
        return [];
      }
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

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

// Everything the route sheet needs in one read: route + trips + the trip to
// render (tapped vehicle's tripId if known, else direction 0) + its shape
// (skippable on client cache hits) + its stops timeline.
export const routeBundle = query({
  args: {
    routeId: v.number(),
    tripId: v.optional(v.string()),
    includeShape: v.optional(v.boolean()),
  },
  handler: async (ctx, { routeId, tripId, includeShape }) => {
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
      return { route, trips, activeTrip: null, shape: null, stops: [] };
    }

    const shape =
      includeShape === false
        ? null
        : await ctx.db
            .query("shapes")
            .withIndex("by_shape_sequence", (q) =>
              q.eq("shapeId", activeTrip.shapeId),
            )
            .collect();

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

    return { route, trips, activeTrip, shape, stops };
  },
});

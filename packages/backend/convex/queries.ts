import { v } from "convex/values";
import { query } from "./_generated/server";

export const vehicles = query({
  args: {},
  handler: async (ctx) => {
    return await ctx.db.query("vehicles").collect();
  },
});

export const vehiclesByRoute = query({
  args: { routeId: v.number() },
  handler: async (ctx, { routeId }) => {
    return await ctx.db
      .query("vehicles")
      .withIndex("by_route", (q) => q.eq("routeId", routeId))
      .collect();
  },
});

export const routes = query({
  args: {},
  handler: async (ctx) => {
    return await ctx.db.query("routes").collect();
  },
});

export const routeById = query({
  args: { routeId: v.number() },
  handler: async (ctx, { routeId }) => {
    return await ctx.db
      .query("routes")
      .withIndex("by_route_id", (q) => q.eq("routeId", routeId))
      .first();
  },
});

export const routeByShortName = query({
  args: { shortName: v.string() },
  handler: async (ctx, { shortName }) => {
    return await ctx.db
      .query("routes")
      .withIndex("by_short_name", (q) => q.eq("routeShortName", shortName))
      .first();
  },
});

export const routesByType = query({
  args: { routeType: v.number() },
  handler: async (ctx, { routeType }) => {
    return await ctx.db
      .query("routes")
      .withIndex("by_type", (q) => q.eq("routeType", routeType))
      .collect();
  },
});

export const stops = query({
  args: {},
  handler: async (ctx) => {
    return await ctx.db.query("stops").collect();
  },
});

export const stopById = query({
  args: { stopId: v.number() },
  handler: async (ctx, { stopId }) => {
    return await ctx.db
      .query("stops")
      .withIndex("by_stop_id", (q) => q.eq("stopId", stopId))
      .first();
  },
});

export const tripsForRoute = query({
  args: { routeId: v.number() },
  handler: async (ctx, { routeId }) => {
    return await ctx.db
      .query("trips")
      .withIndex("by_route", (q) => q.eq("routeId", routeId))
      .collect();
  },
});

export const tripById = query({
  args: { tripId: v.string() },
  handler: async (ctx, { tripId }) => {
    return await ctx.db
      .query("trips")
      .withIndex("by_trip_id", (q) => q.eq("tripId", tripId))
      .first();
  },
});

export const shapeForTrip = query({
  args: { shapeId: v.string() },
  handler: async (ctx, { shapeId }) => {
    return await ctx.db
      .query("shapes")
      .withIndex("by_shape_sequence", (q) => q.eq("shapeId", shapeId))
      .collect();
  },
});

export const stopTimesForTrip = query({
  args: { tripId: v.string() },
  handler: async (ctx, { tripId }) => {
    return await ctx.db
      .query("stopTimes")
      .withIndex("by_trip_sequence", (q) => q.eq("tripId", tripId))
      .collect();
  },
});

export const stopsForTrip = query({
  args: { tripId: v.string() },
  handler: async (ctx, { tripId }) => {
    const stopTimes = await ctx.db
      .query("stopTimes")
      .withIndex("by_trip_sequence", (q) => q.eq("tripId", tripId))
      .collect();

    const stops = await Promise.all(
      stopTimes.map(async (st) => {
        const stop = await ctx.db
          .query("stops")
          .withIndex("by_stop_id", (q) => q.eq("stopId", st.stopId))
          .first();
        return stop
          ? { ...stop, arrivalTime: st.arrivalTime, sequence: st.stopSequence }
          : null;
      }),
    );

    return stops
      .filter((s) => s !== null)
      .sort((a, b) => a.sequence - b.sequence);
  },
});

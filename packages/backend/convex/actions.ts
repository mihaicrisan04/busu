import { v } from "convex/values";
import { api } from "./_generated/api";
import type { Doc } from "./_generated/dataModel";
import { action } from "./_generated/server";

// One-shot wrappers for the iOS client — convex-swift has no one-shot
// query, only subscribe/mutation/action. Handler return types are
// annotated to break api-type circularity.

type StopWithArrival = Doc<"stops"> & {
  arrivalTime: string | undefined;
  sequence: number;
};

export const getRouteById = action({
  args: { routeId: v.number() },
  handler: async (ctx, args): Promise<Doc<"routes"> | null> => {
    return await ctx.runQuery(api.queries.routeById, args);
  },
});

export const getTripsForRoute = action({
  args: { routeId: v.number() },
  handler: async (ctx, args): Promise<Doc<"trips">[]> => {
    return await ctx.runQuery(api.queries.tripsForRoute, args);
  },
});

export const getShapeForTrip = action({
  args: { shapeId: v.string() },
  handler: async (ctx, args): Promise<Doc<"shapes">[]> => {
    return await ctx.runQuery(api.queries.shapeForTrip, args);
  },
});

export const getStopsForTrip = action({
  args: { tripId: v.string() },
  handler: async (ctx, args): Promise<StopWithArrival[]> => {
    return await ctx.runQuery(api.queries.stopsForTrip, args);
  },
});

export const getRouteByShortName = action({
  args: { shortName: v.string() },
  handler: async (ctx, args): Promise<Doc<"routes"> | null> => {
    return await ctx.runQuery(api.queries.routeByShortName, args);
  },
});

export const getAllRoutes = action({
  args: {},
  handler: async (ctx): Promise<Doc<"routes">[]> => {
    return await ctx.runQuery(api.queries.routes);
  },
});

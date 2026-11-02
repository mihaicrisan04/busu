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

type TripShape = {
  tripId: string;
  directionId: number;
  shapeId: string;
  points: Doc<"shapes">[];
};

type RouteBundle = {
  route: Doc<"routes">;
  trips: Doc<"trips">[];
  activeTrip: Doc<"trips"> | null;
  shapes: TripShape[];
  stops: StopWithArrival[];
};

export const getAllRoutes = action({
  args: {},
  handler: async (ctx): Promise<Doc<"routes">[]> => {
    return await ctx.runQuery(api.queries.routes);
  },
});

export const getRouteBundle = action({
  args: {
    routeId: v.number(),
    tripId: v.optional(v.string()),
    includeShapes: v.optional(v.boolean()),
  },
  handler: async (ctx, args): Promise<RouteBundle | null> => {
    return await ctx.runQuery(api.queries.routeBundle, args);
  },
});

export const getRouteSchedule = action({
  args: { routeShortName: v.string() },
  handler: async (ctx, args): Promise<Doc<"schedules">[]> => {
    return await ctx.runQuery(api.queries.routeSchedule, args);
  },
});

export const getDaySchedules = action({
  args: { serviceDay: v.string() },
  handler: async (ctx, args): Promise<Doc<"schedules">[]> => {
    return await ctx.runQuery(api.queries.daySchedules, args);
  },
});

type StopRoutes = {
  stopId: number;
  routes: { routeId: number; routeShortName: string; routeType: number }[];
};

export const getStopRoutes = action({
  args: { stopIds: v.array(v.number()) },
  handler: async (ctx, args): Promise<StopRoutes[]> => {
    return await ctx.runQuery(api.queries.stopRoutes, args);
  },
});

type StopArrival = {
  vehicleId: string;
  label: string | undefined;
  routeId: number;
  routeShortName: string;
  routeType: number;
  routeColor: string | undefined;
  tripId: string;
  headsign: string;
  etaMinutes: number;
  stopsAway: number;
};

export const getStopArrivals = action({
  args: { stopId: v.number() },
  handler: async (ctx, args): Promise<StopArrival[]> => {
    return await ctx.runQuery(api.queries.stopArrivals, args);
  },
});

type StopPass = {
  routeId: number;
  routeShortName: string;
  routeType: number;
  routeColor: string | undefined;
  tripId: string;
  directionId: number;
  headsign: string;
  time: string;
  at: number;
};

export const getStopTimetable = action({
  args: { stopId: v.number() },
  handler: async (ctx, { stopId }): Promise<StopPass[]> => {
    return await ctx.runQuery(api.queries.stopTimetable, {
      stopId,
      now: Date.now(),
    });
  },
});

export const getAllStops = action({
  args: {},
  handler: async (ctx): Promise<Doc<"stops">[]> => {
    return await ctx.runQuery(api.queries.allStops);
  },
});

import { type Infer, v } from "convex/values";
import { api } from "./_generated/api";
import { action } from "./_generated/server";
import {
  type RouteBundle,
  routeBundleResult,
  routeDoc,
  type StopPass,
  type StopRoutes,
  scheduleDoc,
  stopDoc,
  stopPass,
  stopRoutesRow,
} from "./validators/responses";

// One-shot wrappers for the iOS client — convex-swift has no one-shot
// query, only subscribe/mutation/action. Handler return types are
// annotated to break api-type circularity.

type Route = Infer<typeof routeDoc>;
type Stop = Infer<typeof stopDoc>;
type Schedule = Infer<typeof scheduleDoc>;

export const getAllRoutes = action({
  args: {},
  returns: v.array(routeDoc),
  handler: async (ctx): Promise<Route[]> => {
    return await ctx.runQuery(api.queries.routes);
  },
});

export const getRouteBundle = action({
  args: {
    routeId: v.number(),
    tripId: v.optional(v.string()),
    includeShapes: v.optional(v.boolean()),
    encodedShapes: v.optional(v.boolean()),
    includeStops: v.optional(v.boolean()),
  },
  returns: routeBundleResult,
  handler: async (ctx, args): Promise<RouteBundle> => {
    return await ctx.runQuery(api.queries.routeBundle, args);
  },
});

export const getRouteSchedule = action({
  args: { routeShortName: v.string() },
  returns: v.array(scheduleDoc),
  handler: async (ctx, args): Promise<Schedule[]> => {
    return await ctx.runQuery(api.queries.routeSchedule, args);
  },
});

export const getDaySchedules = action({
  args: { serviceDay: v.string() },
  returns: v.array(scheduleDoc),
  handler: async (ctx, args): Promise<Schedule[]> => {
    return await ctx.runQuery(api.queries.daySchedules, args);
  },
});

export const getStopRoutes = action({
  args: { stopIds: v.array(v.number()) },
  returns: v.array(stopRoutesRow),
  handler: async (ctx, args): Promise<StopRoutes[]> => {
    return await ctx.runQuery(api.queries.stopRoutes, args);
  },
});

// `now` floored to the minute: passes are minute-level, so every call within a
// minute shares one cached query result.
export const getStopTimetable = action({
  args: { stopId: v.number() },
  returns: v.array(stopPass),
  handler: async (ctx, { stopId }): Promise<StopPass[]> => {
    const now = Date.now();
    return await ctx.runQuery(api.queries.stopTimetable, {
      stopId,
      now: now - (now % 60_000),
    });
  },
});

export const getAllStops = action({
  args: {},
  returns: v.array(stopDoc),
  handler: async (ctx): Promise<Stop[]> => {
    return await ctx.runQuery(api.queries.allStops);
  },
});

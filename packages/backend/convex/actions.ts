import { type Infer, v } from "convex/values";
import { api } from "./_generated/api";
import { action } from "./_generated/server";
import { SERVICE_DAYS } from "./ctp/lib";
import { scheduleKey } from "./schedules";
import {
  type ChangedSchedules,
  changedSchedules,
  type RouteBundle,
  routeBundleResult,
  routeDoc,
  type StopPass,
  type StopRouteIds,
  type StopRoutes,
  scheduleDoc,
  stopDoc,
  stopPass,
  stopRouteIdsRow,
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

// Every line's timetables on all service days, less the ones the phone already
// has. `have` lists its copy as "line:serviceDay" keys grouped by the `syncedAt`
// they were served with, and any difference sends the row again, so the answer
// doesn't depend on clocks or on when the copy was last refreshed. An empty
// `have` gets everything. Reads the same cached queries as `getDaySchedules`.
export const getChangedSchedules = action({
  args: {
    have: v.array(
      v.object({ syncedAt: v.number(), keys: v.array(v.string()) }),
    ),
  },
  returns: changedSchedules,
  handler: async (ctx, { have }): Promise<ChangedSchedules> => {
    const days: Schedule[][] = await Promise.all(
      SERVICE_DAYS.map((serviceDay) =>
        ctx.runQuery(api.queries.daySchedules, { serviceDay }),
      ),
    );
    const rows = days.flat();
    const served = new Set(rows.map(scheduleKey));
    const saved = new Map(
      have.flatMap(({ syncedAt, keys }) =>
        keys.map((key) => [key, syncedAt] as const),
      ),
    );
    return {
      changed: rows.filter(
        (row) => saved.get(scheduleKey(row)) !== row.syncedAt,
      ),
      removed: [...saved.keys()].filter((key) => !served.has(key)),
    };
  },
});

export const getStopRoutes = action({
  args: { stopIds: v.array(v.number()) },
  returns: v.array(stopRoutesRow),
  handler: async (ctx, args): Promise<StopRoutes[]> => {
    return await ctx.runQuery(api.queries.stopRoutes, args);
  },
});

// Stop ids sorted: phones send the same stops in any order, and the query's
// answer is only reused for the exact same arguments.
export const getStopRouteIds = action({
  args: { stopIds: v.array(v.number()) },
  returns: v.array(stopRouteIdsRow),
  handler: async (ctx, { stopIds }): Promise<StopRouteIds[]> => {
    return await ctx.runQuery(api.queries.stopRouteIds, {
      stopIds: [...new Set(stopIds)].sort((a, b) => a - b),
    });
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

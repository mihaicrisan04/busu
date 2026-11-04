import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../syncJob";
import { int, mapFeed, oneOf, STATIC_FETCH, str, tranzyFetch } from "./lib";

// GTFS basic route types; Cluj runs 0 (tram), 3 (bus) and 11 (trolleybus)
const ROUTE_TYPES = [0, 1, 2, 3, 4, 5, 6, 7, 11, 12] as const;

export const fetchRoutes = internalAction({
  args: syncArgs,
  handler: syncJob(
    "sync-routes",
    async (ctx, { startedAt }): Promise<SyncResult> => {
      const routes = mapFeed(
        "routes",
        await tranzyFetch({ ctx, endpoint: "routes", ...STATIC_FETCH }),
        (r) => ({
          route_id: int(r.route_id, "route_id"),
          agency_id: int(r.agency_id, "agency_id"),
          route_short_name: str(r.route_short_name, "route_short_name"),
          route_long_name: str(r.route_long_name, "route_long_name"),
          route_color: str(r.route_color, "route_color"),
          route_type: oneOf(r.route_type, "route_type", ROUTE_TYPES),
          route_desc: str(r.route_desc, "route_desc"),
        }),
        (r) => r.route_id,
      );
      if (routes.length === 0) {
        return { outcome: "degraded", reason: "empty feed" };
      }

      const { held } = await ctx.runMutation(internal.routes.updateRoutes, {
        routes,
        runStartedAt: startedAt,
      });
      if (held) return { outcome: "degraded", reason: held };
      return { outcome: "accepted", count: routes.length };
    },
  ),
});

import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { syncArgs } from "../syncJob";
import { int, oneOf, STATIC_FETCH, str } from "./lib";
import { type Mirror, mirrorJob, mirrorMutation, type Written } from "./mirror";

// GTFS basic route types; Cluj runs 0 (tram), 3 (bus) and 11 (trolleybus)
const ROUTE_TYPES = [0, 1, 2, 3, 4, 5, 6, 7, 11, 12] as const;

const mirror: Mirror<"routes"> = {
  job: "sync-routes",
  table: "routes",
  key: (row) => row.routeId,
};

export const updateRoutes = mirrorMutation(mirror);

export const fetchRoutes = internalAction({
  args: syncArgs,
  handler: mirrorJob(mirror, {
    endpoint: "routes",
    fetch: STATIC_FETCH,
    read: (r) => ({
      routeId: int(r.route_id, "route_id"),
      agencyId: int(r.agency_id, "agency_id"),
      routeShortName: str(r.route_short_name, "route_short_name"),
      routeLongName: str(r.route_long_name, "route_long_name"),
      routeType: oneOf(r.route_type, "route_type", ROUTE_TYPES),
      routeColor: str(r.route_color, "route_color"),
      routeDesc: str(r.route_desc, "route_desc"),
    }),
    write: (ctx, args): Promise<Written> =>
      ctx.runMutation(internal.tranzy.routes.updateRoutes, args),
  }),
});

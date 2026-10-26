import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../sentry";
import { pick, tranzyFetch } from "./lib";

export const fetchRoutes = internalAction({
  args: syncArgs,
  handler: syncJob("sync-routes", async (ctx): Promise<SyncResult> => {
    const routes = await tranzyFetch<
      Array<{
        route_id: number;
        agency_id: number;
        route_short_name: string;
        route_long_name: string;
        route_color: string;
        route_type: number;
        route_desc: string;
      }>
    >({ endpoint: "routes" });

    if (routes.length === 0) {
      return { outcome: "degraded", reason: "empty feed" };
    }

    await ctx.runMutation(internal.routes.updateRoutes, {
      routes: pick(routes, [
        "route_id",
        "agency_id",
        "route_short_name",
        "route_long_name",
        "route_color",
        "route_type",
        "route_desc",
      ]),
    });

    return { outcome: "accepted", count: routes.length };
  }),
});

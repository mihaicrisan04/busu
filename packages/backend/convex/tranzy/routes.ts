import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { syncJob } from "../sentry";
import { pick, tranzyFetch } from "./lib";

export const fetchRoutes = internalAction({
  args: {},
  handler: syncJob("sync-routes", async (ctx) => {
    try {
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

      return { success: true, count: routes.length };
    } catch (error) {
      console.error("Failed to fetch routes:", error);
      throw error;
    }
  }),
});

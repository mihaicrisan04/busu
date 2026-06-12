import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { tranzyFetch } from "./lib";

export const fetchRoutes = internalAction({
  args: {},
  handler: async (ctx) => {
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

      await ctx.runMutation(internal.routes.updateRoutes, { routes });

      return { success: true, count: routes.length };
    } catch (error) {
      console.error("Failed to fetch routes:", error);
      throw error;
    }
  },
});

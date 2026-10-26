import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { mirrorSnapshot } from "./sync";
import { routeApiValidator } from "./validators/route";

export const updateRoutes = internalMutation({
  args: {
    routes: v.array(routeApiValidator),
    runStartedAt: v.number(),
  },
  handler: async (ctx, { routes, runStartedAt }) => {
    const counts = await mirrorSnapshot(
      ctx,
      "sync-routes",
      runStartedAt,
      "routes",
      await ctx.db.query("routes").collect(),
      routes.map((route) => ({
        routeId: route.route_id,
        agencyId: route.agency_id,
        routeShortName: route.route_short_name,
        routeLongName: route.route_long_name,
        routeType: route.route_type,
        routeColor: route.route_color ?? undefined,
        routeDesc: route.route_desc ?? undefined,
      })),
      (row) => row.routeId,
    );
    console.log("Routes sync:", counts);
    return counts;
  },
});

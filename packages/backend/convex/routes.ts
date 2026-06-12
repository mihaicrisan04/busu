import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { routeApiValidator } from "./validators/route";

export const updateRoutes = internalMutation({
  args: {
    routes: v.array(routeApiValidator),
  },
  handler: async (ctx, { routes }) => {
    const existingRoutes = await ctx.db.query("routes").collect();

    let updated = 0;
    let inserted = 0;

    for (const routeData of routes) {
      const existing = existingRoutes.find(
        (r) => r.routeId === routeData.route_id,
      );

      if (existing) {
        await ctx.db.patch(existing._id, {
          agencyId: routeData.agency_id,
          routeShortName: routeData.route_short_name,
          routeLongName: routeData.route_long_name,
          routeType: routeData.route_type,
          routeColor: routeData.route_color ?? undefined,
          routeDesc: routeData.route_desc ?? undefined,
        });
        updated++;
      } else {
        await ctx.db.insert("routes", {
          routeId: routeData.route_id,
          agencyId: routeData.agency_id,
          routeShortName: routeData.route_short_name,
          routeLongName: routeData.route_long_name,
          routeType: routeData.route_type,
          routeColor: routeData.route_color ?? undefined,
          routeDesc: routeData.route_desc ?? undefined,
        });
        inserted++;
      }
    }

    console.log(`Routes sync: ${inserted} inserted, ${updated} updated`);

    return { inserted, updated };
  },
});

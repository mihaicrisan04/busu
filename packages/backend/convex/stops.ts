import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { stopApiValidator } from "./validators/stop";

export const updateStops = internalMutation({
  args: {
    stops: v.array(stopApiValidator),
  },
  handler: async (ctx, { stops }) => {
    const existingStops = await ctx.db.query("stops").collect();

    let updated = 0;
    let inserted = 0;

    for (const stopData of stops) {
      const existing = existingStops.find((s) => s.stopId === stopData.stop_id);

      if (existing) {
        await ctx.db.patch(existing._id, {
          stopName: stopData.stop_name,
          stopDesc: stopData.stop_desc ?? undefined,
          stopLat: stopData.stop_lat,
          stopLon: stopData.stop_lon,
          locationType: stopData.location_type ?? undefined,
          stopCode: stopData.stop_code ?? undefined,
        });
        updated++;
      } else {
        await ctx.db.insert("stops", {
          stopId: stopData.stop_id,
          stopName: stopData.stop_name,
          stopDesc: stopData.stop_desc ?? undefined,
          stopLat: stopData.stop_lat,
          stopLon: stopData.stop_lon,
          locationType: stopData.location_type ?? undefined,
          stopCode: stopData.stop_code ?? undefined,
        });
        inserted++;
      }
    }

    console.log(`Stops sync: ${inserted} inserted, ${updated} updated`);

    return { inserted, updated };
  },
});

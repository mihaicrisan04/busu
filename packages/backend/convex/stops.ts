import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { mirrorSnapshot } from "./sync";
import { stopApiValidator } from "./validators/stop";

export const updateStops = internalMutation({
  args: {
    stops: v.array(stopApiValidator),
    runStartedAt: v.number(),
  },
  handler: async (ctx, { stops, runStartedAt }) => {
    const counts = await mirrorSnapshot(
      ctx,
      "sync-stops",
      runStartedAt,
      "stops",
      await ctx.db.query("stops").collect(),
      stops.map((stop) => ({
        stopId: stop.stop_id,
        stopName: stop.stop_name,
        stopDesc: stop.stop_desc ?? undefined,
        stopLat: stop.stop_lat,
        stopLon: stop.stop_lon,
        locationType: stop.location_type ?? undefined,
        stopCode: stop.stop_code ?? undefined,
      })),
      (row) => row.stopId,
    );
    console.log("Stops sync:", counts);
    return counts;
  },
});

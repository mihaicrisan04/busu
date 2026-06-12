import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { stopTimeApiValidator } from "./validators/stopTime";

export const updateStopTimes = internalMutation({
  args: {
    stopTimes: v.array(stopTimeApiValidator),
  },
  handler: async (ctx, { stopTimes }) => {
    const existingStopTimes = await ctx.db.query("stopTimes").collect();

    let updated = 0;
    let inserted = 0;

    for (const stopTimeData of stopTimes) {
      const existing = existingStopTimes.find(
        (st) =>
          st.tripId === stopTimeData.trip_id &&
          st.stopSequence === stopTimeData.stop_sequence,
      );

      if (existing) {
        await ctx.db.patch(existing._id, {
          stopId: stopTimeData.stop_id,
          arrivalTime: stopTimeData.arrival_time ?? undefined,
          departureTime: stopTimeData.departure_time ?? undefined,
          stopHeadsign: stopTimeData.stop_headsign ?? undefined,
          pickupType: stopTimeData.pickup_type ?? undefined,
          dropOffType: stopTimeData.drop_off_type ?? undefined,
          shapeDistTraveled: stopTimeData.shape_dist_traveled ?? undefined,
          timepoint: stopTimeData.timepoint ?? undefined,
        });
        updated++;
      } else {
        await ctx.db.insert("stopTimes", {
          tripId: stopTimeData.trip_id,
          stopId: stopTimeData.stop_id,
          stopSequence: stopTimeData.stop_sequence,
          arrivalTime: stopTimeData.arrival_time ?? undefined,
          departureTime: stopTimeData.departure_time ?? undefined,
          stopHeadsign: stopTimeData.stop_headsign ?? undefined,
          pickupType: stopTimeData.pickup_type ?? undefined,
          dropOffType: stopTimeData.drop_off_type ?? undefined,
          shapeDistTraveled: stopTimeData.shape_dist_traveled ?? undefined,
          timepoint: stopTimeData.timepoint ?? undefined,
        });
        inserted++;
      }
    }

    console.log(`StopTimes sync: ${inserted} inserted, ${updated} updated`);

    return { inserted, updated };
  },
});

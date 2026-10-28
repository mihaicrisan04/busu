import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { mirrorSnapshot } from "./sync";
import { stopTimeApiValidator } from "./validators/stopTime";

// Full feed per call, so a shortened trip loses its old tail stops.
export const updateStopTimes = internalMutation({
  args: {
    stopTimes: v.array(stopTimeApiValidator),
    runStartedAt: v.number(),
  },
  handler: async (ctx, { stopTimes, runStartedAt }) => {
    const counts = await mirrorSnapshot(
      ctx,
      "sync-stop-times",
      runStartedAt,
      "stopTimes",
      await ctx.db.query("stopTimes").collect(),
      stopTimes.map((stopTime) => ({
        tripId: stopTime.trip_id,
        stopId: stopTime.stop_id,
        stopSequence: stopTime.stop_sequence,
        arrivalTime: stopTime.arrival_time ?? undefined,
        departureTime: stopTime.departure_time ?? undefined,
        stopHeadsign: stopTime.stop_headsign ?? undefined,
        pickupType: stopTime.pickup_type ?? undefined,
        dropOffType: stopTime.drop_off_type ?? undefined,
        shapeDistTraveled: stopTime.shape_dist_traveled ?? undefined,
        timepoint: stopTime.timepoint ?? undefined,
      })),
      (row) => `${row.tripId}:${row.stopSequence}`,
    );
    console.log("StopTimes sync:", counts);
    return counts;
  },
});

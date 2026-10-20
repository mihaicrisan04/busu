import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { syncJob } from "../sentry";
import { pick, tranzyFetch } from "./lib";

export const fetchStopTimes = internalAction({
  args: {},
  handler: syncJob("sync-stop-times", async (ctx) => {
    try {
      const stopTimes = await tranzyFetch<
        Array<{
          trip_id: string;
          arrival_time?: string | null;
          departure_time?: string | null;
          stop_id: number;
          stop_sequence: number;
          stop_headsign?: string | null;
          pickup_type?: number | null;
          drop_off_type?: number | null;
          shape_dist_traveled?: number | null;
          timepoint?: number | null;
        }>
      >({ endpoint: "stop_times" });

      await ctx.runMutation(internal.stopTimes.updateStopTimes, {
        stopTimes: pick(stopTimes, [
          "trip_id",
          "arrival_time",
          "departure_time",
          "stop_id",
          "stop_sequence",
          "stop_headsign",
          "pickup_type",
          "drop_off_type",
          "shape_dist_traveled",
          "timepoint",
        ]),
      });

      return { success: true, count: stopTimes.length };
    } catch (error) {
      console.error("Failed to fetch stop times:", error);
      throw error;
    }
  }),
});

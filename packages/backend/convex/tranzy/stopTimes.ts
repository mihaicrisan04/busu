import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { tranzyFetch } from "./lib";

export const fetchStopTimes = internalAction({
  args: {},
  handler: async (ctx) => {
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

      await ctx.runMutation(internal.stopTimes.updateStopTimes, { stopTimes });

      return { success: true, count: stopTimes.length };
    } catch (error) {
      console.error("Failed to fetch stop times:", error);
      throw error;
    }
  },
});

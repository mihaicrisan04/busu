import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { tranzyFetch } from "./lib";

export const fetchTrips = internalAction({
  args: {},
  handler: async (ctx) => {
    try {
      const trips = await tranzyFetch<
        Array<{
          route_id: number;
          trip_id: string;
          trip_headsign: string;
          direction_id: 0 | 1;
          block_id: number | null;
          shape_id: string;
          wheelchair_accessible?: number | null;
          bikes_allowed?: number | null;
        }>
      >({ endpoint: "trips" });

      await ctx.runMutation(internal.trips.updateTrips, { trips });

      return { success: true, count: trips.length };
    } catch (error) {
      console.error("Failed to fetch trips:", error);
      throw error;
    }
  },
});

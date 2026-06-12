import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { tranzyFetch } from "./lib";

export const fetchVehicles = internalAction({
  args: {},
  handler: async (ctx) => {
    try {
      const vehicles = await tranzyFetch<
        Array<{
          id: number | null;
          label: string | null;
          latitude: number | null;
          longitude: number | null;
          timestamp: string | null;
          speed: number | null;
          route_id: number | null;
          trip_id: string | null;
          vehicle_type: number | null;
          bike_accessible: string | null;
          wheelchair_accessible: string | null;
        }>
      >({ endpoint: "vehicles" });

      await ctx.runMutation(internal.vehicles.updateVehicles, { vehicles });

      return { success: true, count: vehicles.length };
    } catch (error) {
      console.error("Failed to fetch vehicles:", error);
      throw error;
    }
  },
});

import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { pick, tranzyFetch } from "./lib";

export const fetchVehicles = internalAction({
  args: {},
  handler: async (ctx): Promise<{ success: boolean; count: number }> => {
    if (!(await ctx.runQuery(internal.activity.isClientActive, {}))) {
      console.log("no active clients; disarming realtime crons");
      await ctx.runMutation(internal.cronManager.deregisterRealtimeCrons, {});
      return { success: true, count: 0 };
    }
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

      await ctx.runMutation(internal.vehicles.updateVehicles, {
        vehicles: pick(vehicles, [
          "id",
          "label",
          "latitude",
          "longitude",
          "timestamp",
          "speed",
          "route_id",
          "trip_id",
          "vehicle_type",
          "bike_accessible",
          "wheelchair_accessible",
        ]),
      });

      return { success: true, count: vehicles.length };
    } catch (error) {
      console.error("Failed to fetch vehicles:", error);
      throw error;
    }
  },
});

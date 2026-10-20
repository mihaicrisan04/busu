import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { syncJob } from "../sentry";
import { pick, tranzyFetch } from "./lib";

export const fetchTrips = internalAction({
  args: {},
  handler: syncJob(
    "sync-trips",
    async (ctx): Promise<{ success: boolean; count: number }> => {
      if (!(await ctx.runQuery(internal.activity.isClientActive, {}))) {
        console.log("no active clients; disarming realtime crons");
        await ctx.runMutation(internal.cronManager.deregisterRealtimeCrons, {});
        return { success: true, count: 0 };
      }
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

        await ctx.runMutation(internal.trips.updateTrips, {
          trips: pick(trips, [
            "route_id",
            "trip_id",
            "trip_headsign",
            "direction_id",
            "block_id",
            "shape_id",
            "wheelchair_accessible",
            "bikes_allowed",
          ]),
        });

        return { success: true, count: trips.length };
      } catch (error) {
        console.error("Failed to fetch trips:", error);
        throw error;
      }
    },
  ),
});

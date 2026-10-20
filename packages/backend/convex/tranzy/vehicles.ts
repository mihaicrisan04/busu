import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { captureMessage, syncJob } from "../sentry";
import { isFresh } from "../vehicles";
import { pick, tranzyFetch } from "./lib";

// 03:00–20:00 UTC sits inside Cluj service hours in both summer and winter time.
function inServiceHours(now: Date) {
  const hour = now.getUTCHours();
  return hour >= 3 && hour < 20;
}

export const fetchVehicles = internalAction({
  args: {},
  handler: syncJob(
    "sync-vehicles",
    async (ctx): Promise<{ success: boolean; count: number }> => {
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

        // Tranzy can keep answering 200 with frozen positions: every bus then
        // fails the freshness filter and the map empties without any error
        const now = new Date();
        if (
          inServiceHours(now) &&
          !vehicles.some((v) =>
            isFresh(v.timestamp ?? undefined, now.getTime()),
          )
        ) {
          await captureMessage(
            "Tranzy vehicle feed has no fresh positions",
            "sync-vehicles",
          );
        }

        return { success: true, count: vehicles.length };
      } catch (error) {
        console.error("Failed to fetch vehicles:", error);
        throw error;
      }
    },
  ),
});

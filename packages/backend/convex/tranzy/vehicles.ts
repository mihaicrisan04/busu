import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../sentry";
import { isFresh } from "../vehicles";
import { pick, tranzyFetch } from "./lib";

// 03:00–20:00 UTC sits inside Cluj service hours in both summer and winter time.
function inServiceHours(now: Date) {
  const hour = now.getUTCHours();
  return hour >= 3 && hour < 20;
}

export const fetchVehicles = internalAction({
  args: syncArgs,
  handler: syncJob(
    "sync-vehicles",
    async (ctx, scheduled): Promise<SyncResult> => {
      if (
        scheduled &&
        !(await ctx.runQuery(internal.activity.isClientActive, {}))
      ) {
        return { outcome: "idle" };
      }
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

      const now = new Date();
      if (vehicles.length === 0) {
        return inServiceHours(now)
          ? { outcome: "degraded", reason: "empty feed" }
          : { outcome: "accepted", count: 0 };
      }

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
      if (
        inServiceHours(now) &&
        !vehicles.some((v) => isFresh(v.timestamp ?? undefined, now.getTime()))
      ) {
        return { outcome: "degraded", reason: "no fresh positions" };
      }

      return { outcome: "accepted", count: vehicles.length };
    },
  ),
});

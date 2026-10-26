import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../syncJob";
import {
  intOrNull,
  mapFeed,
  numOrNull,
  strOrNull,
  tranzyFetch,
  VEHICLES_FETCH,
} from "./lib";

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
      const fetchStartedAt = Date.now();
      const vehicles = mapFeed(
        "vehicles",
        await tranzyFetch({ endpoint: "vehicles", ...VEHICLES_FETCH }),
        (v) => ({
          id: intOrNull(v.id, "id"),
          label: strOrNull(v.label, "label"),
          latitude: numOrNull(v.latitude, "latitude"),
          longitude: numOrNull(v.longitude, "longitude"),
          timestamp: strOrNull(v.timestamp, "timestamp"),
          speed: numOrNull(v.speed, "speed"),
          route_id: intOrNull(v.route_id, "route_id"),
          trip_id: strOrNull(v.trip_id, "trip_id"),
          vehicle_type: intOrNull(v.vehicle_type, "vehicle_type"),
          bike_accessible: strOrNull(v.bike_accessible, "bike_accessible"),
          wheelchair_accessible: strOrNull(
            v.wheelchair_accessible,
            "wheelchair_accessible",
          ),
        }),
      );

      const now = new Date();
      if (vehicles.length === 0) {
        return inServiceHours(now)
          ? { outcome: "degraded", reason: "empty feed" }
          : { outcome: "accepted", count: 0 };
      }

      const written = await ctx.runMutation(internal.vehicles.updateVehicles, {
        vehicles,
        fetchStartedAt,
      });
      if (written === null)
        return { outcome: "idle", reason: "stale snapshot" };

      // Tranzy can keep answering 200 with frozen, unlabeled or unrouted
      // positions: nothing reaches the map, yet no request failed
      if (inServiceHours(now) && written.onMap === 0) {
        return { outcome: "degraded", reason: "no vehicle on the map" };
      }

      return { outcome: "accepted", count: vehicles.length };
    },
  ),
});

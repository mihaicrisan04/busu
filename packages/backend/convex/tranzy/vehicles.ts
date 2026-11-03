import { internal } from "../_generated/api";
import { type ActionCtx, internalAction } from "../_generated/server";
import type { Move } from "../etaLearning";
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

// Learning and Live Activity pushes ride on the sync but never fail it.
async function learnAndPush(ctx: ActionCtx, moves: Move[]) {
  try {
    const learned = await ctx.runMutation(internal.etaLearning.learn, {
      moves,
    });
    if (learned.liveActivities) {
      await ctx.scheduler.runAfter(0, internal.liveActivities.push, {});
    }
  } catch (error) {
    console.error("eta learning failed:", error);
  }
}

export const fetchVehicles = internalAction({
  args: syncArgs,
  handler: syncJob(
    "sync-vehicles",
    async (ctx, { startedAt }): Promise<SyncResult> => {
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
        runStartedAt: startedAt,
      });

      await learnAndPush(ctx, written.moves);

      // Tranzy can keep answering 200 with frozen, unlabeled or unrouted
      // positions: nothing reaches the map, yet no request failed
      if (inServiceHours(now) && written.onMap === 0) {
        return { outcome: "degraded", reason: "no vehicle on the map" };
      }

      return { outcome: "accepted", count: vehicles.length };
    },
  ),
});

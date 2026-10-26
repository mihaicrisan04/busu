import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../sentry";
import { pick, tranzyFetch } from "./lib";

export const fetchTrips = internalAction({
  args: syncArgs,
  handler: syncJob(
    "sync-trips",
    async (ctx, scheduled): Promise<SyncResult> => {
      if (
        scheduled &&
        !(await ctx.runQuery(internal.activity.isClientActive, {}))
      ) {
        return { outcome: "idle" };
      }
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

      if (trips.length === 0) {
        return { outcome: "degraded", reason: "empty feed" };
      }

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

      return { outcome: "accepted", count: trips.length };
    },
  ),
});

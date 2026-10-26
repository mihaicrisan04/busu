import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../syncJob";
import {
  int,
  intOrNull,
  mapFeed,
  oneOf,
  str,
  TRIPS_FETCH,
  tranzyFetch,
} from "./lib";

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
      const trips = mapFeed(
        "trips",
        await tranzyFetch({ endpoint: "trips", ...TRIPS_FETCH }),
        (t) => ({
          route_id: int(t.route_id, "route_id"),
          trip_id: str(t.trip_id, "trip_id"),
          trip_headsign: str(t.trip_headsign, "trip_headsign"),
          direction_id: oneOf(t.direction_id, "direction_id", [0, 1]),
          block_id: intOrNull(t.block_id, "block_id"),
          shape_id: str(t.shape_id, "shape_id"),
          wheelchair_accessible: intOrNull(
            t.wheelchair_accessible,
            "wheelchair_accessible",
          ),
          bikes_allowed: intOrNull(t.bikes_allowed, "bikes_allowed"),
        }),
        (t) => t.trip_id,
      );
      if (trips.length === 0) {
        return { outcome: "degraded", reason: "empty feed" };
      }

      const { held } = await ctx.runMutation(internal.trips.updateTrips, {
        trips,
      });
      if (held) return { outcome: "degraded", reason: held };
      return { outcome: "accepted", count: trips.length };
    },
  ),
});

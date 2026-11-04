import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../syncJob";
import {
  int,
  intOrNull,
  mapFeed,
  numOrNull,
  STATIC_FETCH,
  str,
  strOrNull,
  tranzyFetch,
} from "./lib";

export const fetchStopTimes = internalAction({
  args: syncArgs,
  handler: syncJob(
    "sync-stop-times",
    async (ctx, { startedAt }): Promise<SyncResult> => {
      const stopTimes = mapFeed(
        "stop_times",
        await tranzyFetch({ ctx, endpoint: "stop_times", ...STATIC_FETCH }),
        (s) => ({
          trip_id: str(s.trip_id, "trip_id"),
          arrival_time: strOrNull(s.arrival_time, "arrival_time"),
          departure_time: strOrNull(s.departure_time, "departure_time"),
          stop_id: int(s.stop_id, "stop_id"),
          stop_sequence: int(s.stop_sequence, "stop_sequence"),
          stop_headsign: strOrNull(s.stop_headsign, "stop_headsign"),
          pickup_type: intOrNull(s.pickup_type, "pickup_type"),
          drop_off_type: intOrNull(s.drop_off_type, "drop_off_type"),
          shape_dist_traveled: numOrNull(
            s.shape_dist_traveled,
            "shape_dist_traveled",
          ),
          timepoint: intOrNull(s.timepoint, "timepoint"),
        }),
        (s) => `${s.trip_id}:${s.stop_sequence}`,
      );
      if (stopTimes.length === 0) {
        return { outcome: "degraded", reason: "empty feed" };
      }

      const { held } = await ctx.runMutation(
        internal.stopTimes.updateStopTimes,
        {
          stopTimes,
          runStartedAt: startedAt,
        },
      );
      if (held) return { outcome: "degraded", reason: held };
      return { outcome: "accepted", count: stopTimes.length };
    },
  ),
});

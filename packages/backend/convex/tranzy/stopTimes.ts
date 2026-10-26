import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../sentry";
import { pick, tranzyFetch } from "./lib";

export const fetchStopTimes = internalAction({
  args: syncArgs,
  handler: syncJob("sync-stop-times", async (ctx): Promise<SyncResult> => {
    const stopTimes = await tranzyFetch<
      Array<{
        trip_id: string;
        arrival_time?: string | null;
        departure_time?: string | null;
        stop_id: number;
        stop_sequence: number;
        stop_headsign?: string | null;
        pickup_type?: number | null;
        drop_off_type?: number | null;
        shape_dist_traveled?: number | null;
        timepoint?: number | null;
      }>
    >({ endpoint: "stop_times" });

    if (stopTimes.length === 0) {
      return { outcome: "degraded", reason: "empty feed" };
    }

    await ctx.runMutation(internal.stopTimes.updateStopTimes, {
      stopTimes: pick(stopTimes, [
        "trip_id",
        "arrival_time",
        "departure_time",
        "stop_id",
        "stop_sequence",
        "stop_headsign",
        "pickup_type",
        "drop_off_type",
        "shape_dist_traveled",
        "timepoint",
      ]),
    });

    return { outcome: "accepted", count: stopTimes.length };
  }),
});

import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { syncArgs } from "../syncJob";
import { int, optInt, optNum, optStr, STATIC_FETCH, str } from "./lib";
import { type Mirror, mirrorJob, mirrorMutation, type Written } from "./mirror";

// The full feed per run, so a shortened trip loses its old tail stops
const mirror: Mirror<"stopTimes"> = {
  job: "sync-stop-times",
  table: "stopTimes",
  key: (row) => `${row.tripId}:${row.stopSequence}`,
};

export const updateStopTimes = mirrorMutation(mirror);

export const fetchStopTimes = internalAction({
  args: syncArgs,
  handler: mirrorJob(mirror, {
    endpoint: "stop_times",
    fetch: STATIC_FETCH,
    read: (s) => ({
      tripId: str(s.trip_id, "trip_id"),
      stopId: int(s.stop_id, "stop_id"),
      stopSequence: int(s.stop_sequence, "stop_sequence"),
      arrivalTime: optStr(s.arrival_time, "arrival_time"),
      departureTime: optStr(s.departure_time, "departure_time"),
      stopHeadsign: optStr(s.stop_headsign, "stop_headsign"),
      pickupType: optInt(s.pickup_type, "pickup_type"),
      dropOffType: optInt(s.drop_off_type, "drop_off_type"),
      shapeDistTraveled: optNum(s.shape_dist_traveled, "shape_dist_traveled"),
      timepoint: optInt(s.timepoint, "timepoint"),
    }),
    write: (ctx, args): Promise<Written> =>
      ctx.runMutation(internal.tranzy.stopTimes.updateStopTimes, args),
  }),
});

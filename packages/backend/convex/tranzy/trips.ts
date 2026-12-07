import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { syncArgs } from "../syncJob";
import { int, oneOf, optInt, str, TRIPS_FETCH } from "./lib";
import { type Mirror, mirrorJob, mirrorMutation, type Written } from "./mirror";

const mirror: Mirror<"trips"> = {
  job: "sync-trips",
  table: "trips",
  key: (row) => row.tripId,
};

export const updateTrips = mirrorMutation(mirror);

export const fetchTrips = internalAction({
  args: syncArgs,
  handler: mirrorJob(mirror, {
    endpoint: "trips",
    fetch: TRIPS_FETCH,
    read: (t) => ({
      routeId: int(t.route_id, "route_id"),
      tripId: str(t.trip_id, "trip_id"),
      tripHeadsign: str(t.trip_headsign, "trip_headsign"),
      directionId: oneOf(t.direction_id, "direction_id", [0, 1]),
      blockId: optInt(t.block_id, "block_id"),
      shapeId: str(t.shape_id, "shape_id"),
      wheelchairAccessible: optInt(
        t.wheelchair_accessible,
        "wheelchair_accessible",
      ),
      bikesAllowed: optInt(t.bikes_allowed, "bikes_allowed"),
    }),
    write: (ctx, args): Promise<Written> =>
      ctx.runMutation(internal.tranzy.trips.updateTrips, args),
  }),
});

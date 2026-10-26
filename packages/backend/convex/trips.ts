import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { mirrorSnapshot } from "./sync";
import { tripApiValidator } from "./validators/trip";

export const updateTrips = internalMutation({
  args: {
    trips: v.array(tripApiValidator),
    runStartedAt: v.number(),
  },
  handler: async (ctx, { trips, runStartedAt }) => {
    const counts = await mirrorSnapshot(
      ctx,
      "sync-trips",
      runStartedAt,
      "trips",
      await ctx.db.query("trips").collect(),
      trips.map((trip) => ({
        routeId: trip.route_id,
        tripId: trip.trip_id,
        tripHeadsign: trip.trip_headsign,
        directionId: trip.direction_id,
        blockId: trip.block_id ?? undefined,
        shapeId: trip.shape_id,
        wheelchairAccessible: trip.wheelchair_accessible ?? undefined,
        bikesAllowed: trip.bikes_allowed ?? undefined,
      })),
      (row) => row.tripId,
    );
    console.log("Trips sync:", counts);
    return counts;
  },
});

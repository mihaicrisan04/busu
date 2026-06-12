import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { tripApiValidator } from "./validators/trip";

export const updateTrips = internalMutation({
  args: {
    trips: v.array(tripApiValidator),
  },
  handler: async (ctx, { trips }) => {
    const existingTrips = await ctx.db.query("trips").collect();

    let updated = 0;
    let inserted = 0;

    for (const tripData of trips) {
      const existing = existingTrips.find((t) => t.tripId === tripData.trip_id);

      if (existing) {
        await ctx.db.patch(existing._id, {
          routeId: tripData.route_id,
          tripHeadsign: tripData.trip_headsign,
          directionId: tripData.direction_id,
          blockId: tripData.block_id ?? undefined,
          shapeId: tripData.shape_id,
          wheelchairAccessible: tripData.wheelchair_accessible ?? undefined,
          bikesAllowed: tripData.bikes_allowed ?? undefined,
        });
        updated++;
      } else {
        await ctx.db.insert("trips", {
          routeId: tripData.route_id,
          tripId: tripData.trip_id,
          tripHeadsign: tripData.trip_headsign,
          directionId: tripData.direction_id,
          blockId: tripData.block_id ?? undefined,
          shapeId: tripData.shape_id,
          wheelchairAccessible: tripData.wheelchair_accessible ?? undefined,
          bikesAllowed: tripData.bikes_allowed ?? undefined,
        });
        inserted++;
      }
    }

    console.log(`Trips sync: ${inserted} inserted, ${updated} updated`);

    return { inserted, updated };
  },
});

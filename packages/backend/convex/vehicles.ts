import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { vehicleApiValidator } from "./validators/vehicle";

export const updateVehicles = internalMutation({
  args: {
    vehicles: v.array(vehicleApiValidator),
  },
  handler: async (ctx, { vehicles }) => {
    const existingVehicles = await ctx.db.query("vehicles").collect();

    let updated = 0;
    let inserted = 0;

    for (const vehicleData of vehicles) {
      const existing = existingVehicles.find(
        (v) => v.label === vehicleData.label,
      );

      if (existing) {
        await ctx.db.patch(existing._id, {
          vehicleId: vehicleData.id ?? undefined,
          latitude: vehicleData.latitude ?? undefined,
          longitude: vehicleData.longitude ?? undefined,
          timestamp: vehicleData.timestamp ?? undefined,
          speed: vehicleData.speed ?? undefined,
          routeId: vehicleData.route_id ?? undefined,
          tripId: vehicleData.trip_id ?? undefined,
          vehicleType: vehicleData.vehicle_type ?? undefined,
          bikeAccessible: vehicleData.bike_accessible ?? undefined,
          wheelchairAccessible: vehicleData.wheelchair_accessible ?? undefined,
        });
        updated++;
      } else {
        await ctx.db.insert("vehicles", {
          vehicleId: vehicleData.id ?? undefined,
          label: vehicleData.label ?? undefined,
          latitude: vehicleData.latitude ?? undefined,
          longitude: vehicleData.longitude ?? undefined,
          timestamp: vehicleData.timestamp ?? undefined,
          speed: vehicleData.speed ?? undefined,
          routeId: vehicleData.route_id ?? undefined,
          tripId: vehicleData.trip_id ?? undefined,
          vehicleType: vehicleData.vehicle_type ?? undefined,
          bikeAccessible: vehicleData.bike_accessible ?? undefined,
          wheelchairAccessible: vehicleData.wheelchair_accessible ?? undefined,
        });
        inserted++;
      }
    }

    console.log(`Vehicles sync: ${inserted} inserted, ${updated} updated`);

    return { inserted, updated };
  },
});

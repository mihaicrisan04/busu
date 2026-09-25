import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { mirrorRows } from "./sync";
import { vehicleApiValidator } from "./validators/vehicle";

// Tranzy keeps reporting vehicles whose tracker went quiet (parked, unit off),
// some with day-old positions. In-service buses report well under a minute
// apart, so 5 min tolerates a few missed fixes without drawing ghosts.
const VEHICLE_STALE_MS = 5 * 60_000;

export function isFresh(timestamp: string | undefined, now: number) {
  return (
    timestamp !== undefined && now - Date.parse(timestamp) <= VEHICLE_STALE_MS
  );
}

// Keyed by label (fleet number): unlabeled rows can't be matched across ticks,
// so they're dropped instead of inserted fresh every 20s.
export const updateVehicles = internalMutation({
  args: {
    vehicles: v.array(vehicleApiValidator),
  },
  handler: async (ctx, { vehicles }) => {
    const rows = vehicles.flatMap((vehicle) =>
      vehicle.label === null
        ? []
        : [
            {
              vehicleId: vehicle.id ?? undefined,
              label: vehicle.label,
              latitude: vehicle.latitude ?? undefined,
              longitude: vehicle.longitude ?? undefined,
              timestamp: vehicle.timestamp ?? undefined,
              speed: vehicle.speed ?? undefined,
              routeId: vehicle.route_id ?? undefined,
              tripId: vehicle.trip_id ?? undefined,
              vehicleType: vehicle.vehicle_type ?? undefined,
              bikeAccessible: vehicle.bike_accessible ?? undefined,
              wheelchairAccessible: vehicle.wheelchair_accessible ?? undefined,
            },
          ],
    );

    const counts = await mirrorRows(
      ctx,
      "vehicles",
      await ctx.db.query("vehicles").collect(),
      rows,
      (row) => row.label,
    );
    console.log("Vehicles sync:", counts);
    return counts;
  },
});

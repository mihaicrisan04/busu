import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { mirrorRows } from "./sync";
import { currentRun } from "./syncHealth";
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

type StoredPosition = {
  routeId?: number;
  latitude?: number;
  longitude?: number;
  timestamp?: string;
};

// Routed, positioned and fresh: with a known route, it's on the map
export function isLive<V extends StoredPosition>(
  vehicle: V,
  now: number,
): vehicle is V & { routeId: number; latitude: number; longitude: number } {
  return (
    vehicle.routeId !== undefined &&
    vehicle.latitude !== undefined &&
    vehicle.longitude !== undefined &&
    isFresh(vehicle.timestamp, now)
  );
}

// Keyed by label (fleet number): unlabeled rows can't be matched across ticks,
// so they're dropped instead of inserted fresh every 20s, and a repeated label
// keeps its last row. `onMap` counts what liveVehicles will show from this
// snapshot. Aborts if a newer sync-vehicles run has started.
export const updateVehicles = internalMutation({
  args: {
    vehicles: v.array(vehicleApiValidator),
    runStartedAt: v.number(),
  },
  handler: async (ctx, { vehicles, runStartedAt }) => {
    await currentRun(ctx, "sync-vehicles", runStartedAt);

    const labeled = vehicles.flatMap((vehicle) =>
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
    const rows = [...new Map(labeled.map((row) => [row.label, row])).values()];

    const counts = await mirrorRows(
      ctx,
      "vehicles",
      await ctx.db.query("vehicles").collect(),
      rows,
      (row) => row.label,
    );
    const routeIds = new Set(
      (await ctx.db.query("routes").collect()).map((r) => r.routeId),
    );
    const now = Date.now();
    const onMap = rows.filter(
      (row) => isLive(row, now) && routeIds.has(row.routeId),
    ).length;
    console.log("Vehicles sync:", { ...counts, onMap });
    return { ...counts, onMap };
  },
});

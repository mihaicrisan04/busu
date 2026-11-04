import { v } from "convex/values";
import { internal } from "./_generated/api";
import { internalMutation } from "./_generated/server";
import type { Move } from "./etaLearning";
import { hasLiveActivities } from "./liveActivities";
import { mirrorRows } from "./sync";
import { currentRun } from "./syncHealth";
import { vehicleApiValidator } from "./validators/vehicle";

// Tranzy keeps reporting vehicles whose tracker went quiet (parked, unit off),
// some with day-old positions. In-service buses report well under a minute
// apart, so 5 min tolerates a few missed fixes without drawing ghosts.
export const VEHICLE_STALE_MS = 5 * 60_000;

export function isFresh(
  timestamp: string | undefined,
  now: number,
  maxAgeMs = VEHICLE_STALE_MS,
): timestamp is string {
  return timestamp !== undefined && now - Date.parse(timestamp) <= maxAgeMs;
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
  maxAgeMs = VEHICLE_STALE_MS,
): vehicle is V & {
  routeId: number;
  latitude: number;
  longitude: number;
  timestamp: string;
} {
  return (
    vehicle.routeId !== undefined &&
    vehicle.latitude !== undefined &&
    vehicle.longitude !== undefined &&
    isFresh(vehicle.timestamp, now, maxAgeMs)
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

    const before = await ctx.db.query("vehicles").collect();
    const now = Date.now();
    const moves = vehicleMoves(before, rows, now);
    const counts = await mirrorRows(
      ctx,
      "vehicles",
      before,
      rows,
      (row) => row.label,
    );
    const routeIds = new Set(
      (await ctx.db.query("routes").collect()).map((r) => r.routeId),
    );
    const onMap = rows.filter(
      (row) => isLive(row, now) && routeIds.has(row.routeId),
    ).length;
    console.log("Vehicles sync:", { ...counts, onMap, moves: moves.length });
    // learning and Live Activity pushes ride on the sync but never fail it
    if (moves.length > 0) {
      await ctx.scheduler.runAfter(0, internal.etaLearning.learn, { moves });
    }
    if (await hasLiveActivities(ctx, now)) {
      await ctx.scheduler.runAfter(0, internal.liveActivities.push, {});
    }
    return { ...counts, onMap };
  },
});

// fixes further apart than this are a gap in tracking, not one movement
const MAX_MOVE_MS = 3 * 60_000;

type Fix = StoredPosition & { label?: string; tripId?: string };

// Each vehicle's step since the last sync, on the trip it was on: what
// etaLearning learns from. A step onto the next trip still ends the last one.
export function vehicleMoves(before: Fix[], after: Fix[], now: number): Move[] {
  const previous = new Map(before.map((fix) => [fix.label, fix]));
  return after.flatMap((to) => {
    const from = previous.get(to.label);
    if (
      !from ||
      to.label === undefined ||
      from.tripId === undefined ||
      to.tripId === undefined ||
      !isFresh(to.timestamp, now)
    ) {
      return [];
    }
    const fromFix = fixOf(from);
    const toFix = fixOf(to);
    if (
      !fromFix ||
      !toFix ||
      toFix.at <= fromFix.at ||
      toFix.at - fromFix.at > MAX_MOVE_MS
    ) {
      return [];
    }
    const move = {
      label: to.label,
      tripId: from.tripId,
      from: fromFix,
      to: toFix,
    };
    return [from.tripId === to.tripId ? move : { ...move, endsTrip: true }];
  });
}

function fixOf({ latitude, longitude, timestamp }: StoredPosition) {
  const at = timestamp === undefined ? Number.NaN : Date.parse(timestamp);
  if (latitude === undefined || longitude === undefined || Number.isNaN(at)) {
    return null;
  }
  return { lat: latitude, lon: longitude, at };
}

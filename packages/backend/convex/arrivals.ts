import type { Doc } from "./_generated/dataModel";
import type { QueryCtx } from "./_generated/server";
import {
  AT_STOP_KM,
  AT_STOP_RADIUS_KM,
  currentRun,
  type EtaSource,
  haversineKm,
  locate,
  type Projection,
  predictSeconds,
} from "./etaModel";
import {
  type Network,
  networkVehicles,
  segmentLookup,
  servingTrips,
  type TripModel,
  tripModel,
  tripSegments,
} from "./network";
import { isLive, VEHICLE_STALE_MS } from "./vehicles";

// a bus whose predicted pass is this far behind us has left the stop
const GONE_AFTER_MS = 2 * 60_000;

export type ArrivalRow = {
  vehicleId: Doc<"vehicles">["_id"];
  label: string | undefined;
  routeId: number;
  routeShortName: string;
  routeType: number;
  routeColor: string | undefined;
  tripId: string;
  headsign: string;
  etaMinutes: number;
  stopsAway: number;
  positionAt: number;
  etaSource: EtaSource;
  arrivesAt: number;
  atStop: boolean;
};

type Placed = {
  model: TripModel;
  position: Projection;
  positionAt: number;
  lat: number;
  lon: number;
};

// Where a vehicle is on the current run of its trip; null when it isn't
// live or isn't on its route.
export async function placeVehicle(
  ctx: QueryCtx,
  network: Network,
  vehicle: Doc<"vehicles">,
  maxAgeMs = VEHICLE_STALE_MS,
): Promise<Placed | null> {
  const { tripId, label } = vehicle;
  if (tripId === undefined || !isLive(vehicle, network.now, maxAgeMs)) {
    return null;
  }
  const model = await tripModel(ctx, tripId, network);
  if (!model) return null;
  const positionAt = Date.parse(vehicle.timestamp);
  const progress =
    label === undefined
      ? null
      : await ctx.db
          .query("etaProgress")
          .withIndex("by_label", (q) => q.eq("label", label))
          .first();
  const run = currentRun(progress, tripId, model.chain, positionAt);
  const { latitude: lat, longitude: lon } = vehicle;
  const located = locate(model.chain, lat, lon, run.passedIdx, run.reached);
  return located && { model, position: located.position, positionAt, lat, lon };
}

// Live buses approaching a stop, soonest first. Each bus is placed on its
// trip's current run, and its time to the next time the run calls at the stop
// sums learned segment times where there are enough samples, else the
// flat-speed estimate (etaModel.ts). Times count from the position's own
// timestamp, so an old fix isn't read as fresh.
export async function stopArrivalRows(
  ctx: QueryCtx,
  network: Network,
  stopId: number,
  maxAgeMs = VEHICLE_STALE_MS,
): Promise<ArrivalRow[]> {
  const serving = new Set(await servingTrips(ctx, network, stopId));
  if (serving.size === 0) return [];
  const vehicles = (await networkVehicles(ctx, network)).filter(
    (vh) => vh.tripId !== undefined && serving.has(vh.tripId),
  );

  const rows = await Promise.all(
    vehicles.map(async (vh): Promise<ArrivalRow[]> => {
      const placed = await placeVehicle(ctx, network, vh, maxAgeMs);
      if (!placed) return [];
      const { model, position, positionAt } = placed;
      const { chain, stops, route, trip } = model;
      const targetIdx = stops.findIndex(
        (s, i) =>
          s.stopId === stopId &&
          chain.cumKm[i] + AT_STOP_KM >= position.progressKm,
      );
      if (targetIdx === -1) return [];

      const segments = await tripSegments(ctx, model, network);
      const eta = predictSeconds(
        chain,
        position,
        targetIdx,
        segmentLookup(segments, model.bucket),
      );
      const arrivesAt = positionAt + eta.seconds * 1000;
      if (arrivesAt < network.now - GONE_AFTER_MS) return [];
      const stop = stops[targetIdx];
      const nearestIdx = position.segIdx + (position.fraction < 0.5 ? 0 : 1);

      return [
        {
          vehicleId: vh._id,
          label: vh.label,
          routeId: route.routeId,
          routeShortName: route.routeShortName,
          routeType: route.routeType,
          routeColor: route.routeColor,
          tripId: trip.tripId,
          headsign: trip.tripHeadsign,
          etaMinutes: Math.max(
            0,
            Math.round((arrivesAt - network.now) / 60_000),
          ),
          stopsAway: Math.max(0, targetIdx - nearestIdx),
          positionAt,
          etaSource: eta.source,
          arrivesAt,
          atStop:
            position.progressKm >= chain.cumKm[targetIdx] - AT_STOP_KM &&
            haversineKm(placed.lat, placed.lon, stop.lat, stop.lon) <=
              AT_STOP_RADIUS_KM,
        },
      ];
    }),
  );

  return rows
    .flat()
    .sort((a, b) => a.arrivesAt - b.arrivesAt || a.stopsAway - b.stopsAway);
}

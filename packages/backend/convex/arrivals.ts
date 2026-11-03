import type { Doc } from "./_generated/dataModel";
import type { QueryCtx } from "./_generated/server";
import {
  ALL_HOURS,
  AT_STOP_KM,
  buildChain,
  type ChainStop,
  type EtaSource,
  hourBucket,
  learnedSeconds,
  predictSeconds,
  project,
  type SegmentLookup,
} from "./etaModel";
import { serviceClock } from "./timetable";
import { isFresh } from "./vehicles";

// a bus whose predicted pass is this far behind us has left the stop
const GONE_AFTER_MS = 2 * 60_000;

// A trip's stops in sequence, with names and coordinates.
export async function orderedStops(
  ctx: QueryCtx,
  tripId: string,
  stopsById?: Map<number, Doc<"stops">>,
): Promise<(ChainStop & { sequence: number })[]> {
  const times = await ctx.db
    .query("stopTimes")
    .withIndex("by_trip_sequence", (q) => q.eq("tripId", tripId))
    .collect();
  const stops = await Promise.all(
    times.map(async (st) => {
      const stop =
        stopsById?.get(st.stopId) ??
        (await ctx.db
          .query("stops")
          .withIndex("by_stop_id", (q) => q.eq("stopId", st.stopId))
          .first());
      return stop
        ? {
            stopId: stop.stopId,
            name: stop.stopName,
            lat: stop.stopLat,
            lon: stop.stopLon,
            sequence: st.stopSequence,
          }
        : null;
    }),
  );
  return stops.filter((s) => s !== null);
}

const segmentKey = (from: number, to: number) => `${from}>${to}`;

// Learned segment times of one shape for the hour bucket, falling back to
// the all-hours estimate. Two small reads, bounded by the shape's stops.
export async function segmentLookup(
  ctx: QueryCtx,
  shapeId: string,
  bucket: number,
): Promise<SegmentLookup> {
  const [hour, allHours] = await Promise.all(
    [bucket, ALL_HOURS].map(async (b) => {
      const rows = await ctx.db
        .query("segmentStats")
        .withIndex("by_shape_bucket", (q) =>
          q.eq("shapeId", shapeId).eq("bucket", b),
        )
        .collect();
      return new Map(
        rows.map((r) => [segmentKey(r.fromStopId, r.toStopId), r]),
      );
    }),
  );
  return (from, to) => {
    const key = segmentKey(from, to);
    return learnedSeconds(hour.get(key), allHours.get(key));
  };
}

export async function cityBuckets(ctx: QueryCtx, now: number) {
  const agencies = await ctx.db.query("agencies").collect();
  const buckets = new Map<number | string, number>();
  for (const agency of agencies) {
    if (agency.agencyTimezone) {
      buckets.set(
        agency.agencyId,
        hourBucket(serviceClock(now, agency.agencyTimezone)),
      );
    }
  }
  return buckets;
}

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

// Live buses approaching a stop, soonest first. Each bus is placed along its
// trip, and its time to the stop sums learned segment times where there are
// enough samples, else the flat-speed estimate (etaModel.ts). Times count
// from the position's own timestamp, so an old fix isn't read as fresh.
export async function stopArrivalRows(
  ctx: QueryCtx,
  stopId: number,
  now: number,
): Promise<ArrivalRow[]> {
  const serving = await ctx.db
    .query("stopTimes")
    .withIndex("by_stop", (q) => q.eq("stopId", stopId))
    .collect();
  const targetSeq = new Map<string, number>();
  for (const st of serving) targetSeq.set(st.tripId, st.stopSequence);
  if (targetSeq.size === 0) return [];

  const vehicles = (await ctx.db.query("vehicles").collect()).filter(
    (vh) =>
      vh.tripId !== undefined &&
      targetSeq.has(vh.tripId) &&
      vh.routeId !== undefined &&
      vh.latitude !== undefined &&
      vh.longitude !== undefined &&
      isFresh(vh.timestamp, now),
  );
  if (vehicles.length === 0) return [];

  const [routes, trips, buckets] = await Promise.all([
    ctx.db.query("routes").collect(),
    ctx.db.query("trips").collect(),
    cityBuckets(ctx, now),
  ]);
  const routesById = new Map(routes.map((r) => [r.routeId, r]));
  const tripsById = new Map(trips.map((t) => [t.tripId, t]));

  const tripIds = [...new Set(vehicles.map((vh) => vh.tripId as string))];
  const tripPlans = new Map(
    await Promise.all(
      tripIds.map(async (tripId) => {
        const stops = await orderedStops(ctx, tripId);
        const trip = tripsById.get(tripId);
        const route = trip && routesById.get(trip.routeId);
        const bucket = route && buckets.get(route.agencyId);
        const learned =
          trip && bucket !== undefined
            ? await segmentLookup(ctx, trip.shapeId, bucket)
            : () => undefined;
        return [tripId, { stops, chain: buildChain(stops), learned }] as const;
      }),
    ),
  );

  const arrivals = vehicles.flatMap((vh): ArrivalRow[] => {
    const tripId = vh.tripId as string;
    const plan = tripPlans.get(tripId);
    const route = routesById.get(vh.routeId as number);
    const seq = targetSeq.get(tripId);
    if (!plan || !route || seq === undefined) return [];
    const targetIdx = plan.stops.findIndex(
      (s) => s.sequence === seq && s.stopId === stopId,
    );
    const position = project(
      plan.chain,
      vh.latitude as number,
      vh.longitude as number,
    );
    if (targetIdx === -1 || !position) return [];

    const stopKm = plan.chain.cumKm[targetIdx];
    if (position.progressKm > stopKm + AT_STOP_KM) return [];

    const positionAt = Date.parse(vh.timestamp as string);
    const eta = predictSeconds(plan.chain, position, targetIdx, plan.learned);
    const arrivesAt = positionAt + eta.seconds * 1000;
    if (arrivesAt < now - GONE_AFTER_MS) return [];
    const nearestIdx = position.segIdx + (position.fraction < 0.5 ? 0 : 1);

    return [
      {
        vehicleId: vh._id,
        label: vh.label,
        routeId: route.routeId,
        routeShortName: route.routeShortName,
        routeType: route.routeType,
        routeColor: route.routeColor,
        tripId,
        headsign: tripsById.get(tripId)?.tripHeadsign ?? "",
        etaMinutes: Math.max(0, Math.round((arrivesAt - now) / 60_000)),
        stopsAway: Math.max(0, targetIdx - nearestIdx),
        positionAt,
        etaSource: eta.source,
        arrivesAt,
        atStop: position.progressKm >= stopKm - AT_STOP_KM,
      },
    ];
  });

  return arrivals.sort(
    (a, b) => a.arrivesAt - b.arrivesAt || a.stopsAway - b.stopsAway,
  );
}
